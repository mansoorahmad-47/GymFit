@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.coach

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.GeneratedPlan
import com.gymfit.app.data.chat.MAX_CHAT_TITLE_LENGTH
import com.gymfit.app.data.chat.StoredChatImage
import com.gymfit.app.data.chat.StoredMessage
import com.gymfit.app.data.chat.turnAt
import com.gymfit.app.data.methods.WorkoutMethod
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.inputsFor
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BottomActionBar
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.IntSlider
import com.gymfit.app.ui.components.ModelPickerSheet
import com.gymfit.app.ui.components.MovementPhoto
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.ProgressSegments
import com.gymfit.app.ui.components.RadioDot
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.TrainingCover
import com.gymfit.app.ui.components.gfTextFieldColors
import com.gymfit.app.ui.components.prettyReps
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
fun CoachScreen(nav: AppNavigator, buildPlan: Boolean, onHandled: () -> Unit) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val vm: CoachViewModel = viewModel { CoachViewModel(container) }
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return
    val configured = s.configuredEndpoints()
    val endpoint = s.activeEndpoint()
    var mode by rememberSaveable { mutableIntStateOf(1) }
    LaunchedEffect(buildPlan) {
        if (buildPlan) {
            mode = 0
            onHandled()
        }
    }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun closeDrawer() {
        focus.clearFocus()
        keyboard?.hide()
        scope.launch { drawer.close() }
    }
    LaunchedEffect(drawer.targetValue) {
        if (drawer.targetValue == DrawerValue.Open) {
            focus.clearFocus()
            keyboard?.hide()
        }
    }
    BackHandler(drawer.isOpen || (mode == 0 && endpoint != null)) {
        if (drawer.isOpen) closeDrawer() else mode = 1
    }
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

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = endpoint != null && (!vm.busy || drawer.isOpen),
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = c.bg) {
                CoachHistory(vm, isOpen = drawer.isOpen, onDismiss = { mode = 1; closeDrawer() },
                    build = { mode = 0; closeDrawer() },
                    settings = { closeDrawer(); nav.settings() })
            }
        },
    ) {
        Column(Modifier.fillMaxSize().background(c.bg)) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (endpoint != null) IconAction(Icons.Filled.Menu, "Open chats", enabled = !vm.busy,
                    onClick = { focus.clearFocus(); keyboard?.hide(); scope.launch { drawer.open() } })
                Text(if (mode == 0 && endpoint != null) "Build a plan" else "AI Coach",
                    style = GymFitType.title, color = c.ink,
                    modifier = Modifier.padding(start = 8.dp).weight(1f))
                if (endpoint == null) com.gymfit.app.ui.components.SettingsAction(nav::settings)
                if (endpoint != null && mode == 0) TextAction("Chat", onClick = { mode = 1 })
            }
            if (endpoint == null) {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { FreeCoachCard(s) }
                    if (configured.isNotEmpty()) {
                        item { SecondaryButton("Choose a connected model", onClick = { pickingModel = true }, modifier = Modifier.fillMaxWidth()) }
                    }
                    item { SecondaryButton("Use your own API key", onClick = { nav.settings() }, modifier = Modifier.fillMaxWidth()) }
                }
                return@Column
            }
            if (endpoint.provider == AiProvider.OPENROUTER_FREE) {
                FreeQuotaLine(Modifier.padding(start = 24.dp, end = 8.dp), onReconnect = { nav.settings() })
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
            if (mode == 0) PlanBuilder(vm, nav) else Chat(
                vm, s, endpoint,
                onExercise = { nav.exercise(it) },
                onOpenModelPicker = { pickingModel = true },
                onCreatePlan = {
                    focus.clearFocus()
                    vm.planFromChat { mode = 0 }
                },
            )
        }
    }

    if (pickingModel) {
        ModelPickerSheet(endpoints = configured, onDismiss = { pickingModel = false }, onConnectAnother = { nav.settings() })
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
        ProgressSegments(STEP_NAMES.size, step + 1, Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Overline("Step ${step + 1} of ${STEP_NAMES.size}", Modifier.weight(1f), color = c.accentText)
            if (step > 0 && method != null) Text(method.name, style = GymFitType.caption, color = c.inkMuted)
        }
        LazyColumn(Modifier.weight(1f).imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                0 -> {
                    item { Text("Choose your split", style = GymFitType.heading, color = c.ink) }
                    items(WorkoutMethods.all, key = { it.id }) { m ->
                        ChoiceCard(m.name, "${m.daysPerWeek} · ${m.level}", vm.methodId == m.id, method = m) { vm.methodId = m.id }
                    }
                    if (vm.methodId == WorkoutMethods.CUSTOM.id) item {
                        SliderBlock("Training days", "${vm.customDays} days") { IntSlider(vm.customDays, 2..7) { vm.customDays = it } }
                    }
                    if (method != null) item {
                        val count = if (method == WorkoutMethods.CUSTOM) vm.customDays else method.days.size
                        Text("Your week", style = GymFitType.titleSm, color = c.ink, modifier = Modifier.padding(vertical = 10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { index, day ->
                                val training = (0 until count).any { it * 7 / count == index }
                                Box(Modifier.weight(1f).height(40.dp).background(
                                    if (training) c.accent.copy(.22f) else c.surfaceRaised, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Text(day, style = GymFitType.bodyStrong, color = if (training) c.accentText else c.inkMuted)
                                }
                            }
                        }
                        Text("Example schedule · $count training days", style = GymFitType.meta,
                            color = c.inkMuted, modifier = Modifier.padding(top = 8.dp))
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
private fun ChoiceCard(title: String, note: String, selected: Boolean, method: WorkoutMethod? = null, onClick: () -> Unit) {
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
        if (method != null) {
            val id = method.days.firstOrNull()?.defaults?.firstOrNull()?.exerciseId
            MovementPhoto(LocalAppContainer.current.catalog.get(id), Modifier.width(72.dp).height(54.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = GymFitType.bodyStrong, color = c.ink)
            if (note.isNotBlank()) Text(note, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        RadioDot(selected)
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
    onExercise: (String) -> Unit,
    onOpenModelPicker: () -> Unit,
    onCreatePlan: () -> Unit,
) {
    val c = GymFit.colors
    val messages by vm.messages.collectAsStateWithLifecycle()
    val plan by vm.currentPlan.collectAsStateWithLifecycle()
    val audio = remember { AudioPreview() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { audio.stop() }
    DisposableEffect(audio) { onDispose { audio.stop() } }
    LaunchedEffect(vm.recording) { if (vm.recording) audio.stop() }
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
    var previewImage by remember { mutableStateOf<StoredChatImage?>(null) }
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    val activeChat by vm.currentChatId.collectAsStateWithLifecycle()
    LaunchedEffect(activeChat, messages.size, vm.sending, vm.chatError) {
        val count = messages.size + (if (vm.sending) 1 else 0) + (if (vm.chatError != null) 1 else 0)
        if (messages.isEmpty() && vm.chatError != null) {
            listState.animateScrollToItem(4)
        } else if (count > 0) listState.animateScrollToItem(count - 1)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(top = 42.dp, bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("What can I help with?", style = GymFitType.title, color = c.ink)
                            plan?.let {
                                Text("Coach can edit " + it.name, style = GymFitType.caption, color = c.inkMuted,
                                    modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                    items(((if (plan != null) EDIT_STARTERS.take(1) else emptyList()) + STARTERS).take(3)) { s ->
                        Text(
                            s, style = GymFitType.body, color = c.ink,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, c.borderControl, RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button, enabled = !vm.busy && input.isEmpty()) { vm.draft = s; vm.focusDraft = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
                items(messages, key = { it.id }) { m ->
                    Bubble(m, audio, !vm.recording, onImageClick = { previewImage = it })
                    if (!m.fromUser) ExerciseReference(m.content, onExercise)
                    PromptActions(
                        m, latestPrompt?.id == m.id,
                        enabled = !vm.busy,
                        draftEmpty = input.isEmpty() && vm.pendingImages.isEmpty(),
                    ) { action ->
                        if (action == PromptAction.Edit) vm.changePrompt(m, action)
                        else confirm = m to action
                    }
                    if (m.changes.isNotEmpty()) ChangesCard(m, canUndo = vm.canUndo(m, plan), onUndo = { vm.undo(m) })
                    if (!m.fromUser && m.id == messages.lastOrNull()?.id && !vm.generating) {
                        Row(
                            Modifier.padding(top = 6.dp).clip(RoundedCornerShape(24.dp))
                                .border(1.dp, c.borderControl, RoundedCornerShape(24.dp))
                                .clickable(enabled = !vm.busy, role = Role.Button, onClick = onCreatePlan)
                                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, null, tint = c.accentText, modifier = Modifier.size(18.dp))
                            Text("Create a plan from this chat", style = GymFitType.meta, color = c.ink)
                        }
                    }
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
            if (messages.isNotEmpty() && listState.canScrollForward) {
                IconAction(Icons.Filled.KeyboardArrowDown, "Jump to latest",
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        .background(c.surfaceRaised, CircleShape).border(1.dp, c.borderControl, CircleShape),
                    onClick = { scrollScope.launch {
                        listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                        listState.layoutInfo.visibleItemsInfo.lastOrNull()?.let { listState.animateScrollBy(it.size.toFloat()) }
                    } })
            }
        }
        if (vm.generating) TextAction("Creating plan… Cancel", onClick = vm::cancel)
        if (incompatible && !vm.busy) {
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
                        if (img.isAudio) AudioTile(img, audio, !vm.recording) else StoredChatBitmap(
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
                                .clickable(role = Role.Button, onClickLabel = "Remove attachment") { if (img.isAudio) audio.stop(); vm.removePendingImage(img.fileName) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = c.ink, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
        CoachComposer(vm, settings, endpoint, composer, incompatible, onOpenModelPicker)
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

private class AudioPreview {
    private var player: MediaPlayer? = null
    var active by mutableStateOf<String?>(null)
        private set
    var failed by mutableStateOf<String?>(null)
        private set

    fun stop() {
        player?.release()
        player = null
        active = null
    }

    fun toggle(file: java.io.File) {
        val wasPlaying = active == file.name
        stop()
        if (wasPlaying) return
        failed = null
        active = file.name
        try {
            val next = MediaPlayer()
            player = next
            next.setOnCompletionListener { if (player === it) stop() }
            next.setOnErrorListener { mp, _, _ ->
                if (player === mp) { failed = file.name; stop() }
                true
            }
            next.setOnPreparedListener { if (player === it) it.start() }
            next.setDataSource(file.path)
            next.prepareAsync()
        } catch (_: Exception) {
            failed = file.name
            stop()
        }
    }
}

@Composable
private fun AudioTile(clip: StoredChatImage, audio: AudioPreview, enabled: Boolean) {
    val file = LocalAppContainer.current.chats.imageStore.fileOf(clip.fileName)
    val playing = audio.active == clip.fileName
    DisposableEffect(clip.fileName) {
        onDispose { if (audio.active == clip.fileName) audio.stop() }
    }
    Column(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(GymFit.colors.surfaceRaised)
        .clickable(enabled = enabled, role = Role.Button) { audio.toggle(file) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
            if (playing) "Stop audio" else "Play audio", tint = GymFit.colors.ink)
        Text(when {
            playing -> "Stop"
            audio.failed == clip.fileName -> "Retry"
            else -> "Audio"
        }, style = GymFitType.caption, color = GymFit.colors.inkMuted)
    }
}

@Composable
private fun ExerciseReference(text: String, open: (String) -> Unit) {
    val catalog = LocalAppContainer.current.catalog
    val exercise = remember(text, catalog) {
        val name = firstExerciseMention(text, catalog.all.map { it.name })
        if (name == null) null else catalog.all.firstOrNull { it.name == name }
    } ?: return
    val c = GymFit.colors
    Column(Modifier.padding(top = 10.dp).widthIn(max = 360.dp).fillMaxWidth()
        .clip(RoundedCornerShape(16.dp)).background(c.surface)
        .clickable(role = Role.Button) { open(exercise.id) }) {
        MovementPhoto(exercise, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = GymFitType.titleSm, color = c.ink)
                Text(exercise.equipment.label + " · " + exercise.primary.joinToString { exercise.nameOf(it) },
                    style = GymFitType.meta, color = c.inkMuted)
            }
            Icon(Icons.Filled.ChevronRight, "Exercise guide", tint = c.ink)
        }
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
internal fun StoredChatBitmap(image: StoredChatImage, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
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
private fun Bubble(m: StoredMessage, audio: AudioPreview, canPlay: Boolean, onImageClick: (StoredChatImage) -> Unit) {
    val c = GymFit.colors
    val mine = m.fromUser
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier
                .then(if (mine) Modifier.widthIn(max = 320.dp).background(c.surfaceRaised, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp) else Modifier.fillMaxWidth().padding(horizontal = 4.dp)),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!mine) Icon(Icons.Filled.AutoAwesome, "AI Coach", tint = c.accentText, modifier = Modifier.size(18.dp))
            if (m.images.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    m.images.forEach { img ->
                        if (img.isAudio) AudioTile(img, audio, canPlay) else StoredChatBitmap(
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
                    Text(m.content, color = c.ink, style = GymFitType.body.copy(fontSize = GymFitType.bodyStrong.fontSize))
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
private fun CoachHistory(
    vm: CoachViewModel,
    isOpen: Boolean,
    onDismiss: () -> Unit,
    build: () -> Unit,
    settings: () -> Unit,
) {
    val c = GymFit.colors
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val current by vm.currentChatId.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val searchFocus = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var menuChatId by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var newTitle by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isOpen) {
        if (!isOpen) {
            if (searching) {
                focus.clearFocus()
                keyboard?.hide()
            }
            searching = false
            query = ""
            menuChatId = null
            renaming = null
            deleting = null
        }
    }
    LaunchedEffect(searching, isOpen) {
        if (searching && isOpen) searchFocus.requestFocus()
    }

    val visible = remember(conversations, query) {
        conversations.filter { chat ->
            query.isBlank() || chat.title.contains(query.trim(), true) ||
                chat.messages.any { it.content.contains(query.trim(), true) }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("AI Coach", style = GymFitType.heading, color = c.ink, modifier = Modifier.weight(1f).padding(start = 8.dp))
            IconAction(Icons.Outlined.Settings, "Settings", onClick = settings, tint = c.inkMuted)
        }
        // An editable field is only composed after an explicit tap, so opening the drawer never starts the IME.
        if (searching && isOpen) {
            OutlinedTextField(
                query, { query = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                placeholder = { Text("Search chats") },
                shape = CircleShape, colors = gfTextFieldColors(),
            )
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape).border(1.dp, c.inkMuted, CircleShape)
                    .clickable(enabled = isOpen, role = Role.Button) { searching = true }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = c.inkMuted)
                Text("Search chats", color = c.inkMuted, style = GymFitType.body)
            }
        }
        if (query.isBlank()) {
            TrainingCover(Modifier.padding(vertical = 14.dp).fillMaxWidth().clickable(enabled = !vm.busy, onClick = build)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.FitnessCenter, null, tint = c.accent)
                    Text("Build a plan", style = GymFitType.titleSm, color = Color.White)
                    Icon(Icons.Filled.ChevronRight, null, tint = Color.White)
                }
            }
        }
        Hairline()
        val earlier = visible.firstOrNull { !DateUtils.isToday(it.updatedAt) }?.id
        LazyColumn(Modifier.weight(1f)) {
            if (visible.isEmpty()) item {
                Text(if (query.isBlank()) "No saved chats yet" else "No matching chats",
                    style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(12.dp))
            }
            items(visible, key = { it.id }) { conv ->
                if (conv.id == visible.firstOrNull()?.id || (query.isBlank() && conv.id == earlier)) {
                    Overline(when {
                        query.isNotBlank() -> "Search results"
                        conv.id == earlier -> "Earlier"
                        else -> "Today"
                    }, Modifier.padding(start = 10.dp, top = 14.dp, bottom = 6.dp))
                }
                val active = current == conv.id
                Box(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (active) c.surfaceRaised else c.bg)
                            .combinedClickable(
                                enabled = !vm.busy,
                                role = Role.Button,
                                onClickLabel = "Open chat",
                                onLongClickLabel = "Chat actions",
                                onLongClick = {
                                    focus.clearFocus()
                                    keyboard?.hide()
                                    menuChatId = conv.id
                                },
                                onClick = {
                                    if (!active) vm.openChat(conv.id)
                                    onDismiss()
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(conv.title.ifBlank { "Chat" }, style = GymFitType.bodyStrong, color = c.ink,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(DateUtils.getRelativeTimeSpanString(conv.updatedAt).toString(),
                            style = GymFitType.caption, color = c.inkMuted)
                    }
                    DropdownMenu(expanded = isOpen && menuChatId == conv.id, onDismissRequest = { menuChatId = null }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            enabled = !vm.busy,
                            onClick = {
                                menuChatId = null
                                newTitle = conv.title
                                renaming = conv.id
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = c.danger) },
                            leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = c.danger) },
                            enabled = !vm.busy,
                            onClick = {
                                menuChatId = null
                                deleting = conv.id
                            },
                        )
                    }
                }
            }
        }
        Hairline()
        PrimaryButton(
            "New chat",
            onClick = {
                query = ""
                vm.newChat()
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            icon = Icons.Outlined.EditNote,
            enabled = !vm.busy,
        )
    }
    renaming?.let { id ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename chat") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it.take(MAX_CHAT_TITLE_LENGTH) },
                    label = { Text("Chat name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    colors = gfTextFieldColors(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newTitle.isNotBlank() && !vm.busy,
                    onClick = { vm.renameChat(id, newTitle); renaming = null },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { id ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete chat?") },
            text = { Text("This removes the entire chat and its attachments. Saved plans won’t change.") },
            confirmButton = { TextAction("Delete", onClick = { vm.deleteChat(id); deleting = null }) },
            dismissButton = { TextAction("Cancel", onClick = { deleting = null }) })
    }
}
