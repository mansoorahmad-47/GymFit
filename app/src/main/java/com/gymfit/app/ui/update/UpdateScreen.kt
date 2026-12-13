package com.gymfit.app.ui.update

import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.BuildConfig
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import com.gymfit.app.update.ReleaseInfo
import com.gymfit.app.update.UpdateStatus
import kotlinx.coroutines.launch

@Composable
fun UpdateScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val updater = container.updater
    val status by updater.status.collectAsStateWithLifecycle()
    val skipped = container.settings.settings.collectAsStateWithLifecycle(initialValue = null).value?.skippedVersion
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uri = LocalUriHandler.current

    LaunchedEffect(Unit) {
        if (updater.supported && (status is UpdateStatus.Idle || status is UpdateStatus.Failed || status is UpdateStatus.UpToDate)) {
            updater.check(userInitiated = true)
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg).navigationBarsPadding()) {
        GfTopBar(onBack = nav::back, title = "App updates")
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!updater.supported) {
                Text(updater.unsupportedReason, style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(horizontal = 8.dp))
                return@Column
            }

            when (val s = status) {
                UpdateStatus.Idle, UpdateStatus.Checking -> GfCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, trackColor = c.surfaceRaised, strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Checking for updates…", style = GymFitType.body, color = c.ink)
                    }
                }
                is UpdateStatus.UpToDate -> StatusCard(Icons.Filled.CheckCircle, "You're up to date", "GymFit ${BuildConfig.VERSION_NAME} · checked ${DateUtils.getRelativeTimeSpanString(s.checkedAt)}") {
                    SecondaryButton("Check again", onClick = { scope.launch { updater.check(true) } })
                    skipped?.let { v ->
                        TextAction("Show skipped version $v", onClick = {
                            scope.launch {
                                container.settings.update { it.copy(skippedVersion = null) }
                                updater.check(true)
                            }
                        })
                    }
                }
                is UpdateStatus.Available -> {
                    ReleaseCard("New version", s.release) {
                        if (updater.canInstall) {
                            PrimaryButton("Download and install · ${formatSize(s.release.apkSize)}", onClick = { updater.download(s.release) }, modifier = Modifier.fillMaxWidth())
                        } else {
                            Text(
                                "This is a debug build, so it can't replace itself with the release version. Install the APK from GitHub instead.",
                                style = GymFitType.meta, color = c.inkMuted,
                            )
                            PrimaryButton("Open release on GitHub", onClick = { uri.openUri(s.release.pageUrl) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                is UpdateStatus.Downloading -> ReleaseCard("Downloading", s.release) {
                    Text("Downloading…" + (s.progress?.let { " ${(it * 100).toInt()}%" } ?: ""), style = GymFitType.meta, color = c.inkMuted)
                    val mod = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    if (s.progress != null) LinearProgressIndicator(progress = { s.progress }, modifier = mod, color = c.accent, trackColor = c.surfaceRaised, drawStopIndicator = {})
                    else LinearProgressIndicator(mod, color = c.accent, trackColor = c.surfaceRaised)
                }
                is UpdateStatus.ReadyToInstall -> ReleaseCard("Ready to install", s.release) {
                    Text("Downloaded and checked · ${formatSize(s.release.apkSize)}", style = GymFitType.meta, color = c.inkMuted)
                    PrimaryButton("Install now", onClick = updater::install, modifier = Modifier.fillMaxWidth())
                    Text(
                        "GymFit closes while it updates; open it again afterwards. Your plans and settings are kept.",
                        style = GymFitType.caption, color = c.inkMuted,
                    )
                }
                is UpdateStatus.Installing -> ReleaseCard("Installing", s.release) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, trackColor = c.surfaceRaised, strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Installing… confirm if Android asks.", style = GymFitType.body, color = c.ink)
                    }
                }
                is UpdateStatus.Failed -> {
                    StatusCard(Icons.Filled.ErrorOutline, "Update problem", s.message, error = true) {
                        SecondaryButton("Try again", onClick = { scope.launch { updater.check(true) } })
                    }
                    s.release?.let { r -> TextAction("Download from GitHub instead", onClick = { uri.openUri(r.pageUrl) }, modifier = Modifier.padding(start = 2.dp)) }
                }
            }

            if (updater.canInstall && !context.packageManager.canRequestPackageInstalls()) {
                GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp), radius = 16.dp) {
                    Text("One-time permission", style = GymFitType.bodyStrong, color = c.ink)
                    Text(
                        "Android asks you once to let GymFit install updates (\"install unknown apps\"). After that they install on their own.",
                        style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp),
                    )
                    TextAction("Open setting", onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }, modifier = Modifier.padding(top = 4.dp))
                }
            }

            val r = (status as? UpdateStatus.Available)?.release
            if (r != null) TextAction("Skip this version", onClick = { updater.skip(r) }, color = c.inkMuted, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun StatusCard(icon: ImageVector, title: String, message: String, error: Boolean = false, action: @Composable () -> Unit) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (error) c.danger else c.accentText)
            Spacer(Modifier.width(10.dp))
            Text(title, style = GymFitType.titleSm, color = c.ink)
        }
        Text(message, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { action() }
    }
}

@Composable
private fun ReleaseCard(label: String, release: ReleaseInfo, content: @Composable () -> Unit) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth(), selected = true) {
        Overline(label, color = c.accentText)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text(release.version, style = GymFitType.display, color = c.ink)
            Text("  you have ${BuildConfig.VERSION_NAME}", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (release.title.isNotBlank() && release.title != release.version && release.title != "v${release.version}") {
            Text(release.title, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(top = 4.dp))
        }
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        if (release.notes.isNotBlank()) {
            Overline("What's new", Modifier.padding(top = 18.dp, bottom = 6.dp))
            SelectionContainer { Text(release.notes.take(3000), style = GymFitType.meta, color = c.ink) }
        }
    }
}

private fun formatSize(bytes: Long): String =
    if (bytes <= 0) "?" else "%.1f MB".format(bytes / 1_048_576.0)
