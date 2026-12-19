@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.coach

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.gymfit.app.data.settings.inputsFor
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.GeneratedPlan
import com.gymfit.app.data.chat.ChatImageStore
import com.gymfit.app.data.chat.StoredChatImage
import com.gymfit.app.data.chat.StoredMessage
import com.gymfit.app.data.chat.turnAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.AppSettings
import kotlinx.coroutines.launch
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BottomActionBar
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.GfSheet
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.IntSlider
import com.gymfit.app.ui.components.ModelChip
import com.gymfit.app.ui.components.ModelPickerSheet
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.RadioDot
import com.gymfit.app.ui.components.ScreenTitle
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.SegmentedTabs
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.gfTextFieldColors
import com.gymfit.app.ui.components.prettyReps
import com.gymfit.app.ui.navigation.SettingsRoute
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType

private val STEP_NAMES = listOf("Method", "Goal", "Experience", "Equipment", "Time & notes")

private val GOAL_NOTES = mapOf(
    "Build muscle" to "More size: moderate weights, 8–12 reps",
    "Get stronger" to "Heavier lifts, lower reps, longer rest",
    "Lose fat" to "Keep muscle while you diet, shorter rest",
    "General fitness" to "A balanced mix for health and energy",
)

private val LEVEL_NOTES = mapOf(
    "Beginner" to "Less than a year of regular training",
    "Intermediate" to "1–3 years, you know the main lifts",
    "Advanced" to "3+ years, chasing small gains",
)

@Composable
fun CoachScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val vm: CoachViewModel = viewModel { CoachViewModel(container) }
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return
    val configured = s.configuredEndpoints()
    val endpoint = s.activeEndpoint()
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var pickingModel by remember { mutableStateOf(false) }

    // Keys saved before model lists existed: fetch the list once so a default gets chosen.
    LaunchedEffect(endpoint?.id) {
        if (endpoint?.provider == AiProvider.OPENROUTER_FREE) {
            container.coach.refreshFreeModels()
        } else if (endpoint != null && s.aiModelOptions[endpoint.id] == null) {
            try {
                container.coach.refreshModels(endpoint)
            } catch (_: Exception) {
                // The picker shows the error if the user opens it.
            }
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        ScreenTitle("AI Coach") {
            if (endpoint != null) ModelChip(s, endpoint, onClick = { pickingModel = true })
        }
        if (endpoint == null) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { FreeCoachCard(s) }
                if (configured.isNotEmpty()) {
                    item { SecondaryButton("Choose a connected model", onClick = { pickingModel = true }, modifier = Modifier.fillMaxWidth()) }
                }
                item { SecondaryButton("Use your own API key", onClick = { nav.tab(SettingsRoute) }, modifier = Modifier.fillMaxWidth()) }
            }
            return@Column
        }
        if (endpoint.provider == AiProvider.OPENROUTER_FREE) {
            FreeQuotaLine(Modifier.padding(start = 24.dp, end = 8.dp), onReconnect = { nav.tab(SettingsRoute) })
            val fallbackNotice by container.coach.freeModelNotice.collectAsStateWithLifecycle()
            fallbackNotice?.let {
                Text(it, style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(horizontal = 24.dp))
            }
            if (s.allowFreeModelDataCollection) {
                Text(
                    "Providers may store chats, photos and audio for training.",
                    style = GymFitType.caption, color = c.accentText, modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
        SegmentedTabs(listOf("Build a plan", "Chat"), mode, { mode = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        if (mode == 0) PlanBuilder(vm, nav) else Chat(vm, s, endpoint, onOpenModelPicker = { pickingModel = true }, onPlanReady = { mode = 0 })
    }

    if (pickingModel) {
        ModelPickerSheet(endpoints = configured, onDismiss = { pickingModel = false }, onConnectAnother = { nav.tab(SettingsRoute) })
    }
}

@Composable
private fun PlanBuilder(vm: CoachViewModel, nav: AppNavigator) {
    val c = GymFit.colors
    val result = vm.result
    if (result != null) {
        PlanPreview(result, onSave = { vm.save { id -> nav.newPlan(id) } }, onRetry = vm::generate, onDiscard = vm::discardResult)
        return
    }
    if (vm.generating) {
        GfCard(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), color = c.accent, trackColor = c.surfaceRaised, strokeWidth = 3.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Building your plan", style = GymFitType.bodyStrong, color = c.ink)
                    Text("Picking exercises for every day. This can take up to a minute.", style = GymFitType.meta, color = c.inkMuted)
                }
            }
            TextAction("Cancel", onClick = vm::cancel, modifier = Modifier.align(Alignment.End).padding(top = 8.dp))
        }
        return
    }

    val step = vm.step.coerceIn(STEP_NAMES.indices)
    val method = WorkoutMethods.byId(vm.methodId)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Overline("Step ${step + 1} of ${STEP_NAMES.size} · ${STEP_NAMES[step]}", Modifier.weight(1f))
            if (step > 0 && method != null) Text(method.name, style = GymFitType.caption, color = c.inkMuted)
        }
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            STEP_NAMES.indices.forEach { i ->
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i <= step) c.accent else c.surfaceRaised))
            }
        }
        LazyColumn(Modifier.weight(1f).imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                0 -> {
                    item { Question("Which way do you want to split your week?") }
                    items(WorkoutMethods.all, key = { it.id }) { m ->
                        ChoiceCard(m.name, "${m.daysPerWeek} · ${m.level}", vm.methodId == m.id) { vm.methodId = m.id }
                    }
                    if (vm.methodId == WorkoutMethods.CUSTOM.id) item {
                        SliderBlock("Training days", "${vm.customDays} days") { IntSlider(vm.customDays, 2..7) { vm.customDays = it } }
                    }
                }
                1 -> {
                    item { Question("What's your main goal?") }
                    items(AiCoach.GOALS) { g -> ChoiceCard(g, GOAL_NOTES[g].orEmpty(), vm.goal == g) { vm.goal = g } }
                }
                2 -> {
                    item { Question("How long have you been training?") }
                    items(AiCoach.LEVELS) { l -> ChoiceCard(l, LEVEL_NOTES[l].orEmpty(), vm.level == l) { vm.level = l } }
                }
                3 -> {
                    item { Question("What can you use at your gym?") }
                    item {
                        Text("The coach only picks exercises for the equipment you select.", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                    item {
                        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Equipment.entries.forEach { e ->
                                GfChip(e.label, selected = e in vm.equipment, onClick = { vm.equipment = if (e in vm.equipment) vm.equipment - e else vm.equipment + e })
                            }
                        }
                    }
                    item {
                        val all = vm.equipment.size == Equipment.entries.size
                        TextAction(if (all) "Clear all" else "Select all", onClick = { vm.equipment = if (all) emptySet() else Equipment.entries.toSet() })
                    }
                }
                else -> {
                    item { Question("How long are your sessions?") }
                    item { SliderBlock("Session length", "${vm.sessionMinutes} min") { IntSlider(vm.sessionMinutes, 30..120, step = 5) { vm.sessionMinutes = it } } }
                    item { SliderBlock("Exercises per day", "${vm.exercisesPerDay}") { IntSlider(vm.exercisesPerDay, 3..9) { vm.exercisesPerDay = it } } }
                    item { Overline("Muscles to focus on (optional)", Modifier.padding(start = 8.dp, top = 12.dp)) }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Muscle.entries.forEach { m ->
                                GfChip(m.label, selected = m in vm.priorities, height = 40.dp, onClick = { vm.priorities = if (m in vm.priorities) vm.priorities - m else vm.priorities + m })
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            vm.notes, { vm.notes = it.take(500) },
                            label = { Text("Anything else? Injuries, preferences…") },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            minLines = 2, colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
                        )
                    }
                }
            }
            vm.error?.let { item { ErrorCard(it) } }
        }
        BottomActionBar {
            if (step > 0) SecondaryButton("Back", onClick = { vm.step = step - 1 }, height = 52.dp, radius = 16.dp)
            val last = step == STEP_NAMES.lastIndex
            PrimaryButton(
                if (last) "Build my plan" else "Next: ${STEP_NAMES[step + 1].lowercase()}",
                onClick = { if (last) vm.generate() else vm.step = step + 1 },
                enabled = step != 3 || vm.equipment.isNotEmpty(),
                icon = if (last) Icons.Filled.AutoAwesome else null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Question(text: String) {
    Text(text, style = GymFitType.title, color = GymFit.colors.ink, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp))
}

@Composable
private fun ChoiceCard(title: String, note: String, selected: Boolean, onClick: () -> Unit) {
    val c = GymFit.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.hairline, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = GymFitType.bodyStrong, color = c.ink)
            if (note.isNotBlank()) Text(note, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun SliderBlock(label: String, value: String, slider: @Composable () -> Unit) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
            Text(value, style = GymFitType.stat, color = c.ink)
        }
        slider()
    }
}

@Composable
private fun ErrorCard(message: String) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth().padding(vertical = 8.dp), padding = PaddingValues(14.dp), radius = 16.dp) {
        Text("Something went wrong", style = GymFitType.bodyStrong, color = c.danger)
        Text(message, style = GymFitType.meta, color = c.ink, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun PlanPreview(generated: GeneratedPlan, onSave: () -> Unit, onRetry: () -> Unit, onDiscard: () -> Unit) {
    val c = GymFit.colors
    val catalog = LocalAppContainer.current.catalog
    val plan = generated.plan
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(Modifier.padding(horizontal = 8.dp)) {
                    Overline("Your new plan", color = c.accentText)
                    Text(plan.name, style = GymFitType.heading, color = c.ink, modifier = Modifier.padding(top = 4.dp))
                    Text(
                        "${WorkoutMethods.byId(plan.methodId)?.name ?: "Custom"} · ${plan.days.size} days · ${plan.days.sumOf { it.exercises.size }} exercises",
                        style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp),
                    )
                    if (plan.notes.isNotBlank()) Text(plan.notes, style = GymFitType.body, color = c.ink, modifier = Modifier.padding(top = 10.dp))
                    if (generated.skipped.isNotEmpty()) {
                        Text(
                            "Left out (not in the exercise library): ${generated.skipped.joinToString()}",
                            style = GymFitType.meta, color = c.danger, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            items(plan.days, key = { it.id }) { day ->
                GfCard(Modifier.fillMaxWidth(), radius = 16.dp) {
                    Text(day.name, style = GymFitType.titleSm, color = c.ink)
                    day.exercises.forEach { e ->
                        Row(Modifier.padding(top = 8.dp)) {
                            Text(catalog.get(e.exerciseId)?.name ?: e.exerciseId, Modifier.weight(1f), style = GymFitType.body, color = c.ink)
                            Text("${e.sets} × ${prettyReps(e.reps)}", style = GymFitType.meta, color = c.inkMuted)
                        }
                    }
                }
            }
            item {
                Text(
                    "After saving you can swap, add or remove any exercise.",
                    style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
        BottomActionBar {
            SecondaryButton("Change answers", onClick = onDiscard, height = 52.dp, radius = 16.dp)
            IconAction(Icons.Filled.AutoAwesome, "Build again", onClick = onRetry, tint = c.accentText)
            PrimaryButton("Save plan", onClick = onSave, modifier = Modifier.weight(1f))
        }
    }
}

private val STARTERS = listOf(
    "Make me a 6-day Push Pull Legs plan to build muscle",
    "I only have dumbbells. What should my leg day look like?",
    "What can I do instead of barbell back squats?",
    "How many sets per muscle per week should I do?",
)

private val EDIT_STARTERS = listOf(
    "Add face pulls to my pull day",
    "Replace barbell bench press with dumbbell bench press",
    "Make my leg day shorter: 4 exercises max",
    "Swap anything that needs a barbell for dumbbells or machines",
)

@Composable
private fun Chat(
    vm: CoachViewModel,
    settings: AppSettings,
    endpoint: AiEndpoint,
    onOpenModelPicker: () -> Unit,
    onPlanReady: () -> Unit,
) {
    val c = GymFit.colors
    val messages by vm.messages.collectAsStateWithLifecycle()
    val plan by vm.currentPlan.collectAsStateWithLifecycle()
    val composer = remember { FocusRequester() }
    LaunchedEffect(vm.focusDraft, vm.attachingImages) {
        if (vm.focusDraft && !vm.attachingImages) {
            composer.requestFocus()
            vm.focusDraft = false
        }
    }
    val input = vm.draft
    val caps = settings.inputsFor(endpoint)
    val incompatible = vm.pendingImages.any { if (it.isAudio) !caps.audio else !caps.photos }
    val latestPrompt = messages.lastOrNull { it.fromUser }
    var confirm by remember { mutableStateOf<Pair<StoredMessage, PromptAction>?>(null) }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addImages(listOf(uri), audio = true)
    }
    var history by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<StoredChatImage?>(null) }
    val listState = rememberLazyListState()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ChatImageStore.MAX_ATTACHMENTS)) { uris ->
        vm.addImages(uris)
    }
    LaunchedEffect(messages.size, vm.sending, vm.chatError) {
        val count = messages.size + (if (vm.sending) 1 else 0) + (if (vm.chatError != null) 1 else 0)
        if (count > 0) listState.animateScrollToItem(count - 1)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline(if (plan != null) "Coach can edit" else "No plan yet")
                Text(
                    plan?.name ?: "Ask for a plan, then tap Create plan",
                    style = GymFitType.meta, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            TextAction("New chat", onClick = vm::newChat)
            IconAction(Icons.Filled.History, "Chat history", onClick = { history = true }, tint = c.inkMuted)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty()) {
                item {
                    Text(
                        if (plan != null) "Ask anything about training or tell me what to change in \"${plan?.name}\"."
                        else "Ask anything about training or describe the plan you want and tap \"Create plan from this chat\".",
                        style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                items((if (plan != null) EDIT_STARTERS else emptyList()) + STARTERS) { s ->
                    Text(
                        s, style = GymFitType.body, color = c.ink,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, c.borderControl, RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button, enabled = !incompatible && !vm.attachingImages) { vm.send(s) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
            items(messages, key = { it.id }) { m ->
                Bubble(m, onImageClick = { previewImage = it })
                PromptActions(
                    m, latestPrompt?.id == m.id,
                    enabled = !vm.sending && !vm.generating && !vm.attachingImages,
                    draftEmpty = input.isEmpty() && vm.pendingImages.isEmpty(),
                ) { action ->
                    if (action == PromptAction.Edit) vm.changePrompt(m, action)
                    else confirm = m to action
                }
                if (m.changes.isNotEmpty()) ChangesCard(m, canUndo = vm.canUndo(m, plan), onUndo = { vm.undo(m) })
            }
            if (vm.sending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, trackColor = c.surfaceRaised, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Thinking…", style = GymFitType.meta, color = c.inkMuted)
                    }
                }
            }
            vm.chatError?.let { err ->
                item {
                    ErrorCard(err)
                    if (messages.lastOrNull()?.fromUser == true) TextAction("Try again", onClick = vm::retry)
                }
            }
        }
        if (messages.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(
                    if (vm.generating) "Creating plan…" else "Create plan from this chat",
                    onClick = { if (!vm.generating && !vm.sending) vm.planFromChat(onPlanReady) },
                    icon = Icons.Filled.AutoAwesome, tonal = true, height = 40.dp,
                )
            }
        }
        val container = LocalAppContainer.current
        ChatModelBar(
            settings = settings,
            activeEndpoint = endpoint,
            enabled = !vm.sending,
            onOpenModelPicker = onOpenModelPicker,
            onSelectFavorite = { favEp, favModel ->
                container.appScope.launch { container.settings.selectModel(favEp.id, favModel, switchProvider = true) }
            },
        )
        if (incompatible) {
            TextAction(
                "Switch models or remove unsupported attachments",
                onClick = onOpenModelPicker,
            )
        }
        if (vm.pendingImages.isNotEmpty()) {
            LazyRow(
                Modifier.fillMaxWidth().background(c.surfaceBar).padding(top = 8.dp, start = 12.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(vm.pendingImages, key = { it.fileName }) { img ->
                    Box(Modifier.size(64.dp)) {
                        if (img.isAudio) AudioTile() else StoredChatBitmap(
                            image = img,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).clickable { previewImage = img },
                        )
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(c.bg.copy(alpha = 0.85f))
                                .clickable(role = Role.Button, onClickLabel = "Remove attachment") { vm.removePendingImage(img.fileName) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = c.ink, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(c.surfaceBar).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.attachingImages) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                }
            } else {
                if (caps.audio) IconAction(
                    Icons.Outlined.AudioFile, "Attach audio (MP3 or WAV, up to 4 MB)",
                    enabled = !vm.sending && vm.pendingImages.none { it.isAudio } && vm.pendingImages.size < ChatImageStore.MAX_ATTACHMENTS,
                    tint = c.inkMuted,
                    onClick = { audioPicker.launch(arrayOf("audio/mpeg", "audio/wav", "audio/x-wav")) },
                )
                if (caps.photos) IconAction(
                    Icons.Outlined.AddPhotoAlternate,
                    "Attach photos",
                    enabled = !vm.sending && vm.pendingImages.size < ChatImageStore.MAX_ATTACHMENTS,
                    tint = if (vm.pendingImages.size < ChatImageStore.MAX_ATTACHMENTS) c.inkMuted else c.inkSubtle,
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
            }
            OutlinedTextField(
                input, { vm.draft = it },
                enabled = !vm.attachingImages,
                modifier = Modifier.weight(1f).focusRequester(composer),
                placeholder = { Text(if (plan != null) "Ask, or tell me what to change" else "Message your coach", color = c.inkMuted) },
                maxLines = 5, colors = gfTextFieldColors(), shape = RoundedCornerShape(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            val canSend = (input.isNotBlank() || vm.pendingImages.isNotEmpty()) && !incompatible && !vm.sending && !vm.attachingImages
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(999.dp)).background(if (canSend) c.accent else c.surfaceRaised)
                    .clickable(enabled = canSend, role = Role.Button) { vm.send(input); vm.draft = "" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = if (canSend) c.onAccent else c.inkSubtle, modifier = Modifier.size(20.dp)) }
        }
    }

    confirm?.let { (prompt, action) ->
        val undo = action == PromptAction.Undo
        val affected = messages.turnAt(prompt.id)
        val planWarning = if (affected.any { it.before != null && !it.undone })
            " This keeps the plan changes and removes their Undo button. Undo those changes first if needed." else ""
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (undo) "Undo send?" else "Delete this exchange?") },
            text = {
                Text((if (undo) "Return the prompt to the composer and remove its reply."
                    else "Remove this prompt, its attachments and its reply from this chat.") + planWarning)
            },
            confirmButton = {
                TextAction(if (undo) "Undo send" else "Delete", onClick = {
                    confirm = null
                    vm.changePrompt(prompt, action)
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { confirm = null }) },
        )
    }
    if (history) HistorySheet(vm, onDismiss = { history = false })
    previewImage?.let { img ->
        Dialog(onDismissRequest = { previewImage = null }) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.bg).clickable { previewImage = null }) {
                StoredChatBitmap(img, Modifier.fillMaxWidth().heightIn(max = 460.dp), contentScale = ContentScale.Fit)
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(c.surface.copy(alpha = 0.85f))
                        .clickable { previewImage = null },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = c.ink, modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

@Composable
private fun AudioTile() {
    Column(Modifier.size(64.dp).background(GymFit.colors.surfaceRaised, RoundedCornerShape(10.dp)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.AudioFile, null, tint = GymFit.colors.ink)
        Text("Audio", style = GymFitType.caption, color = GymFit.colors.inkMuted)
    }
}

@Composable
private fun PromptActions(
    message: StoredMessage,
    latest: Boolean,
    enabled: Boolean,
    draftEmpty: Boolean,
    act: (PromptAction) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val tint = GymFit.colors.inkMuted
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start) {
        IconAction(Icons.Outlined.ContentCopy, "Copy message", tint = tint, enabled = message.content.isNotBlank(),
            onClick = { clipboard.setText(AnnotatedString(message.content)) })
        if (message.fromUser) {
            IconAction(Icons.Outlined.Edit, "Edit and reuse prompt", tint = tint, enabled = enabled && draftEmpty,
                onClick = { act(PromptAction.Edit) })
            if (latest) IconAction(Icons.AutoMirrored.Filled.Undo, "Undo send", tint = tint, enabled = enabled && draftEmpty,
                onClick = { act(PromptAction.Undo) })
            IconAction(Icons.Filled.DeleteOutline, "Delete prompt and reply", tint = tint, enabled = enabled,
                onClick = { act(PromptAction.Delete) })
        }
    }
}

@Composable
private fun StoredChatBitmap(image: StoredChatImage, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val store = LocalAppContainer.current.chats.imageStore
    val c = GymFit.colors
    val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = image.fileName) {
        value = withContext(Dispatchers.IO) {
            val file = store.fileOf(image.fileName)
            if (!file.exists()) null else runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
        }
    }
    if (bmp != null) {
        Image(bitmap = bmp!!, contentDescription = "Attached photo", contentScale = contentScale, modifier = modifier)
    } else {
        Box(modifier.background(c.surfaceRaised))
    }
}

@Composable
private fun Bubble(m: StoredMessage, onImageClick: (StoredChatImage) -> Unit) {
    val c = GymFit.colors
    val mine = m.fromUser
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .background(if (mine) c.surfaceRaised else c.surface, shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (m.images.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    m.images.forEach { img ->
                        if (img.isAudio) AudioTile() else StoredChatBitmap(
                            image = img,
                            modifier = Modifier
                                .size(if (m.images.size == 1) 160.dp else 96.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onImageClick(img) },
                        )
                    }
                }
            }
            if (m.content.isNotBlank()) {
                SelectionContainer {
                    Text(m.content, color = c.ink, style = GymFitType.body)
                }
            }
        }
    }
}

/** What the coach changed in the plan, with undo. */
@Composable
private fun ChangesCard(m: StoredMessage, canUndo: Boolean, onUndo: () -> Unit) {
    val c = GymFit.colors
    val applied = m.changes.filterNot { it.startsWith("Skipped: ") }
    val skipped = m.changes.filter { it.startsWith("Skipped: ") }.map { it.removePrefix("Skipped: ") }
    GfCard(Modifier.widthIn(max = 340.dp), padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), radius = 16.dp, selected = applied.isNotEmpty() && !m.undone) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (m.undone) Icons.AutoMirrored.Filled.Undo else Icons.Filled.Check, contentDescription = null, tint = if (m.undone) c.inkSubtle else c.accentText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    m.undone -> "Changes undone"
                    applied.isEmpty() -> "Nothing changed"
                    else -> "Plan updated · ${m.planName}"
                },
                style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f),
            )
        }
        applied.forEach { line ->
            Text("· $line", style = GymFitType.meta, color = if (m.undone) c.inkSubtle else c.ink, modifier = Modifier.padding(top = 4.dp))
        }
        if (skipped.isNotEmpty()) {
            Text("Not done: " + skipped.joinToString("; "), style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 6.dp))
        }
        if (canUndo) TextAction("Undo", onClick = onUndo, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun HistorySheet(vm: CoachViewModel, onDismiss: () -> Unit) {
    val c = GymFit.colors
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    GfSheet(onDismiss) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Chats", style = GymFitType.title, color = c.ink, modifier = Modifier.weight(1f))
            TextAction("New chat", onClick = { vm.newChat(); onDismiss() })
        }
        if (conversations.isEmpty()) {
            Text("No saved chats yet.", style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
            items(conversations, key = { it.id }) { conv ->
                Hairline()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button) { vm.openChat(conv.id); onDismiss() }.padding(start = 20.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(conv.title.ifBlank { "Chat" }, style = GymFitType.bodyStrong, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${conv.messages.size} messages · " + DateUtils.getRelativeTimeSpanString(conv.updatedAt),
                            style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    IconAction(Icons.Filled.DeleteOutline, "Delete chat ${conv.title}", onClick = { vm.deleteChat(conv.id) }, tint = c.inkSubtle)
                }
            }
        }
    }
}

@Composable
private fun ChatModelBar(
    settings: AppSettings,
    activeEndpoint: AiEndpoint,
    enabled: Boolean,
    onOpenModelPicker: () -> Unit,
    onSelectFavorite: (AiEndpoint, String) -> Unit,
) {
    val c = GymFit.colors
    val activeModel = settings.modelFor(activeEndpoint)
    val activeLabel = settings.modelDisplayName(activeEndpoint.id, activeModel).ifBlank { "Choose model" }
    val favorites = settings.activeFavorites()
    Hairline()
    LazyRow(
        Modifier.fillMaxWidth().background(c.surfaceBar),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "model-picker") {
            Row(
                Modifier
                    .heightIn(min = 32.dp)
                    .widthIn(max = 200.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.surfaceRaised)
                    .border(1.dp, c.borderControl, RoundedCornerShape(999.dp))
                    .clickable(enabled = enabled, role = Role.Button, onClick = onOpenModelPicker)
                    .padding(start = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = c.accentText, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(activeLabel, style = GymFitType.caption, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(settings.inputsFor(activeEndpoint).label, style = GymFitType.caption, color = c.inkMuted)
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select model", tint = c.inkMuted, modifier = Modifier.size(18.dp))
            }
        }
        if (favorites.isEmpty()) {
            item(key = "add-favorites") {
                Row(
                    Modifier
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.surface)
                        .border(1.dp, c.borderControl, RoundedCornerShape(999.dp))
                        .clickable(enabled = enabled, role = Role.Button, onClick = onOpenModelPicker)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add favourites", style = GymFitType.caption, color = c.inkMuted, maxLines = 1)
                }
            }
        } else {
            items(favorites, key = { (ep, m) -> "chat-fav-${ep.id}/$m" }) { (favEp, favModel) ->
                val selected = favEp.id == activeEndpoint.id && activeModel == favModel
                Row(
                    Modifier
                        .heightIn(min = 32.dp)
                        .widthIn(max = 180.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) c.accent else c.surface)
                        .border(1.dp, if (selected) c.accent else c.borderControl, RoundedCornerShape(999.dp))
                        .clickable(enabled = enabled, role = Role.Tab, onClick = { onSelectFavorite(favEp, favModel) })
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = if (selected) c.onAccent else c.accentText,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(settings.modelDisplayName(favEp.id, favModel), style = GymFitType.caption,
                            color = if (selected) c.onAccent else c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(settings.inputsFor(favEp, favModel).label, style = GymFitType.caption,
                            color = if (selected) c.onAccent else c.inkMuted)
                    }
                }
            }
        }
    }
}
