@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.launch

/** "Azure OpenAI · gpt-5-mini ▾" — opens the model picker. */
@Composable
fun ModelChip(settings: AppSettings, endpoint: AiEndpoint, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    val model = settings.modelFor(endpoint).ifBlank { "choose model" }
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
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = c.accentText, modifier = Modifier.size(16.dp))
        Text(
            "${endpoint.shortLabel} · $model", maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = GymFitType.meta.copy(fontWeight = GymFitType.bodyStrong.fontWeight), color = c.ink,
            modifier = Modifier.weight(1f, fill = false).padding(start = 6.dp),
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(20.dp))
    }
}

/**
 * Bottom sheet listing the models of every endpoint in [endpoints] (fetched from the
 * server, refreshable), plus a way to type a name the list doesn't show (Azure
 * deployment names, new models). With [switchProvider], choosing a model also makes
 * its endpoint the one the coach uses.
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
    val loading = remember { mutableStateMapOf<String, Boolean>() }
    val errors = remember { mutableStateMapOf<String, String>() }
    var query by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf<AiEndpoint?>(null) }
    val activeEndpoint = s.activeEndpoint()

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

    fun choose(ep: AiEndpoint, model: String, typed: Boolean = false) {
        val name = model.trim()
        container.appScope.launch {
            container.settings.update { cur ->
                val mine = cur.aiUserModels[ep.id].orEmpty()
                cur.copy(
                    aiModels = cur.aiModels + (ep.id to name),
                    aiProvider = if (switchProvider) ep.id else cur.aiProvider,
                    aiUserModels = if (typed && name !in mine) cur.aiUserModels + (ep.id to mine + name) else cur.aiUserModels,
                )
            }
        }
        onDismiss()
    }

    fun forget(ep: AiEndpoint, model: String) {
        container.appScope.launch {
            container.settings.update { cur ->
                cur.copy(aiUserModels = cur.aiUserModels + (ep.id to cur.aiUserModels[ep.id].orEmpty() - model))
            }
        }
    }

    // Fetch the list the first time an endpoint is shown.
    LaunchedEffect(Unit) {
        endpoints.filter { s.hasKey(it.id) && s.aiModelOptions[it.id] == null }.forEach { refresh(it) }
    }

    val total = endpoints.sumOf { s.modelChoices(it).size }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Text("Choose AI model", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            if (total > 12) {
                OutlinedTextField(
                    query, { query = it },
                    placeholder = { Text("Search models") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                for (ep in endpoints) {
                    val models = s.modelChoices(ep).filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }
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
                        if (azure && loading[ep.id] == true) {
                            Text(
                                "Checking which models are deployed on your Azure resource… this can take up to a minute.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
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
                        val selected = s.modelFor(ep) == m && (!switchProvider || activeEndpoint?.id == ep.id)
                        Row(
                            Modifier.fillMaxWidth().clickable { choose(ep, m) }.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = { choose(ep, m) })
                            Text(m, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (s.isUserModel(ep.id, m)) {
                                IconButton(onClick = { forget(ep, m) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove $m from the list", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    item(key = "t-" + ep.id) {
                        TextButton(onClick = { typing = ep }, modifier = Modifier.padding(horizontal = 8.dp)) {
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
        TextInputDialog(
            title = "${ep.shortLabel} model",
            initial = s.modelFor(ep),
            label = if (ep.provider == AiProvider.CUSTOM) "Model or deployment name" else "Model name",
            confirmLabel = "Use",
            onConfirm = { choose(ep, it, typed = true) },
            onDismiss = { typing = null },
        )
    }
}
