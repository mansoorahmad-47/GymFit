package com.gymfit.app.data.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import com.gymfit.app.ai.ChatImageData
import com.gymfit.app.data.plans.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream

@Serializable
data class StoredChatImage(
    val fileName: String,
    val mimeType: String = "image/jpeg",
)

/** Resizes, normalizes orientation, and stores chat-attached images inside app-private storage. */
class ChatImageStore(context: Context) {

    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "chat_images")

    fun fileOf(fileName: String): File = File(dir, fileName)

    suspend fun saveFromUri(uri: Uri): StoredChatImage? = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return@withContext null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        var sample = 1
        while (bounds.outWidth / sample > MAX_DIM * 2 || bounds.outHeight / sample > MAX_DIM * 2) {
            sample *= 2
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@withContext null

        val rotated = rotateIfNeeded(decoded, orientation)
        val longest = maxOf(rotated.width, rotated.height)
        val finalBmp = if (longest > MAX_DIM) {
            val scale = MAX_DIM.toFloat() / longest
            val w = (rotated.width * scale).toInt().coerceAtLeast(1)
            val h = (rotated.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rotated, w, h, true).also {
                if (it !== rotated) rotated.recycle()
            }
        } else {
            rotated
        }

        dir.mkdirs()
        val fileName = "${newId()}.jpg"
        val dest = fileOf(fileName)
        FileOutputStream(dest).use { out ->
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        }
        finalBmp.recycle()
        StoredChatImage(fileName = fileName, mimeType = "image/jpeg")
    }

    suspend fun loadBase64(img: StoredChatImage): ChatImageData? = withContext(Dispatchers.IO) {
        val file = fileOf(img.fileName)
        if (!file.exists()) return@withContext null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withContext null
        ChatImageData(mimeType = img.mimeType, base64 = Base64.encodeToString(bytes, Base64.NO_WRAP))
    }

    fun deleteFiles(fileNames: Collection<String>) {
        fileNames.forEach { runCatching { fileOf(it).delete() } }
    }

    private fun rotateIfNeeded(bmp: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bmp
        }
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also {
            if (it !== bmp) bmp.recycle()
        }
    }

    companion object {
        private const val MAX_DIM = 1024
        const val MAX_ATTACHMENTS = 4
    }
}
