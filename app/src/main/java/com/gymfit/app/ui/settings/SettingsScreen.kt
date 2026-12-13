package com.gymfit.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfSwitch
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.ModelPickerSheet
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.ScreenTitle
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.SegmentedTabs
import com.gymfit.app.ui.components.Tag
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.gfTextFieldColors
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import com.gymfit.app.update.UpdateStatus
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val update by container.updater.status.collectAsStateWithLifecycle()
    val s = settings ?: return
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf<AiProvider?>(null) }
    val activeProvider = s.provider?.takeIf { s.hasKey(it) } ?: AiProvider.entries.firstOrNull { s.hasKey(it) }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        ScreenTitle("Settings")
        LazyColumn(Modifier.imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
            item { SectionLabel("AI coach") }
            item {
                GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                    AiProvider.entries.forEachIndexed { i, p ->
                        if (i > 0) Hairline()
                        ProviderRow(
                            provider = p, settings = s, inUse = p == activeProvider,
                            expanded = expanded == p,
                            onToggle = { expanded = if (expanded == p) null else p },
                            onMakeActive = { scope.launch { container.settings.update { it.copy(aiProvider = p.id) } } },
                        )
                    }
                }
            }
            item {
                Text(
                    "Use your own API key. It's stored encrypted on this phone and only sent to the provider you choose.",
                    style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
                )
            }

            item { SectionLabel("Appearance") }
            item {
                val modes = ThemeMode.entries
                SegmentedTabs(
                    modes.map { m -> m.name.lowercase().replaceFirstChar { it.uppercase() } },
                    modes.indexOf(s.theme),
                    { i -> scope.launch { container.settings.update { it.copy(theme = modes[i]) } } },
                )
            }

            item { SectionLabel("App updates") }
            if (container.updater.supported) {
                item {
                    GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                        SwitchRow("Check for updates", "Twice a day on GitHub", s.autoUpdateCheck) { v ->
                            scope.launch {
                                container.settings.update { it.copy(autoUpdateCheck = v) }
                                container.updater.scheduleBackgroundChecks()
                            }
                        }
                        Hairline()
                        SwitchRow("Download and install", "Installs over this app; your plans are kept", s.autoDownloadUpdates, enabled = s.autoUpdateCheck) { v ->
                            scope.launch { container.settings.update { it.copy(autoDownloadUpdates = v) } }
                        }
                        Hairline()
                        SwitchRow("Only on Wi-Fi", "No mobile data for downloads", s.wifiOnlyDownloads, enabled = s.autoUpdateCheck && s.autoDownloadUpdates) { v ->
                            scope.launch { container.settings.update { it.copy(wifiOnlyDownloads = v) } }
                        }
                    }
                }
                item {
                    val ready = update is UpdateStatus.Available || update is UpdateStatus.ReadyToInstall
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 56.dp).clickable(role = Role.Button) { nav.update() }.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (ready) "Update available" else "Check now", style = GymFitType.bodyStrong, color = c.accentText)
                        if (ready) Box(Modifier.padding(start = 8.dp).size(8.dp).background(c.accent, CircleShape))
                        Text(" · version ${BuildConfig.VERSION_NAME}", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkSubtle)
                    }
                }
            } else {
                item { Text(container.updater.unsupportedReason, style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(horizontal = 8.dp)) }
            }

            item { SectionLabel("About") }
            item { AboutSection() }
        }
    }
}

@Composable
private fun SectionLabel(text: String) = Overline(text, Modifier.padding(start = 8.dp, top = 24.dp, bottom = 8.dp))

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = GymFit.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = GymFitType.bodyStrong, color = if (enabled) c.ink else c.inkSubtle)
            Text(subtitle, style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
        }
        GfSwitch(checked, onChange, enabled = enabled)
    }
}

@Composable
private fun ProviderRow(
    provider: AiProvider,
    settings: AppSettings,
    inUse: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMakeActive: () -> Unit,
) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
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

    val model = settings.modelFor(provider)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (provider == AiProvider.CUSTOM) "Azure / OpenAI-compatible" else provider.label, style = GymFitType.bodyStrong, color = c.ink)
            Text(
                when {
                    inUse -> "In use · " + model.ifBlank { "choose a model" }
                    hasKey -> "Connected · " + model.ifBlank { "choose a model" }
                    else -> "Not connected"
                },
                style = GymFitType.caption, color = if (inUse) c.accentText else c.inkMuted, modifier = Modifier.padding(top = 2.dp),
            )
        }
        Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.inkSubtle)
    }
    AnimatedVisibility(expanded) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (provider == AiProvider.CUSTOM) {
                OutlinedTextField(
                    baseUrl, { baseUrl = it.trim() },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://openrouter.ai/api/v1") },
                    supportingText = { Text("Azure OpenAI: https://<resource>.openai.azure.com/openai/v1, then choose one of your deployments as the model.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
                )
            }
            OutlinedSecureTextField(
                state = keyState,
                label = { Text(if (hasKey) "Replace API key" else "API key") },
                placeholder = { Text(provider.keyHint) },
                textObfuscationMode = if (showKey) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (showKey) "Hide key" else "Show key", tint = c.inkMuted)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
            )
            provider.keyUrl?.let { url ->
                Row(Modifier.clickable(role = Role.Button) { uri.openUri(url) }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Get a ${provider.shortLabel} API key", style = GymFitType.bodyStrong, color = c.accentText)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = c.accentText, modifier = Modifier.size(16.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Overline("Model")
                    Text(model.ifBlank { if (hasKey) "Not chosen yet" else "Picked for you when you save your key" }, style = GymFitType.body, color = c.ink, modifier = Modifier.padding(top = 2.dp))
                }
                SecondaryButton("Change", onClick = { if (hasKey && !busy) picking = true }, height = 40.dp, textColor = if (hasKey) c.ink else c.inkSubtle)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton("Save and test", enabled = !busy && (key.isNotBlank() || hasKey), height = 48.dp, onClick = {
                    run {
                        container.settings.update { s ->
                            s.copy(aiProvider = provider.id, customBaseUrl = if (provider == AiProvider.CUSTOM) baseUrl else s.customBaseUrl)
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
                        val chosen = container.settings.current().modelFor(provider)
                        if (chosen.isBlank()) {
                            picking = true
                            "Key saved. Now choose a model" + (listProblem?.let { " (couldn't load the list: $it)" } ?: "") + "."
                        } else {
                            val reply = container.coach.test(provider)
                            "Connected to $chosen (\"$reply\")."
                        }
                    }
                })
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, trackColor = c.surfaceRaised, strokeWidth = 2.dp)
                if (hasKey && !inUse && !busy) TextAction("Use this one", onClick = onMakeActive)
            }
            message?.let { (ok, text) -> Text(text, style = GymFitType.meta, color = if (ok) c.accentText else c.danger) }
            if (picking) ModelPickerSheet(listOf(provider), onDismiss = { picking = false }, switchProvider = false)
            if (hasKey) {
                TextAction("Remove key", color = c.danger, onClick = {
                    scope.launch {
                        container.settings.setApiKey(provider, "")
                        container.settings.update { s -> if (s.aiProvider == provider.id) s.copy(aiProvider = null) else s }
                        message = true to "Key removed."
                    }
                })
            }
        }
    }
}

@Composable
private fun AboutSection() {
    val uri = LocalUriHandler.current
    val container = LocalAppContainer.current
    val c = GymFit.colors
    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("GymFit ${BuildConfig.VERSION_NAME}", style = GymFitType.bodyStrong, color = c.ink)
            Tag(if (BuildConfig.SELF_UPDATE) "GitHub build" else "Play build")
            if (BuildConfig.DEBUG) Tag("debug")
        }
        Text("${container.catalog.all.size} exercises with movement guides and muscle maps.", style = GymFitType.meta, color = c.inkMuted)
        Text(
            "Exercise guidance is general information, not medical advice. Stop if something hurts and consult a professional.",
            style = GymFitType.meta, color = c.inkMuted,
        )
        Text("Fonts: Inter and Space Grotesk, SIL Open Font License 1.1.", style = GymFitType.caption, color = c.inkSubtle)
        if (container.updater.supported) {
            Row(Modifier.clickable(role = Role.Button) { uri.openUri("https://github.com/${BuildConfig.UPDATE_REPO}") }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Source code and releases", style = GymFitType.bodyStrong, color = c.accentText)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = c.accentText, modifier = Modifier.size(16.dp))
            }
        }
    }
}
