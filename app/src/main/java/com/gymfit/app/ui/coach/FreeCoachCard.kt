package com.gymfit.app.ui.coach

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.R
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.FREE_ROUTER
import com.gymfit.app.ai.FreeModel
import com.gymfit.app.ai.QuotaState
import com.gymfit.app.ai.SignInState
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.ModelPickerSheet
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.gfTextFieldColors
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.launch

@Composable
internal fun FreeCoachCard(settings: AppSettings, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val connection = container.openRouter
    val uri = LocalUriHandler.current
    val state by connection.signIn.collectAsStateWithLifecycle()
    val c = GymFit.colors
    val free = AiProvider.OPENROUTER_FREE
    val connected = settings.hasKey(free)
    val active = settings.activeEndpoint()?.provider == free
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(connected) {
        if (connected) container.coach.refreshFreeModels()
    }
    if (connected && picking) {
        ModelPickerSheet(
            endpoints = listOfNotNull(settings.endpointById(free.id)),
            onDismiss = { picking = false },
        )
    }
    GfCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(
                painterResource(R.drawable.gymfit_logo),
                contentDescription = null,
                modifier = Modifier.size(44.dp)
                    .background(colorResource(R.color.ic_launcher_background), RoundedCornerShape(12.dp))
                    .padding(7.dp),
            )
            Column {
                Text("Free AI Coach", style = GymFitType.title, color = c.ink)
                Text(
                    if (active) "OpenRouter · In use" else if (connected) "OpenRouter · Connected" else "Powered by OpenRouter",
                    style = GymFitType.meta, color = if (active) c.accentText else c.inkMuted,
                )
            }
        }
        if (!connected && (state == SignInState.Idle || state is SignInState.Failed)) {
            Text(
                "Choose Google on OpenRouter and approve GymFit once. We’ll set up your coach and remember the connection.",
                style = GymFitType.body, color = c.ink, modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                "Start with a free model that accepts photos, or choose another. Your account’s daily limit applies.",
                style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "OpenRouter and the chosen provider receive your recent chat, plan details and attachments. GymFit blocks providers that train on prompts by default.",
                style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 10.dp),
            )
        }
        when (val current = state) {
            SignInState.Preparing, is SignInState.Waiting, SignInState.Connecting -> {
                val waiting = current is SignInState.Waiting
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                    Text(
                        if (waiting) "Waiting for your approval…" else "Connecting to OpenRouter…",
                        style = GymFitType.meta, color = c.ink, modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                    if (waiting) TextAction("Cancel", onClick = connection::cancel)
                }
                if (waiting) {
                    Text(
                        "OpenRouter may show 127.0.0.1 as the return address. That’s this phone. If the browser can’t return, try a one-time code.",
                        style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 6.dp),
                    )
                    TextAction("Use a one-time code instead", onClick = { connection.connect(useCode = true) })
                }
            }
            is SignInState.EnterCode -> {
                // Keep the single-use code out of saved instance state.
                val code = remember(current) { TextFieldState() }
                val value = code.text.toString().trim()
                Text(
                    "Approve GymFit in your browser, then paste the one-time code from OpenRouter here.",
                    style = GymFitType.meta, color = c.ink, modifier = Modifier.padding(top = 12.dp),
                )
                OutlinedSecureTextField(
                    state = code,
                    label = { Text("One-time code") },
                    textObfuscationMode = TextObfuscationMode.Hidden,
                    colors = gfTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                )
                PrimaryButton(
                    "Finish connecting",
                    onClick = { current.submit(value) },
                    enabled = value.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextAction("Cancel", onClick = connection::cancel)
            }
            else -> {
                if (current is SignInState.Failed) {
                    Text(current.message, style = GymFitType.meta, color = c.danger, modifier = Modifier.padding(top = 12.dp))
                }
                if (!connected) {
                    PrimaryButton("Continue with OpenRouter", onClick = { connection.connect() }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                    if (current is SignInState.Failed) {
                        TextAction("Use a one-time code instead", onClick = { connection.connect(useCode = true) })
                    }
                } else {
                    FreeQuotaLine(onReconnect = { connection.connect() })
                    val model = settings.modelDisplayName(free.id, settings.modelFor(free))
                    TextAction("Choose model · $model", onClick = { picking = true })
                    val selected = settings.freeModel(settings.modelFor(free))
                    if (active && selected != null && selected.id != FREE_ROUTER) {
                        ModelPrivacy(selected, settings.freeModelWithCollection == selected.id)
                    }
                    if (!active) {
                        PrimaryButton("Use free AI", onClick = {
                            container.appScope.launch { container.settings.selectModel(free.id, settings.modelFor(free)) }
                        }, modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        "Free models only. Disconnecting removes access from this phone. You can also revoke the key on OpenRouter.",
                        style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 6.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextAction("Manage access", onClick = { uri.openUri("https://openrouter.ai/settings/keys") })
                        TextAction("Disconnect", onClick = connection::disconnect, color = c.danger)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelPrivacy(model: FreeModel, allowed: Boolean) {
    val container = LocalAppContainer.current
    var showDialog by remember(model.id) { mutableStateOf(false) }
    fun setAllowed(value: Boolean) {
        container.appScope.launch {
            container.settings.update { it.copy(freeModelWithCollection = model.id.takeIf { value }) }
        }
        showDialog = false
    }
    TextAction(
        if (allowed) "Stop allowing data collection" else "Model privacy · Collection blocked",
        onClick = { if (allowed) setAllowed(false) else showDialog = true },
    )
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Allow data collection for ${model.name}?") },
            text = {
                Text(
                    "Some free providers require permission to store and train on your messages, workout details and photos. " +
                        "Avoid sharing sensitive information. Your OpenRouter account settings still apply. " +
                        "Switching models or disconnecting turns this permission off.",
                )
            },
            confirmButton = { TextButton(onClick = { setAllowed(true) }) { Text("Allow for this model") } },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Keep blocking") } },
        )
    }
}

@Composable
internal fun FreeQuotaLine(modifier: Modifier = Modifier, onReconnect: () -> Unit) {
    val c = GymFit.colors
    val connection = LocalAppContainer.current.openRouter
    val state by connection.quota.collectAsStateWithLifecycle(initialValue = QuotaState.Loading)
    val text = when (val value = state) {
        QuotaState.Loading -> "Checking free requests…"
        QuotaState.Unavailable -> "Free request count unavailable"
        QuotaState.Reconnect -> "Sign in to OpenRouter again"
        is QuotaState.Ready -> with(value.quota) {
            if (remaining == 0) "No free requests left · Resets at midnight UTC"
            else "$remaining of $limit free requests left today"
        }
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.weight(1f))
        if (state == QuotaState.Reconnect) {
            TextAction("Reconnect", onClick = onReconnect)
        } else {
            IconAction(Icons.Filled.Refresh, "Refresh free request count", connection::refreshQuota, tint = c.inkMuted, enabled = state != QuotaState.Loading)
        }
    }
}
