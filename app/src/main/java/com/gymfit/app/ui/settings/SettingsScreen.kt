@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gymfit.app.ui.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.BuildConfig
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.ThemeMode
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.InfoTag
import com.gymfit.app.ui.components.ModelPickerSheet
import com.gymfit.app.ui.components.SectionHeader
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(s.provider) }

    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        LazyColumn(Modifier.imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp)) {
            item { SectionHeader("AI coach") }
            item {
                Text(
                    "Use your own API key. It's stored encrypted on this phone and only sent to the provider you choose.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            items(AiProvider.entries, key = { it.id }) { p ->
                ProviderCard(
                    provider = p,
                    settings = s,
                    active = s.provider == p || (s.provider == null && s.hasKey(p) && AiProvider.entries.first { s.hasKey(it) } == p),
                    expanded = expanded == p,
                    onToggle = { expanded = if (expanded == p) null else p },
                    onMakeActive = { scope.launch { container.settings.update { it.copy(aiProvider = p.id) } } },
                )
                Spacer(Modifier.size(8.dp))
            }

            item { SectionHeader("Appearance") }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = s.theme == mode,
                            onClick = { scope.launch { container.settings.update { it.copy(theme = mode) } } },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item {
                    SwitchRow("Wallpaper colours", "Use Material You colours from your wallpaper", s.dynamicColor) { v ->
                        scope.launch { container.settings.update { it.copy(dynamicColor = v) } }
                    }
                }
            }

            item { SectionHeader("App updates") }
            if (container.updater.supported) {
                item {
                    SwitchRow("Check for updates", "Look for new versions on GitHub twice a day", s.autoUpdateCheck) { v ->
                        scope.launch {
                            container.settings.update { it.copy(autoUpdateCheck = v) }
                            container.updater.scheduleBackgroundChecks()
                        }
                    }
                }
                item {
                    SwitchRow(
                        "Download & install automatically",
                        "New versions download in the background and install over this app. Your plans are kept.",
                        s.autoDownloadUpdates,
                        enabled = s.autoUpdateCheck,
                    ) { v -> scope.launch { container.settings.update { it.copy(autoDownloadUpdates = v) } } }
                }
                item {
                    SwitchRow("Only on Wi-Fi", "Don't use mobile data for automatic downloads", s.wifiOnlyDownloads, enabled = s.autoUpdateCheck && s.autoDownloadUpdates) { v ->
                        scope.launch { container.settings.update { it.copy(wifiOnlyDownloads = v) } }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.update() }.padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Check now", style = MaterialTheme.typography.bodyLarge)
                            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            } else {
                item {
                    Text(
                        container.updater.unsupportedReason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { SectionHeader("About") }
            item { AboutSection() }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange, enabled = enabled)
    }
}

@Composable
private fun ProviderCard(
    provider: AiProvider,
    settings: AppSettings,
    active: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMakeActive: () -> Unit,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val hasKey = settings.hasKey(provider)
    val keyState = rememberTextFieldState()
    val key = keyState.text.toString().trim()
    var showKey by remember { mutableStateOf(false) }
    var baseUrl by remember(settings.customBaseUrl) { mutableStateOf(settings.customBaseUrl) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun run(block: suspend () -> String) {
        busy = true
        message = null
        scope.launch {
            message = try {
                true to block()
            } catch (e: AiException) {
                false to (e.message ?: "Failed")
            } catch (e: Exception) {
                false to (e.message ?: "Failed")
            }
            busy = false
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = active, onClick = { if (hasKey) onMakeActive() else onToggle() })
            Column(Modifier.weight(1f)) {
                Text(provider.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (hasKey) "Connected · ${settings.modelFor(provider).ifBlank { "choose a model" }}" else "Not connected",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (hasKey) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider()
                if (provider == AiProvider.CUSTOM) {
                    OutlinedTextField(
                        baseUrl, { baseUrl = it.trim() },
                        label = { Text("Base URL") },
                        placeholder = { Text("https://openrouter.ai/api/v1") },
                        supportingText = {
                            Text("Azure OpenAI: https://<resource>.openai.azure.com/openai/v1 and enter your deployment name as the model.")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }
                OutlinedSecureTextField(
                    state = keyState,
                    label = { Text(if (hasKey) "Replace API key" else "API key") },
                    placeholder = { Text(provider.keyHint) },
                    textObfuscationMode = if (showKey) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = if (showKey) "Hide key" else "Show key")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                provider.keyUrl?.let { url ->
                    TextButton(onClick = { uri.openUri(url) }, contentPadding = PaddingValues(0.dp)) {
                        Text("Get a ${provider.shortLabel} API key")
                        Spacer(Modifier.size(4.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Model", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            settings.modelFor(provider).ifBlank { if (hasKey) "Not chosen yet" else "Picked for you when you save your key" },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    OutlinedButton(enabled = hasKey && !busy, onClick = { picking = true }) { Text("Change") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(enabled = !busy && (key.isNotBlank() || hasKey), onClick = {
                        run {
                            container.settings.update { s ->
                                s.copy(
                                    aiProvider = provider.id,
                                    customBaseUrl = if (provider == AiProvider.CUSTOM) baseUrl else s.customBaseUrl,
                                )
                            }
                            if (key.isNotBlank()) container.settings.setApiKey(provider, key)
                            keyState.clearText()
                            // Fetch the models this key can use; picks a default if none is chosen yet.
                            val listProblem = try {
                                container.coach.refreshModels(provider)
                                null
                            } catch (e: Exception) {
                                e.message?.substringBefore("\n\n")
                            }
                            val model = container.settings.current().modelFor(provider)
                            if (model.isBlank()) {
                                picking = true
                                "Key saved. Now choose a model" + (listProblem?.let { " (couldn't load the list: $it)" } ?: "") + "."
                            } else {
                                val reply = container.coach.test(provider)
                                "Connected to $model (\"$reply\")."
                            }
                        }
                    }) { Text("Save & test") }
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                message?.let { (ok, text) ->
                    Text(text, style = MaterialTheme.typography.bodySmall, color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
                if (picking) {
                    ModelPickerSheet(listOf(provider), onDismiss = { picking = false }, switchProvider = false)
                }
                if (hasKey) {
                    TextButton(onClick = {
                        scope.launch {
                            container.settings.setApiKey(provider, "")
                            container.settings.update { s -> if (s.aiProvider == provider.id) s.copy(aiProvider = null) else s }
                            message = true to "Key removed."
                        }
                    }, contentPadding = PaddingValues(0.dp)) { Text("Remove key", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun AboutSection() {
    val uri = LocalUriHandler.current
    val container = LocalAppContainer.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("GymFit ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
            InfoTag(if (BuildConfig.SELF_UPDATE) "GitHub build" else "Play build")
            if (BuildConfig.DEBUG) InfoTag("debug")
        }
        Text(
            "${container.catalog.all.size} exercises with animations and muscle maps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Exercise guidance is general information, not medical advice. Stop if something hurts and consult a professional.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (container.updater.supported) {
            TextButton(onClick = { uri.openUri("https://github.com/${BuildConfig.UPDATE_REPO}") }, contentPadding = PaddingValues(0.dp)) {
                Text("Source code & releases")
                Spacer(Modifier.size(4.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}
