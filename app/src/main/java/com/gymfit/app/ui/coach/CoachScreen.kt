@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gymfit.app.ui.coach

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.ChatMessage
import com.gymfit.app.ai.GeneratedPlan
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.EmptyState
import com.gymfit.app.ui.components.IntSlider
import com.gymfit.app.ui.components.SectionHeader
import com.gymfit.app.ui.navigation.SettingsRoute
import kotlinx.coroutines.launch

@Composable
fun CoachScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val vm: CoachViewModel = viewModel { CoachViewModel(container) }
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return
    val configured = AiProvider.entries.filter { s.hasKey(it) }
    val provider = s.provider?.takeIf { it in configured } ?: configured.firstOrNull()
    var mode by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Coach") },
                actions = { if (provider != null) ProviderSwitcher(s, provider, configured) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
            if (provider == null) {
                EmptyState(
                    Icons.Default.Key,
                    "Connect your AI",
                    "Add an API key for ChatGPT (OpenAI), Claude (Anthropic) or Gemini (Google) in Settings. " +
                        "The coach then builds plans and picks exercises for you, and answers training questions.",
                ) {
                    Button(onClick = { nav.tab(SettingsRoute) }) { Text("Open settings") }
                }
                return@Column
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                listOf("Plan builder", "Chat").forEachIndexed { i, label ->
                    SegmentedButton(selected = mode == i, onClick = { mode = i }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                }
            }
            if (mode == 0) PlanBuilder(vm, nav) else Chat(vm, onPlanReady = { mode = 0 })
        }
    }
}

@Composable
private fun ProviderSwitcher(s: AppSettings, current: AiProvider, configured: List<AiProvider>) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = configured.size > 1 },
            label = { Text(current.shortLabel + " · " + s.modelFor(current).ifBlank { "no model" }, maxLines = 1) },
            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.widthIn(max = 220.dp).padding(end = 8.dp),
        )
        DropdownMenu(open, { open = false }) {
            configured.forEach { p ->
                DropdownMenuItem(text = { Text(p.label) }, onClick = {
                    open = false
                    scope.launch { container.settings.update { it.copy(aiProvider = p.id) } }
                })
            }
        }
    }
}

@Composable
private fun PlanBuilder(vm: CoachViewModel, nav: AppNavigator) {
    val result = vm.result
    if (result != null) {
        PlanPreview(result, onSave = { vm.save { id -> nav.newPlan(id) } }, onRetry = vm::generate, onDiscard = vm::discardResult)
        return
    }
    LazyColumn(Modifier.imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
        item { SectionHeader("Method") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkoutMethods.all.forEach { m ->
                    FilterChip(selected = vm.methodId == m.id, onClick = { vm.methodId = m.id }, label = { Text(m.name) })
                }
            }
        }
        if (vm.methodId == WorkoutMethods.CUSTOM.id) {
            item {
                Text("Training days: ${vm.customDays}", style = MaterialTheme.typography.bodyMedium)
                IntSlider(vm.customDays, 2..7) { vm.customDays = it }
            }
        } else {
            item {
                Text(
                    "Days: " + (WorkoutMethods.byId(vm.methodId)?.days?.joinToString { it.name } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        item { SectionHeader("Goal") }
        item { ChoiceChips(AiCoach.GOALS, vm.goal) { vm.goal = it } }
        item { SectionHeader("Experience") }
        item { ChoiceChips(AiCoach.LEVELS, vm.level) { vm.level = it } }
        item { SectionHeader("Equipment you have") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Equipment.entries.forEach { e ->
                    FilterChip(
                        selected = e in vm.equipment,
                        onClick = { vm.equipment = if (e in vm.equipment) vm.equipment - e else vm.equipment + e },
                        label = { Text(e.label) },
                    )
                }
            }
        }
        item {
            SectionHeader("Session length: ${vm.sessionMinutes} min")
            IntSlider(vm.sessionMinutes, 30..120, step = 5) { vm.sessionMinutes = it }
            Text("Exercises per day: ${vm.exercisesPerDay}", style = MaterialTheme.typography.titleMedium)
            IntSlider(vm.exercisesPerDay, 3..9) { vm.exercisesPerDay = it }
        }
        item { SectionHeader("Muscles to prioritise (optional)") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Muscle.entries.forEach { m ->
                    FilterChip(
                        selected = m in vm.priorities,
                        onClick = { vm.priorities = if (m in vm.priorities) vm.priorities - m else vm.priorities + m },
                        label = { Text(m.label) },
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                vm.notes, { vm.notes = it.take(500) },
                label = { Text("Anything else? Injuries, preferences…") },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                minLines = 2,
            )
        }
        item {
            Spacer(Modifier.size(16.dp))
            vm.error?.let { ErrorCard(it) }
            if (vm.generating) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.size(12.dp))
                    Text("Building your plan… this can take up to a minute.", Modifier.weight(1f))
                    TextButton(onClick = vm::cancel) { Text("Cancel") }
                }
            } else {
                Button(onClick = vm::generate, modifier = Modifier.fillMaxWidth(), enabled = vm.equipment.isNotEmpty()) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Generate my plan")
                }
            }
        }
    }
}

@Composable
private fun ChoiceChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(o) }) }
    }
}

@Composable
private fun ErrorCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        Text(message, Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PlanPreview(generated: GeneratedPlan, onSave: () -> Unit, onRetry: () -> Unit, onDiscard: () -> Unit) {
    val catalog = LocalAppContainer.current.catalog
    val plan = generated.plan
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(plan.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                "${WorkoutMethods.byId(plan.methodId)?.name ?: "Custom"} · ${plan.days.size} days",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (plan.notes.isNotBlank()) {
                Spacer(Modifier.size(8.dp))
                Text(plan.notes, style = MaterialTheme.typography.bodyMedium)
            }
            if (generated.skipped.isNotEmpty()) {
                Spacer(Modifier.size(8.dp))
                Text(
                    "Left out (not in the exercise library): ${generated.skipped.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        items(plan.days, key = { it.id }) { day ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(day.name, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(6.dp))
                    day.exercises.forEach { e ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text(catalog.get(e.exerciseId)?.name ?: e.exerciseId, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("${e.sets} × ${e.reps}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        item {
            Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Save plan") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                OutlinedButton(onClick = onRetry, modifier = Modifier.weight(1f)) { Text("Try again") }
                OutlinedButton(onClick = onDiscard, modifier = Modifier.weight(1f)) { Text("Change options") }
            }
            Text(
                "After saving you can swap, add or remove any exercise.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private val STARTERS = listOf(
    "Make me a 6-day Push Pull Legs plan to build muscle",
    "I only have dumbbells. What should my leg day look like?",
    "What can I do instead of barbell back squats?",
    "How many sets per muscle per week should I do?",
)

@Composable
private fun Chat(vm: CoachViewModel, onPlanReady: () -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(vm.messages.size, vm.sending) {
        val count = vm.messages.size + if (vm.sending) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (vm.messages.isEmpty()) {
                item {
                    Text(
                        "Ask anything about training, or describe the plan you want and tap \"Create plan\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(STARTERS) { s -> AssistChip(onClick = { vm.send(s) }, label = { Text(s) }) }
            }
            items(vm.messages) { m -> Bubble(m) }
            if (vm.sending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text("Thinking…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            vm.chatError?.let { item { ErrorCard(it) } }
        }
        if (vm.messages.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AssistChip(
                    onClick = { vm.planFromChat(onPlanReady) },
                    enabled = !vm.generating && !vm.sending,
                    label = { Text(if (vm.generating) "Creating plan…" else "Create plan from this chat") },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = vm::clearChat) { Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                input, { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message your coach") },
                maxLines = 5,
                shape = RoundedCornerShape(24.dp),
            )
            IconButton(
                onClick = { vm.send(input); input = "" },
                enabled = input.isNotBlank() && !vm.sending,
            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send") }
        }
    }
}

@Composable
private fun Bubble(m: ChatMessage) {
    val mine = m.role == ChatMessage.Role.USER
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        SelectionContainer {
            Text(
                m.content,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .background(
                        if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        RoundedCornerShape(
                            topStart = 18.dp, topEnd = 18.dp,
                            bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp,
                        ),
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
