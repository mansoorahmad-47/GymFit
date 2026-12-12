@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.update

import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.BuildConfig
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BackTopBar
import com.gymfit.app.update.ReleaseInfo
import com.gymfit.app.update.UpdateStatus
import kotlinx.coroutines.launch

@Composable
fun UpdateScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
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

    Scaffold(topBar = { BackTopBar("App updates", nav::back) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Installed version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)

            if (!updater.supported) {
                Text(updater.unsupportedReason, style = MaterialTheme.typography.bodyMedium)
                return@Column
            }

            when (val s = status) {
                UpdateStatus.Idle, UpdateStatus.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(12.dp))
                    Text("Checking for updates…")
                }
                is UpdateStatus.UpToDate -> StatusCard(Icons.Default.CheckCircle, "You're up to date", "Last checked ${DateUtils.getRelativeTimeSpanString(s.checkedAt)}.") {
                    OutlinedButton(onClick = { scope.launch { updater.check(true) } }) { Text("Check again") }
                    skipped?.let { v ->
                        TextButton(onClick = {
                            scope.launch {
                                container.settings.update { it.copy(skippedVersion = null) }
                                updater.check(true)
                            }
                        }) { Text("Show skipped version $v") }
                    }
                }
                is UpdateStatus.Available -> {
                    ReleaseCard(s.release)
                    if (updater.canInstall) {
                        Button(onClick = { updater.download(s.release) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Download & install (${formatSize(s.release.apkSize)})")
                        }
                    } else {
                        Text(
                            "This is a debug build, so it can't replace itself with the release version. Install the APK from GitHub instead.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(onClick = { uri.openUri(s.release.pageUrl) }, modifier = Modifier.fillMaxWidth()) { Text("Open release on GitHub") }
                    }
                    TextButton(onClick = { updater.skip(s.release) }) { Text("Skip this version") }
                }
                is UpdateStatus.Downloading -> {
                    ReleaseCard(s.release)
                    Text("Downloading…" + (s.progress?.let { " ${(it * 100).toInt()}%" } ?: ""))
                    if (s.progress != null) LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                is UpdateStatus.ReadyToInstall -> {
                    ReleaseCard(s.release)
                    Button(onClick = updater::install, modifier = Modifier.fillMaxWidth()) { Text("Install now") }
                    Text(
                        "GymFit closes while it updates; open it again afterwards. Your plans and settings are kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is UpdateStatus.Installing -> {
                    ReleaseCard(s.release)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(12.dp))
                        Text("Installing… confirm if Android asks.")
                    }
                }
                is UpdateStatus.Failed -> {
                    StatusCard(Icons.Default.ErrorOutline, "Update problem", s.message, error = true) {
                        OutlinedButton(onClick = { scope.launch { updater.check(true) } }) { Text("Try again") }
                    }
                    s.release?.let { r -> TextButton(onClick = { uri.openUri(r.pageUrl) }) { Text("Download from GitHub instead") } }
                }
            }

            if (updater.canInstall && !context.packageManager.canRequestPackageInstalls()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("One-time permission", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "To install updates, Android needs you to allow GymFit to \"install unknown apps\". " +
                                "You'll be asked the first time; you can also turn it on now.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }) { Text("Open setting") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    error: Boolean = false,
    action: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Text(message, style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}

@Composable
private fun ReleaseCard(release: ReleaseInfo) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null)
                Spacer(Modifier.size(10.dp))
                Text("New: ${release.title}", style = MaterialTheme.typography.titleMedium)
            }
            Text("Version ${release.version}", style = MaterialTheme.typography.bodySmall)
            if (release.notes.isNotBlank()) {
                SelectionContainer {
                    Text(release.notes.take(3000), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String =
    if (bytes <= 0) "?" else "%.1f MB".format(bytes / 1_048_576.0)
