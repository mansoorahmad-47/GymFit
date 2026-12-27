package com.gymfit.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.BuildConfig
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.R
import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.CustomApiEndpoint
import com.gymfit.app.data.settings.ThemeMode
import com.gymfit.app.data.settings.inputsFor
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.coach.FreeCoachCard
import androidx.compose.foundation.layout.navigationBarsPadding
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfSheet
import com.gymfit.app.ui.components.GfSwitch
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.ModelPickerSheet
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.RadioDot
import com.gymfit.app.ui.components.SecondaryButton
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
    var expandedId by remember { mutableStateOf<String?>(null) }
    var showFree by rememberSaveable { mutableStateOf(false) }
    var showKeys by rememberSaveable { mutableStateOf(false) }
    var addingApi by remember { mutableStateOf(false) }
    val endpoints = s.settingsEndpoints()
    val activeEndpoint = s.activeEndpoint()

    Column(Modifier.fillMaxSize().background(c.bg).navigationBarsPadding()) {
        GfTopBar(onBack = nav::back, title = "Settings")
        LazyColumn(Modifier.imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
            item { SectionLabel("Your account") }
            item { GoogleAccountCard() }
            item { SectionLabel("AI coach") }
            item {
                GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                    ConnectionLink("Free AI", if (s.hasKey(AiProvider.OPENROUTER_FREE)) "Connected" else "Connect", showFree) { showFree = !showFree }
                    Hairline()
                    ConnectionLink("API connections", endpoints.count { s.hasKey(it.id) }.toString(), showKeys) { showKeys = !showKeys }
                }
            }
            if (showFree) item { FreeCoachCard(s) }
            if (showKeys) {
                item {
                    GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                        endpoints.forEachIndexed { i, ep ->
                            if (i > 0) Hairline()
                            EndpointRow(
                                endpoint = ep,
                                settings = s,
                                inUse = ep.id == activeEndpoint?.id,
                                expanded = expandedId == ep.id,
                                onToggle = { expandedId = if (expandedId == ep.id) null else ep.id },
                                onMakeActive = { scope.launch { container.settings.update { it.copy(aiProvider = ep.id) } } },
                            )
                        }
                    }
                }
                item {
                    SecondaryButton(
                        "Add API connection",
                        onClick = { addingApi = true },
                        icon = Icons.Filled.Add,
                        height = 46.dp,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                }
                item {
                    Text(
                        "Use your own API keys (OpenAI, Claude, Gemini, Azure OpenAI, OpenRouter, Groq…). Keys are stored encrypted on this phone and you can add as many connections as you need.",
                        style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
                    )
                }
            }
            item { SectionLabel("Appearance") }
            item {
                ThemePreviews(s.theme) { mode ->
                    scope.launch { container.settings.update { it.copy(theme = mode) } }
                }
            }

            item { SectionLabel("App updates") }
            if (container.updater.supported) {
                item {
                    GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                        SwitchRow("Check for updates", "On each fresh open + twice a day", s.autoUpdateCheck) { v ->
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

    if (addingApi) {
        AddApiSheet(
            onDismiss = { addingApi = false },
            onAdded = { newId ->
                addingApi = false
                expandedId = newId
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) = Text(text, style = GymFitType.title,
    color = GymFit.colors.ink, modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 10.dp))

@Composable
private fun ConnectionLink(name: String, status: String, opened: Boolean, toggle: () -> Unit) {
    val c = GymFit.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
        Text(status, style = GymFitType.meta, color = c.inkMuted)
        Icon(if (opened) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
            null, tint = c.ink, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun ThemePreviews(current: ThemeMode, choose: (ThemeMode) -> Unit) {
    val c = GymFit.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ThemeMode.entries.forEach { mode ->
            val on = mode == current
            val dark = androidx.compose.ui.graphics.Color(0xFF161719)
            val light = androidx.compose.ui.graphics.Color.White
            val fill = when (mode) {
                ThemeMode.LIGHT -> Brush.linearGradient(listOf(light, light))
                ThemeMode.DARK -> Brush.linearGradient(listOf(dark, dark))
                ThemeMode.SYSTEM -> Brush.linearGradient(0f to light, .499f to light, .5f to dark, 1f to dark)
            }
            val shape = RoundedCornerShape(14.dp)
            Column(Modifier.weight(1f).clip(shape).clickable(role = Role.RadioButton) { choose(mode) }
                .semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.fillMaxWidth().height(94.dp).background(fill, shape)
                    .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.hairline, shape).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.fillMaxWidth(.4f).height(7.dp).background(c.accent, CircleShape))
                    listOf(1f, .7f, 1f).forEachIndexed { i, fraction ->
                        Box(Modifier.fillMaxWidth(fraction).height(if (i == 2) 26.dp else 5.dp)
                            .background(androidx.compose.ui.graphics.Color.Gray.copy(.42f), RoundedCornerShape(5.dp)))
                    }
                }
                Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, style = GymFitType.bodyStrong,
                    color = if (on) c.accentText else c.inkMuted, modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }
}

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
private fun EndpointRow(
    endpoint: AiEndpoint,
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
    val provider = endpoint.provider
    val hasKey = settings.hasKey(endpoint.id)
    val keyState = rememberTextFieldState()
    val key = keyState.text.toString().trim()
    var showKey by remember { mutableStateOf(false) }
    var name by remember(endpoint.id, endpoint.label) {
        mutableStateOf(if (endpoint.label == "Azure / OpenAI-compatible") "" else endpoint.label)
    }
    var baseUrl by remember(endpoint.id, endpoint.baseUrl) { mutableStateOf(endpoint.baseUrl) }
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

    val model = settings.modelFor(endpoint)
    val alias = settings.modelAlias(endpoint.id, model)
    val displayModel = when {
        model.isBlank() -> "choose a model"
        alias.isNotBlank() -> "$alias ($model)"
        else -> model
    }
    val subtitle = buildString {
        append(
            when {
                inUse -> "In use · $displayModel"
                hasKey -> "Connected · $displayModel"
                else -> "Not connected"
            },
        )
        if ((inUse || hasKey) && model.isNotBlank()) append("\n" + settings.inputsFor(endpoint).description)
        if (endpoint.isCustomEntry && provider != AiProvider.CUSTOM) {
            append(" · ${provider.shortLabel}")
        }
    }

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
            Text(endpoint.label, style = GymFitType.bodyStrong, color = c.ink)
            Text(subtitle, style = GymFitType.caption, color = if (inUse) c.accentText else c.inkMuted, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.inkSubtle)
    }

    AnimatedVisibility(expanded) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (endpoint.isCustomEntry) {
                OutlinedTextField(
                    name, { name = it },
                    label = { Text("Connection name") },
                    placeholder = { Text(if (provider == AiProvider.CUSTOM) "Azure OpenAI, OpenRouter, Groq…" else "${provider.shortLabel} (personal/work)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
                )
            }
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
            if (!endpoint.isCustomEntry) {
                provider.keyUrl?.let { url ->
                    Row(Modifier.clickable(role = Role.Button) { uri.openUri(url) }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Get a ${provider.shortLabel} API key", style = GymFitType.bodyStrong, color = c.accentText)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = c.accentText, modifier = Modifier.size(16.dp))
                    }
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
                        if (endpoint.isCustomEntry) {
                            val cleanName = name.trim().ifBlank {
                                if (provider == AiProvider.CUSTOM && AiClient.isAzure(baseUrl)) "Azure OpenAI"
                                else if (provider == AiProvider.CUSTOM) "OpenAI-compatible"
                                else provider.shortLabel
                            }
                            container.settings.saveCustomEndpoint(
                                CustomApiEndpoint(
                                    id = endpoint.id,
                                    name = cleanName,
                                    providerType = provider.id,
                                    baseUrl = if (provider == AiProvider.CUSTOM) baseUrl else "",
                                ),
                                rawKey = key.takeIf { it.isNotBlank() },
                                makeActive = true,
                            )
                        } else {
                            container.settings.update { it.copy(aiProvider = endpoint.id) }
                            if (key.isNotBlank()) container.settings.setApiKey(endpoint.id, key)
                        }
                        keyState.clearText()
                        val latest = container.settings.current().endpointById(endpoint.id) ?: endpoint
                        val listProblem = try {
                            container.coach.refreshModels(latest)
                            null
                        } catch (e: Exception) {
                            e.message?.substringBefore("\n\n")
                        }
                        val chosen = container.settings.current().modelFor(latest)
                        if (chosen.isBlank()) {
                            picking = true
                            "Key saved. Now choose a model" + (listProblem?.let { " (couldn't load the list: $it)" } ?: "") + "."
                        } else {
                            val reply = container.coach.test(latest)
                            "Connected to $chosen (\"$reply\")."
                        }
                    }
                })
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, trackColor = c.surfaceRaised, strokeWidth = 2.dp)
                if (hasKey && !inUse && !busy) TextAction("Use this one", onClick = onMakeActive)
            }
            message?.let { (ok, text) -> Text(text, style = GymFitType.meta, color = if (ok) c.accentText else c.danger) }
            if (picking) ModelPickerSheet(listOf(settings.endpointById(endpoint.id) ?: endpoint), onDismiss = { picking = false }, switchProvider = false)
            if (hasKey || (endpoint.isCustomEntry && endpoint.id != AiProvider.CUSTOM.id)) {
                TextAction(
                    if (endpoint.isCustomEntry) "Delete connection" else "Remove key",
                    color = c.danger,
                    onClick = {
                        scope.launch {
                            if (endpoint.isCustomEntry) {
                                container.settings.deleteCustomEndpoint(endpoint.id)
                            } else {
                                container.settings.setApiKey(endpoint.id, "")
                                container.settings.update { s -> if (s.aiProvider == endpoint.id) s.copy(aiProvider = null) else s }
                            }
                            message = true to if (endpoint.isCustomEntry) "Connection deleted." else "Key removed."
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AddApiSheet(onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val scope = rememberCoroutineScope()
    val types = listOf(AiProvider.CUSTOM, AiProvider.OPENAI, AiProvider.ANTHROPIC, AiProvider.GEMINI)
    var selectedType by remember { mutableStateOf(AiProvider.CUSTOM) }
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    val keyState = rememberTextFieldState()
    var showKey by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    GfSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Add API connection", style = GymFitType.title, color = c.ink)
            Text("Add another OpenAI-compatible server (OpenRouter, Groq, another Azure deployment…) or an extra key.", style = GymFitType.meta, color = c.inkMuted)
            Overline("API type")
            types.forEach { p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.RadioButton) { selectedType = p },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioDot(selected = selectedType == p)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (p == AiProvider.CUSTOM) "OpenAI-compatible (Azure, OpenRouter, Groq…)" else p.label,
                        style = GymFitType.body, color = c.ink,
                    )
                }
            }
            OutlinedTextField(
                name, { name = it },
                label = { Text("Name") },
                placeholder = { Text(if (selectedType == AiProvider.CUSTOM) "e.g. OpenRouter, Groq, Azure West" else "e.g. Work ${selectedType.shortLabel}") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
            )
            if (selectedType == AiProvider.CUSTOM) {
                OutlinedTextField(
                    baseUrl, { baseUrl = it.trim() },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://openrouter.ai/api/v1") },
                    supportingText = { Text("Azure: https://<resource>.openai.azure.com/openai/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
                )
            }
            OutlinedSecureTextField(
                state = keyState,
                label = { Text("API key") },
                placeholder = { Text(selectedType.keyHint) },
                textObfuscationMode = if (showKey) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null, tint = c.inkMuted)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
            )
            error?.let { Text(it, style = GymFitType.meta, color = c.danger) }
            val key = keyState.text.toString().trim()
            val canSave = !busy && key.isNotBlank() && (selectedType != AiProvider.CUSTOM || baseUrl.isNotBlank())
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton("Cancel", onClick = onDismiss, height = 48.dp)
                PrimaryButton(
                    if (busy) "Connecting…" else "Add and connect",
                    enabled = canSave,
                    height = 48.dp,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                val fallback = when {
                                    selectedType == AiProvider.CUSTOM && AiClient.isAzure(baseUrl) -> "Azure OpenAI"
                                    selectedType == AiProvider.CUSTOM -> "OpenAI-compatible"
                                    else -> selectedType.shortLabel
                                }
                                val entry = CustomApiEndpoint(
                                    name = name.trim().ifBlank { fallback },
                                    providerType = selectedType.id,
                                    baseUrl = if (selectedType == AiProvider.CUSTOM) baseUrl else "",
                                )
                                container.settings.saveCustomEndpoint(entry, rawKey = key, makeActive = true)
                                val ep = container.settings.current().endpointById(entry.id)
                                if (ep != null) {
                                    try {
                                        container.coach.refreshModels(ep)
                                    } catch (_: Exception) {
                                    }
                                }
                                busy = false
                                onAdded(entry.id)
                            } catch (e: Exception) {
                                error = e.message ?: "Could not save connection."
                                busy = false
                            }
                        }
                    },
                )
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(
                painter = painterResource(R.drawable.gymfit_logo),
                contentDescription = null,
                modifier = Modifier.size(52.dp)
                    .background(colorResource(R.color.ic_launcher_background), RoundedCornerShape(14.dp))
                    .padding(8.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("GymFit ${BuildConfig.VERSION_NAME}", style = GymFitType.titleSm, color = c.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Tag(if (BuildConfig.SELF_UPDATE) "GitHub build" else "Play build")
                    if (BuildConfig.DEBUG) Tag("debug")
                }
            }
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
