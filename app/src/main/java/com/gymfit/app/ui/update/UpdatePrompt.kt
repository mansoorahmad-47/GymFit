package com.gymfit.app.ui.update

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.BuildConfig
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import com.gymfit.app.update.ReleaseInfo
import com.gymfit.app.update.UpdateStatus

/**
 * Pops up when a new version is found (the app checks each time it is opened).
 * "Update now" downloads the new version and installs it straight away; GymFit restarts on the new
 * version with plans and settings kept. "Later" hides it until the app is opened again.
 */
@Composable
fun UpdatePrompt(hidden: Boolean) {
    val updater = LocalAppContainer.current.updater
    if (!updater.supported || !updater.canInstall) return
    val status by updater.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Versions put off with "Later" in this run of the app, and whether the user asked to update.
    var laterFor by rememberSaveable { mutableStateOf<String?>(null) }
    var updating by rememberSaveable { mutableStateOf(false) }
    var installAsked by rememberSaveable { mutableStateOf(false) }

    val release: ReleaseInfo? = when (val s = status) {
        is UpdateStatus.Available -> s.release
        is UpdateStatus.Downloading -> s.release
        is UpdateStatus.ReadyToInstall -> s.release
        is UpdateStatus.Installing -> s.release
        is UpdateStatus.Failed -> s.release?.takeIf { updating }
        else -> null
    }
    // A download that finishes after "Update now" installs at once, even one that started in the background.
    // Only once: if the user cancels Android's confirmation, "Install now" asks again.
    LaunchedEffect(status, updating) {
        if (updating && !installAsked && status is UpdateStatus.ReadyToInstall) {
            installAsked = true
            updater.install()
        }
    }
    if (hidden || release == null || release.version == laterFor) return

    val c = GymFit.colors
    val needsPermission = !context.packageManager.canRequestPackageInstalls()
    // A download already asked for still installs when it finishes; "Later" only hides the popup.
    fun later() {
        laterFor = release.version
    }
    fun updateNow() {
        updating = true
        if (needsPermission) {
            // Android asks once to let GymFit install updates; the download carries on meanwhile.
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        when (status) {
            is UpdateStatus.Available, is UpdateStatus.Failed -> {
                installAsked = false
                updater.download(release, installWhenReady = true)
            }
            is UpdateStatus.ReadyToInstall -> {
                installAsked = true
                updater.install()
            }
            else -> Unit // already downloading: installs when done (see above)
        }
    }

    val s = status
    val busy = updating && (s is UpdateStatus.Downloading || s is UpdateStatus.Installing)
    AlertDialog(
        onDismissRequest = { if (!busy) later() },
        properties = DialogProperties(dismissOnClickOutside = !busy),
        containerColor = c.surface,
        icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = c.accentText) },
        title = { Text("Update available", style = GymFitType.title, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "GymFit ${release.version} is out. You have ${BuildConfig.VERSION_NAME}.",
                    style = GymFitType.body, color = c.ink,
                )
                if (release.notes.isNotBlank()) {
                    Text(
                        release.notes.trim(),
                        style = GymFitType.meta, color = c.inkMuted,
                        modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                    )
                }
                when {
                    s is UpdateStatus.Downloading -> {
                        Text(
                            if (s.progress != null) "Downloading… ${(s.progress * 100).toInt()}%" else "Downloading…",
                            style = GymFitType.meta, color = c.ink,
                        )
                        val bar = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        if (s.progress != null) LinearProgressIndicator(progress = { s.progress }, modifier = bar, color = c.accent, trackColor = c.surfaceRaised, drawStopIndicator = {})
                        else LinearProgressIndicator(bar, color = c.accent, trackColor = c.surfaceRaised)
                    }
                    s is UpdateStatus.Installing -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, trackColor = c.surfaceRaised, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Installing… confirm if Android asks. GymFit restarts on the new version.", style = GymFitType.meta, color = c.ink)
                    }
                    s is UpdateStatus.ReadyToInstall && installAsked -> Text(
                        "Confirm the update when Android asks. If nothing appeared, tap Install now.",
                        style = GymFitType.meta, color = c.ink,
                    )
                    s is UpdateStatus.ReadyToInstall -> Text("Downloaded and ready to install.", style = GymFitType.meta, color = c.ink)
                    s is UpdateStatus.Failed -> Text(s.message, style = GymFitType.meta, color = c.danger, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    needsPermission -> Text(
                        "The first time, Android asks you to allow GymFit to install updates. Turn it on, then come back.",
                        style = GymFitType.caption, color = c.inkMuted,
                    )
                    else -> Text(
                        "Size ${"%.1f MB".format(release.apkSize / 1_048_576.0)} · your plans and settings are kept.",
                        style = GymFitType.caption, color = c.inkMuted,
                    )
                }
            }
        },
        confirmButton = {
            when {
                s is UpdateStatus.Downloading && updating -> TextAction("Hide", onClick = ::later, color = c.ink)
                s is UpdateStatus.Installing -> Unit
                else -> PrimaryButton(
                    when (s) {
                        is UpdateStatus.Failed -> "Try again"
                        is UpdateStatus.Downloading -> "Install when ready"
                        is UpdateStatus.ReadyToInstall -> "Install now"
                        else -> "Update now"
                    },
                    onClick = ::updateNow,
                    modifier = Modifier.padding(start = 8.dp),
                    height = 44.dp,
                )
            }
        },
        dismissButton = {
            if (!busy) TextAction("Later", onClick = ::later, color = c.ink)
        },
    )
}
