@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gymfit.app.ui.plans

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.anim.ExerciseThumbnail
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BackTopBar
import com.gymfit.app.ui.components.ConfirmDialog
import com.gymfit.app.ui.components.EmptyState
import com.gymfit.app.ui.components.ExerciseRow
import com.gymfit.app.ui.components.InfoTag
import com.gymfit.app.ui.components.SetsRepsDialog
import com.gymfit.app.ui.components.TextInputDialog
import com.gymfit.app.ui.components.formatRest
import kotlinx.coroutines.launch

private sealed interface EditorDialog {
    data object RenamePlan : EditorDialog
    data object DeletePlan : EditorDialog
    data object AddDay : EditorDialog
    data class RenameDay(val day: PlanDay) : EditorDialog
    data class DeleteDay(val day: PlanDay) : EditorDialog
    data class EditEntry(val dayId: String, val entry: PlanExercise) : EditorDialog
    data class Swap(val dayId: String, val entry: PlanExercise) : EditorDialog
}

/** Edit a plan day by day: Push A, Pull A, Legs A… each with its own exercises. */
@Composable
fun PlanEditorScreen(nav: AppNavigator, planId: String, initialDayId: String?) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val plan by container.plans.plan(planId).collectAsStateWithLifecycle(initialValue = null)
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = null)
    var loaded by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<EditorDialog?>(null) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(plan) {
        val p = plan ?: return@LaunchedEffect
        if (!loaded) {
            loaded = true
            initialDayId?.let { id -> p.days.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { selected = it } }
        }
        if (selected > p.days.lastIndex) selected = p.days.lastIndex.coerceAtLeast(0)
    }

    val p = plan
    Scaffold(
        topBar = {
            BackTopBar(p?.name ?: "Plan", nav::back, actions = {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Plan options") }
                    DropdownMenu(menu, { menu = false }) {
                        if (p != null && state?.activePlanId != p.id) {
                            DropdownMenuItem(text = { Text("Set as current plan") }, onClick = {
                                menu = false
                                scope.launch { container.plans.setActive(p.id) }
                            })
                        }
                        DropdownMenuItem(text = { Text("Rename plan") }, onClick = { menu = false; dialog = EditorDialog.RenamePlan })
                        DropdownMenuItem(text = { Text("Add a day") }, onClick = { menu = false; dialog = EditorDialog.AddDay })
                        p?.days?.getOrNull(selected)?.let { d ->
                            DropdownMenuItem(text = { Text("Rename \"${d.name}\"") }, onClick = { menu = false; dialog = EditorDialog.RenameDay(d) })
                            if (p.days.size > 1) {
                                DropdownMenuItem(text = { Text("Delete \"${d.name}\"") }, onClick = { menu = false; dialog = EditorDialog.DeleteDay(d) })
                            }
                        }
                        DropdownMenuItem(text = { Text("Delete plan") }, onClick = { menu = false; dialog = EditorDialog.DeletePlan })
                    }
                }
            })
        },
    ) { padding ->
        if (p == null) {
            Box(Modifier.padding(padding))
            return@Scaffold
        }
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
            PrimaryScrollableTabRow(selectedTabIndex = selected.coerceIn(0, p.days.size), edgePadding = 8.dp) {
                p.days.forEachIndexed { i, d ->
                    Tab(
                        selected = i == selected,
                        onClick = { selected = i },
                        text = { Text("${d.name} (${d.exercises.size})", maxLines = 1) },
                    )
                }
                Tab(
                    selected = false,
                    onClick = { dialog = EditorDialog.AddDay },
                    icon = { Icon(Icons.Default.Add, contentDescription = "Add day") },
                )
            }
            val day = p.days.getOrNull(selected)
            if (day == null) {
                EmptyState(Icons.Default.FitnessCenter, "No days", "Add a training day to this plan.") {
                    Button(onClick = { dialog = EditorDialog.AddDay }) { Text("Add day") }
                }
            } else {
                DayContent(
                    plan = p,
                    day = day,
                    bottomPadding = padding.calculateBottomPadding(),
                    nav = nav,
                    onEdit = { dialog = EditorDialog.EditEntry(day.id, it) },
                    onSwap = { dialog = EditorDialog.Swap(day.id, it) },
                )
            }
        }
    }

    val d = dialog
    val close = { dialog = null }
    if (p != null) when (d) {
        null -> Unit
        EditorDialog.RenamePlan -> TextInputDialog("Rename plan", p.name, "Plan name", onConfirm = { name ->
            scope.launch { container.plans.update(p.id) { it.copy(name = name) } }
        }, onDismiss = close)
        EditorDialog.DeletePlan -> ConfirmDialog("Delete plan?", "\"${p.name}\" will be removed.", "Delete", onConfirm = {
            scope.launch {
                container.plans.delete(p.id)
                nav.back()
            }
        }, onDismiss = close)
        EditorDialog.AddDay -> AddDayDialog(p, onDismiss = close) { name, focus ->
            scope.launch {
                container.plans.update(p.id) { it.copy(days = it.days + PlanDay(name = name, focus = focus.map(Muscle::id))) }
                selected = p.days.size
            }
        }
        is EditorDialog.RenameDay -> TextInputDialog("Rename day", d.day.name, "Day name", onConfirm = { name ->
            scope.launch { container.plans.updateDay(p.id, d.day.id) { it.copy(name = name) } }
        }, onDismiss = close)
        is EditorDialog.DeleteDay -> ConfirmDialog(
            "Delete \"${d.day.name}\"?", "This day and its ${d.day.exercises.size} exercises will be removed.", "Delete",
            onConfirm = { scope.launch { container.plans.update(p.id) { pl -> pl.copy(days = pl.days.filterNot { it.id == d.day.id }) } } },
            onDismiss = close,
        )
        is EditorDialog.EditEntry -> {
            val ex = container.catalog.get(d.entry.exerciseId)
            SetsRepsDialog(
                ex?.name ?: "Exercise", d.entry.sets, d.entry.reps, d.entry.restSec, d.entry.note,
                onConfirm = { sets, reps, rest, note ->
                    scope.launch {
                        container.plans.updateDay(p.id, d.dayId) { day ->
                            day.copy(exercises = day.exercises.map {
                                if (it.id == d.entry.id) it.copy(sets = sets, reps = reps, restSec = rest, note = note) else it
                            })
                        }
                    }
                },
                onDismiss = close,
            )
        }
        is EditorDialog.Swap -> SwapSheet(p.id, d.dayId, d.entry, nav, onDismiss = close)
    }
}

@Composable
private fun DayContent(
    plan: Plan,
    day: PlanDay,
    bottomPadding: androidx.compose.ui.unit.Dp,
    nav: AppNavigator,
    onEdit: (PlanExercise) -> Unit,
    onSwap: (PlanExercise) -> Unit,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val template = WorkoutMethods.byId(plan.methodId)?.days?.firstOrNull { it.name == day.name }
    val focus = day.focus.mapNotNull { Muscle.fromId(it) }

    fun move(entry: PlanExercise, delta: Int) = scope.launch {
        container.plans.updateDay(plan.id, day.id) { d ->
            val list = d.exercises.toMutableList()
            val i = list.indexOfFirst { it.id == entry.id }
            val j = i + delta
            if (i < 0 || j !in list.indices) return@updateDay d
            list.add(j, list.removeAt(i))
            d.copy(exercises = list)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (plan.notes.isNotBlank()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(Modifier.padding(14.dp)) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(plan.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (focus.isNotEmpty()) {
            item {
                Column {
                    Text("Targets", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        focus.forEach { m -> InfoTag(m.label, Modifier.clickable { nav.muscle(m.id) }) }
                    }
                }
            }
        }
        if (day.exercises.isEmpty()) {
            item {
                EmptyState(
                    Icons.Default.FitnessCenter,
                    "No exercises on ${day.name} yet",
                    "Add exercises or machines for this day. You'll see how each one is done and which muscles it works.",
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { nav.picker(plan.id, day.id) }) { Text("Add exercises") }
                        if (template != null && template.defaults.isNotEmpty()) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    container.plans.updateDay(plan.id, day.id) { d ->
                                        d.copy(exercises = template.defaults.mapNotNull { def ->
                                            container.catalog.get(def.exerciseId)?.let { ex ->
                                                PlanExercise(exerciseId = ex.id, sets = def.sets, reps = def.reps, restSec = ex.restSec)
                                            }
                                        })
                                    }
                                }
                            }) { Text("Use recommended") }
                        }
                    }
                }
            }
        }
        itemsIndexed(day.exercises, key = { _, e -> e.id }) { index, entry ->
            val ex = container.catalog.get(entry.exerciseId)
            Card(Modifier.fillMaxWidth().animateItem()) {
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { ex?.let { nav.exercise(it.id) } }
                            .padding(start = 12.dp, top = 12.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${index + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(24.dp))
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(64.dp)) {
                            if (ex != null) ExerciseThumbnail(ex, Modifier.fillMaxSize().padding(2.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ex?.name ?: entry.exerciseId, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${entry.sets} × ${entry.reps} · ${formatRest(entry.restSec)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (ex != null) {
                                Text(
                                    ex.primary.joinToString { it.label },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entry.note.isNotBlank()) {
                                Text(entry.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = { move(entry, -1) }, enabled = index > 0) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
                        }
                        IconButton(onClick = { move(entry, 1) }, enabled = index < day.exercises.lastIndex) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
                        }
                        IconButton(onClick = { onSwap(entry) }) { Icon(Icons.Default.SwapHoriz, contentDescription = "Replace exercise") }
                        IconButton(onClick = { onEdit(entry) }) { Icon(Icons.Default.Edit, contentDescription = "Edit sets and reps") }
                        IconButton(onClick = {
                            scope.launch {
                                container.plans.updateDay(plan.id, day.id) { d -> d.copy(exercises = d.exercises.filterNot { it.id == entry.id }) }
                            }
                        }) { Icon(Icons.Default.Delete, contentDescription = "Remove") }
                    }
                }
            }
        }
        if (day.exercises.isNotEmpty()) {
            item {
                OutlinedButton(onClick = { nav.picker(plan.id, day.id) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add exercise to ${day.name}")
                }
            }
        }
    }
}

/** Replacement suggestions for one exercise ("which exercise can replace which"). */
@Composable
private fun SwapSheet(planId: String, dayId: String, entry: PlanExercise, nav: AppNavigator, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val original = container.catalog.get(entry.exerciseId) ?: return onDismiss()
    val subs = remember(original.id) { container.catalog.substitutes(original, limit = 12) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.navigationBarsPadding()) {
            Text("Replace ${original.name}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                "Alternatives that train the same muscles. Sets and reps are kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            LazyColumn(Modifier.fillMaxWidth()) {
                items(subs, key = { it.exercise.id }) { sub ->
                    ExerciseRow(sub.exercise, subtitle = sub.reason, onClick = {
                        scope.launch {
                            container.plans.updateDay(planId, dayId) { d ->
                                d.copy(exercises = d.exercises.map { if (it.id == entry.id) it.copy(exerciseId = sub.exercise.id) else it })
                            }
                            onDismiss()
                        }
                    })
                }
                item {
                    HorizontalDivider()
                    TextButton(onClick = { onDismiss(); nav.picker(planId, dayId, entry.id) }, modifier = Modifier.padding(8.dp)) {
                        Text("Browse all exercises")
                    }
                }
            }
        }
    }
}

@Composable
private fun AddDayDialog(plan: Plan, onDismiss: () -> Unit, onAdd: (String, List<Muscle>) -> Unit) {
    var name by remember { mutableStateOf("Day ${plan.days.size + 1}") }
    var focus by remember { mutableStateOf<List<Muscle>>(emptyList()) }
    val method = WorkoutMethods.byId(plan.methodId)
    val suggestions: List<Pair<String, List<Muscle>>> = buildList {
        method?.days?.forEach { add(it.name to it.focus) }
        if (plan.methodId == WorkoutMethods.SINGLE_MUSCLE.id || plan.methodId == WorkoutMethods.CUSTOM.id) {
            addAll(WorkoutMethods.singleMuscleDayOptions)
        }
    }.distinctBy { it.first }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a day") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Day name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (suggestions.isNotEmpty()) {
                    Text("Quick pick", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggestions.forEach { (n, f) ->
                            FilterChip(selected = name == n, onClick = { name = n; focus = f }, label = { Text(n) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onAdd(name.trim(), focus); onDismiss() }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
