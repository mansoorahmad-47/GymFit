package com.gymfit.app.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

/**
 * Returns an action that opens the phone's camera app. [onPhoto] gets a temporary file, which
 * [com.gymfit.app.data.chat.ChatImageStore.saveFromUri] deletes after reading when told it is a camera photo.
 */
@Composable
fun rememberCamera(onPhoto: (Uri) -> Unit, onError: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var capture by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = capture
        capture = null
        if (uri != null) {
            if (ok) onPhoto(uri) else context.contentResolver.delete(uri, null, null)
        }
    }
    return {
        try {
            val dir = File(context.cacheDir, "coach_camera").apply { mkdirs() }
            val file = File.createTempFile("photo_", ".jpg", dir)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".coach.camera", file)
            capture = uri
            camera.launch(uri)
        } catch (_: Exception) {
            capture?.let { context.contentResolver.delete(it, null, null) }
            capture = null
            onError()
        }
    }
}
