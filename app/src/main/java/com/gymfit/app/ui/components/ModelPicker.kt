@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.FREE_ROUTER
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.inputsFor
import com.gymfit.app.data.settings.ModelInputs
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.launch

/** Shows the active model (using any custom nickname) and opens the model picker. */
@Composable
fun ModelChip(settings: AppSettings, endpoint: AiEndpoint, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    val model = settings.modelFor(endpoint)
    val alias = settings.modelAlias(endpoint.id, model)
    val fav = model.isNotBlank() && settings.isFavorite(endpoint.id, model)
    val label = when {
        alias.isNotBlank() -> alias
        endpoint.provider == AiProvider.OPENROUTER_FREE -> settings.modelDisplayName(endpoint.id, model).substringAfter(": ")
        else -> "${endpoint.shortLabel} · ${model.ifBlank { "choose model" }}"
    }
    Row(
        modifier
            .widthIn(max = 220.dp)
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(c.surfaceRaised)
            .clickable(role = Role.Button, onClickLabel = "Change model", onClick = onClick)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (fav) Icons.Filled.Star else Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = c.accentText,
            modifier = Modifier.size(16.dp),
        )
        Column(Modifier.weight(1f, fill = false).padding(start = 6.dp)) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = GymFitType.meta.copy(fontWeight = GymFitType.bodyStrong.fontWeight), color = c.ink)
            if (model.isNotBlank()) Text(settings.inputsFor(endpoint).label, style = GymFitType.caption, color = c.inkMuted)
        }
        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(20.dp))
    }
}

/**
 * Bottom sheet listing user-starred Favourites followed by the models of every endpoint in [endpoints].
 * Supports starring/unstarring favourites, assigning custom model nicknames, and typing custom model/deployment names.
 */
@Composable
fun ModelPickerSheet(
    endpoints: List<AiEndpoint>,
    onDismiss: () -> Unit,
    switchProvider: Boolean = true,
    onConnectAnother: (() -> Unit)? = null,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return
    val catalogWarning by container.coach.freeCatalogWarning.collectAsStateWithLifecycle()
    val freeChoices = remember(s.freeModels, s.allowFreeModelDataCollection) { s.visibleFreeModels() }
    val loading = remember { mutableStateMapOf<String, Boolean>() }
    val errors = remember { mutableStateMapOf<String, String>() }
    var filter by remember { mutableStateOf<ModelInputs?>(null) }
    var filtering by remember { mutableStateOf(false) }
    fun matches(ep: AiEndpoint, id: String): Boolean {
        val selected = filter ?: return true
        val input = s.inputsFor(ep, id)
        return input.matchesInputs(selected)
    }
    var query by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf<AiEndpoint?>(null) }
    var renaming by remember { mutableStateOf<Pair<AiEndpoint, String>?>(null) }
    val activeEndpoint = s.activeEndpoint()
    val byId = remember(endpoints) { endpoints.associateBy { it.id } }

    fun refresh(ep: AiEndpoint) {
        if (loading[ep.id] == true) return
        loading[ep.id] = true
        errors.remove(ep.id)
        scope.launch {
            try {
                container.coach.refreshModels(ep)
            } catch (e: Exception) {
                errors[ep.id] = e.message?.substringBefore("\n\n") ?: "Couldn't load models."
            } finally {
                loading[ep.id] = false
            }
        }
    }

    fun choose(ep: AiEndpoint, model: String, typed: Boolean = false, alias: String? = null, favorite: Boolean? = null) {
        container.appScope.launch {
            container.settings.selectModel(
                endpointId = ep.id,
                modelId = model,
                switchProvider = switchProvider,
                typed = typed,
                alias = alias,
                favorite = favorite,
            )
        }
        onDismiss()
    }

    fun toggleFavorite(ep: AiEndpoint, model: String) {
        container.appScope.launch { container.settings.toggleFavorite(ep.id, model) }
    }

    fun forget(ep: AiEndpoint, model: String) {
        container.appScope.launch {
            container.settings.update { cur ->
                cur.copy(aiUserModels = cur.aiUserModels + (ep.id to cur.aiUserModels[ep.id].orEmpty() - model))
            }
        }
    }

    // Free model availability changes frequently. Reuse the coach's cached results.
    LaunchedEffect(Unit) {
        if (endpoints.any { it.provider == AiProvider.OPENROUTER_FREE && s.hasKey(it.id) }) {
            container.coach.refreshFreeModels()
        }
        endpoints.filter {
            it.provider != AiProvider.OPENROUTER_FREE && s.hasKey(it.id) && (s.aiModelOptions[it.id] == null || (!AiClient.isAzure(it.baseUrl) && it.id !in s.modelInputs))
        }.forEach { refresh(it) }
    }

    fun freeDescription(id: String): String {
        val model = s.freeModel(id)
        val format = ModelInputs(model?.images == true, model?.audio == true, model?.features.orEmpty()).description
        return when {
            id == FREE_ROUTER -> "$format · Chooses an eligible model"
            id == s.recommendedFreeModel().id -> "Recommended · $format"
            model?.hasVerifiedPrivateEndpoint == false -> "$format · May collect data"
            else -> format
        }
    }

    val needle = query.trim()
    val favEntries = s.favoriteModels.mapNotNull { fav ->
        val ep = byId[fav.endpointId] ?: return@mapNotNull null
        val m = fav.modelId.trim()
        if (m.isBlank() || !matches(ep, m)) return@mapNotNull null
        if (ep.provider == AiProvider.OPENROUTER_FREE && s.freeModel(m) == null) return@mapNotNull null
        if (needle.isNotBlank() &&
            !m.contains(needle, ignoreCase = true) &&
            !s.modelDisplayName(ep.id, m).contains(needle, ignoreCase = true) &&
            !ep.shortLabel.contains(needle, ignoreCase = true)
        ) {
            return@mapNotNull null
        }
        ep to m
    }

    val total = endpoints.sumOf { s.modelChoices(it).size }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Models", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box {
                    TextButton(onClick = { filtering = true }) {
                        Icon(Icons.Default.FilterList, "Filter models", Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(filter?.label ?: "Filter")
                    }
                    DropdownMenu(expanded = filtering, onDismissRequest = { filtering = false }) {
                        listOf(ModelInputs(), ModelInputs(true), ModelInputs(true, true)).forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                leadingIcon = { RadioButton(selected = filter == option, onClick = null) },
                                onClick = { filter = if (filter == option) null else option; filtering = false },
                            )
                        }
                        if (filter != null) DropdownMenuItem(text = { Text("Clear filter") },
                            onClick = { filter = null; filtering = false })
                    }
                }
            }
            if (total > 8 || s.favoriteModels.isNotEmpty()) {
                OutlinedTextField(
                    query, { query = it },
                    placeholder = { Text("Search models or nicknames") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                if (favEntries.isNotEmpty()) {
                    item(key = "h-favorites") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = GymFit.colors.accentText, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Favourites", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    items(favEntries, key = { (ep, m) -> "fav-${ep.id}/$m" }) { (ep, m) ->
                        val alias = s.modelAlias(ep.id, m)
                        val selected = s.modelFor(ep) == m && (!switchProvider || activeEndpoint?.id == ep.id)
                        ModelRow(
                            primary = s.modelDisplayName(ep.id, m),
                            secondary = if (ep.provider == AiProvider.OPENROUTER_FREE) "Free AI · ${freeDescription(m)}"
                                else s.inputsFor(ep, m).description + " · " + ep.shortLabel + if (alias.isNotBlank()) " · $m" else "",
                            selected = selected,
                            favorite = true,
                            onSelect = { choose(ep, m) },
                            onRename = { renaming = ep to m },
                            onToggleFavorite = { toggleFavorite(ep, m) },
                        )
                    }
                    item(key = "div-favorites") {
                        HorizontalDivider(Modifier.padding(top = 6.dp))
                    }
                }

                if (endpoints.any { it.provider == AiProvider.OPENROUTER_FREE && s.hasKey(it.id) }) {
                    item(key = "free-data-privacy") {
                        OpenRouterDataPrivacy(s, Modifier.padding(horizontal = 16.dp))
                    }
                }

                for (ep in endpoints) {
                    val free = ep.provider == AiProvider.OPENROUTER_FREE
                    val models = if (free && freeChoices.isEmpty()) emptyList() else s.modelChoices(ep).filter { m ->
                        if (!matches(ep, m)) return@filter false
                        needle.isBlank() ||
                            m.contains(needle, ignoreCase = true) ||
                            s.modelDisplayName(ep.id, m).contains(needle, ignoreCase = true) ||
                            (free && freeDescription(m).contains(needle, ignoreCase = true))
                    }
                    val azure = ep.provider == AiProvider.CUSTOM && AiClient.isAzure(ep.baseUrl)
                    item(key = "h-" + ep.id) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (azure && ep.shortLabel == "Azure OpenAI") "Your Azure deployments"
                                else if (azure) "${ep.shortLabel} · Azure deployments"
                                else ep.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            if (loading[ep.id] == true) {
                                CircularProgressIndicator(Modifier.size(20.dp).padding(2.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(14.dp))
                            } else if (s.hasKey(ep.id)) {
                                IconButton(onClick = { refresh(ep) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = if (azure) "Check deployments again" else "Reload ${ep.shortLabel} models")
                                }
                            }
                        }
                        if (free && loading[ep.id] != true && catalogWarning != null) {
                            Text(
                                catalogWarning.orEmpty(), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        } else if (free && freeChoices.isEmpty() && loading[ep.id] != true) {
                            Text(
                                "No matching free chat models right now. Refresh the list or choose another connection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        } else if (azure && loading[ep.id] == true) {
                            Text(
                                "Checking which models are deployed on your Azure resource… this can take up to a minute.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        } else if (filter != null && models.isEmpty() && loading[ep.id] != true) {
                            Text("No matching models", style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 16.dp))
                        } else if (azure && models.isEmpty() && s.aiModelOptions[ep.id] != null) {
                            Text(
                                "No deployments found under their model names. Add yours with \"Type a model or deployment name\" below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        errors[ep.id]?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        if (!s.hasKey(ep.id)) {
                            Text(
                                "Save your ${ep.shortLabel} API key to see its models.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                    items(models, key = { ep.id + "/" + it }) { m ->
                        val alias = s.modelAlias(ep.id, m)
                        val selected = s.modelFor(ep) == m && (!switchProvider || activeEndpoint?.id == ep.id)
                        ModelRow(
                            primary = s.modelDisplayName(ep.id, m),
                            secondary = if (free) freeDescription(m) else s.inputsFor(ep, m).description + if (alias.isNotBlank()) " · $m" else "",
                            selected = selected,
                            favorite = s.isFavorite(ep.id, m),
                            onSelect = { choose(ep, m) },
                            onRename = { renaming = ep to m },
                            onToggleFavorite = { toggleFavorite(ep, m) },
                            onRemove = if (s.isUserModel(ep.id, m)) ({ forget(ep, m) }) else null,
                        )
                    }
                    item(key = "t-" + ep.id) {
                        if (!free) TextButton(onClick = { typing = ep }, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (ep.provider == AiProvider.CUSTOM) "Type a model or deployment name" else "Type a model name")
                        }
                        HorizontalDivider(Modifier.padding(top = 4.dp))
                    }
                }
                if (onConnectAnother != null) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(8.dp)) {
                            TextButton(onClick = { onDismiss(); onConnectAnother() }) { Text("Connect another AI provider") }
                        }
                    }
                }
            }
        }
    }

    typing?.let { ep ->
        AddCustomModelDialog(
            endpoint = ep,
            initialModel = s.modelFor(ep),
            onConfirm = { modelId, customName, addToFav ->
                choose(
                    ep,
                    modelId,
                    typed = true,
                    alias = customName.takeIf { it.isNotBlank() },
                    favorite = if (addToFav) true else null,
                )
            },
            onDismiss = { typing = null },
        )
    }

    renaming?.let { (ep, modelId) ->
        RenameModelDialog(
            endpoint = ep,
            modelId = modelId,
            currentAlias = s.modelAlias(ep.id, modelId),
            initial = s.inputsFor(ep, modelId),
            overridden = s.modelKey(ep.id, modelId) in s.inputOverrides,
            onSave = { nextAlias, inputs ->
                container.appScope.launch { container.settings.setModelDetails(ep.id, modelId, nextAlias, inputs) }
            },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun ModelRow(
    primary: String,
    secondary: String?,
    selected: Boolean,
    favorite: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    val c = GymFit.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(primary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!secondary.isNullOrBlank()) {
                Text(
                    secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onRename) {
            Icon(Icons.Outlined.Edit, contentDescription = "Rename model", tint = c.inkMuted, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (favorite) "Remove from favourites" else "Add to favourites",
                tint = if (favorite) c.accentText else c.inkSubtle,
                modifier = Modifier.size(20.dp),
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = "Remove from list", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun RenameModelDialog(
    endpoint: AiEndpoint,
    modelId: String,
    currentAlias: String,
    initial: ModelInputs,
    overridden: Boolean,
    onSave: (String, ModelInputs?) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = GymFit.colors
    var inputs by remember(endpoint.id, modelId) { mutableStateOf(initial) }
    val custom = endpoint.provider == AiProvider.CUSTOM
    var alias by remember(endpoint.id, modelId) { mutableStateOf(currentAlias) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(if (custom) "Model settings" else "Rename model", style = GymFitType.title, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${endpoint.shortLabel} · $modelId", style = GymFitType.caption, color = c.inkMuted)
                OutlinedTextField(
                    alias,
                    { alias = it.take(40) },
                    label = { Text("Custom name") },
                    placeholder = { Text(modelId) },
                    singleLine = true,
                    colors = gfTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (custom) {
                    Text("Supported uploads", style = GymFitType.bodyStrong, color = c.ink)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(inputs.photos, { inputs = inputs.copy(photos = it) })
                        Text("Photos", color = c.ink)
                        Checkbox(inputs.audio, { inputs = inputs.copy(audio = it) })
                        Text("Audio", color = c.ink)
                    }
                    Text("Only enable uploads your server accepts.", style = GymFitType.caption, color = c.inkMuted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(alias.trim(), inputs.takeIf { custom && (overridden || it != initial) })
                onDismiss()
            }) {
                Text("Save", color = c.accentText)
            }
        },
        dismissButton = {
            Row {
                if (currentAlias.isNotBlank() || overridden) {
                    TextButton(onClick = { onSave("", null); onDismiss() }) {
                        Text("Reset", color = c.inkMuted)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = c.ink)
                }
            }
        },
    )
}

@Composable
private fun AddCustomModelDialog(
    endpoint: AiEndpoint,
    initialModel: String,
    onConfirm: (modelId: String, customName: String, addToFav: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = GymFit.colors
    var modelId by remember { mutableStateOf(initialModel) }
    var customName by remember { mutableStateOf("") }
    var addToFav by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("${endpoint.shortLabel} model", style = GymFitType.title, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    modelId,
                    { modelId = it.take(80) },
                    label = { Text(if (endpoint.provider == AiProvider.CUSTOM) "Model or deployment ID" else "Model ID") },
                    singleLine = true,
                    colors = gfTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    customName,
                    { customName = it.take(40) },
                    label = { Text("Custom name (optional)") },
                    placeholder = { Text("e.g. Fast Coach") },
                    singleLine = true,
                    colors = gfTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { addToFav = !addToFav }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = addToFav, onCheckedChange = { addToFav = it })
                    Text("Add to favourites", style = GymFitType.body, color = c.ink)
                }
            }
        },
        confirmButton = {
            val valid = modelId.isNotBlank()
            TextButton(
                enabled = valid,
                onClick = { onConfirm(modelId.trim(), customName.trim(), addToFav); onDismiss() },
            ) {
                Text("Use", color = if (valid) c.accentText else c.inkSubtle)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = c.ink)
            }
        },
    )
}

/** Keeps the privacy choice visible in both the model picker and OpenRouter settings. */
@Composable
internal fun OpenRouterDataPrivacy(settings: AppSettings, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val allowed = settings.allowFreeModelDataCollection
    val id = AiProvider.OPENROUTER_FREE.id
    val connection = settings.aiKeys[id]
    var confirming by remember(connection) { mutableStateOf(false) }
    fun change(value: Boolean) {
        confirming = false
        container.appScope.launch {
            container.settings.update {
                if (it.aiKeys[id] == connection) it.copy(allowFreeModelDataCollection = value) else it
            }
        }
    }

    Row(
        modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Allow data-collecting models", style = GymFitType.bodyStrong, color = GymFit.colors.ink)
            Text(
                when {
                    allowed -> "Providers may store chats, photos and audio or use them for training."
                    settings.freeModels.any { it.images } && settings.visibleFreeModels().none { it.images } ->
                        "No free photo models currently match this privacy setting. You can keep collection off and use another connection for photos."
                    else -> "Only free models with verified private providers are shown."
                },
                style = GymFitType.caption, color = GymFit.colors.inkMuted,
            )
        }
        Switch(
            checked = allowed,
            onCheckedChange = { if (it) confirming = true else change(false) },
            modifier = Modifier.semantics { contentDescription = "Allow data-collecting models" },
        )
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Allow data-collecting models?") },
            text = {
                Text("Providers may store and train on your recent messages, workout details, photos and audio, including earlier messages in this chat. " +
                    "This applies to Automatic and backup models too. Your OpenRouter account rules still apply.")
            },
            confirmButton = { TextButton(onClick = { change(true) }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Keep off") } },
        )
    }
}
