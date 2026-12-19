package com.gymfit.app.data.chat

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.gymfit.app.ai.ChatImageData
import com.gymfit.app.data.plans.newId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream

@Serializable
data class StoredChatImage(
    val fileName: String,
    val mimeType: String = "image/jpeg",
) {
    val isAudio get() = mimeType.startsWith("audio/")
}

/** Resizes, normalizes orientation, and stores chat-attached images inside app-private storage. */
class ChatImageStore(context: Context) {

    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "chat_images")

    fun fileOf(fileName: String): File = File(dir, fileName)

    suspend fun saveVoice(bytes: ByteArray) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val file = fileOf("${newId()}.wav")
        file.writeBytes(bytes)
        StoredChatImage(file.name, "audio/wav")
    }

    suspend fun readText(uri: Uri) = withContext(Dispatchers.IO) {
        val bytes = ByteArray(32 * 1024 + 1)
        var size = 0
        requireNotNull(appContext.contentResolver.openInputStream(uri)).use { stream ->
            while (size < bytes.size) {
                val count = stream.read(bytes, size, bytes.size - size)
                if (count < 0) break
                size += count
            }
        }
        require(size in 1 until bytes.size)
        bytes.decodeToString(0, size, throwOnInvalidSequence = true).also { require(it.isNotBlank() && 0.toChar() !in it) }
    }

    suspend fun saveAudio(uri: Uri): StoredChatImage? = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        try {
            val format = when (resolver.getType(uri)) {
                "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
                "audio/mpeg", "audio/mp3" -> "mp3"
                else -> return@withContext null
            }
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (out.size() + n > 4 * 1024 * 1024) return@withContext null
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            } ?: return@withContext null
            if (bytes.isEmpty()) return@withContext null
            dir.mkdirs()
            val file = fileOf("${newId()}.$format")
            file.writeBytes(bytes)
            StoredChatImage(file.name, if (format == "wav") "audio/wav" else "audio/mpeg")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    suspend fun duplicate(files: List<StoredChatImage>) = withContext(Dispatchers.IO) {
        val copies = files.map { it.copy(fileName = "${newId()}.${fileOf(it.fileName).extension}") }
        try {
            files.zip(copies).forEach { (src, dest) -> fileOf(src.fileName).copyTo(fileOf(dest.fileName)) }
            copies
        } catch (e: Exception) {
            deleteFiles(copies.map { it.fileName })
            throw e
        }
    }

    suspend fun saveFromUri(uri: Uri, camera: Boolean = false): StoredChatImage? = withContext(Dispatchers.IO) {
        try {
            val bmp = decodeNormalizedBitmap(appContext.contentResolver, uri) ?: return@withContext null
            val longest = maxOf(bmp.width, bmp.height)
            val finalBmp = if (longest > MAX_DIM) {
                val (w, h) = computeTargetSize(bmp.width, bmp.height, MAX_DIM)
                Bitmap.createScaledBitmap(bmp, w, h, true).also {
                    if (it !== bmp) bmp.recycle()
                }
            } else {
                bmp
            }

            dir.mkdirs()
            val fileName = "${newId()}.jpg"
            val dest = fileOf(fileName)
            FileOutputStream(dest).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            finalBmp.recycle()
            StoredChatImage(fileName = fileName, mimeType = "image/jpeg")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        } finally {
            if (camera && uri.authority == appContext.packageName + ".coach.camera") {
                runCatching { appContext.contentResolver.delete(uri, null, null) }
            }
        }
    }

    private fun decodeNormalizedBitmap(resolver: ContentResolver, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOpened = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
            true
        } ?: false

        val sample = if (boundsOpened && bounds.outWidth > 0 && bounds.outHeight > 0) {
            computeSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM)
        } else 1

        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (decoded != null) {
            val orientation = try {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }
            } catch (_: Exception) {
                null
            } ?: ExifInterface.ORIENTATION_NORMAL
            return rotateIfNeeded(decoded, orientation)
        }
        return decodeWithImageDecoder(resolver, uri)
    }

    private fun decodeWithImageDecoder(resolver: ContentResolver, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val source = ImageDecoder.createSource(resolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = info.size
            if (size.width > MAX_DIM || size.height > MAX_DIM) {
                val (tw, th) = computeTargetSize(size.width, size.height, MAX_DIM)
                decoder.setTargetSize(tw, th)
            }
        }
    }

    suspend fun loadBase64(img: StoredChatImage): ChatImageData? = withContext(Dispatchers.IO) {
        val file = fileOf(img.fileName)
        if (!file.exists()) return@withContext null
        val bytes = try {
            file.readBytes()
        } catch (_: Exception) {
            return@withContext null
        }
        ChatImageData(mimeType = img.mimeType, base64 = Base64.encodeToString(bytes, Base64.NO_WRAP))
    }

    fun deleteFiles(fileNames: Collection<String>) {
        fileNames.forEach {
            try {
                fileOf(it).delete()
            } catch (_: Exception) {
            }
        }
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

        internal fun computeSampleSize(width: Int, height: Int, maxDim: Int = MAX_DIM): Int {
            if (width <= 0 || height <= 0 || maxDim <= 0) return 1
            var sample = 1
            while (width / sample > maxDim * 2 || height / sample > maxDim * 2) {
                sample *= 2
            }
            return sample
        }

        internal fun computeTargetSize(width: Int, height: Int, maxDim: Int = MAX_DIM): Pair<Int, Int> {
            if (width <= 0 || height <= 0) return 1 to 1
            val longest = maxOf(width, height)
            if (longest <= maxDim || maxDim <= 0) return width to height
            val scale = maxDim.toFloat() / longest
            return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
        }
    }
}
