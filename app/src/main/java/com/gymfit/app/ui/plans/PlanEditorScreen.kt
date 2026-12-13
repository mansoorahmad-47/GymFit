@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.log.Streaks
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.Badge
import com.gymfit.app.ui.components.BottomActionBar
import com.gymfit.app.ui.components.ConfirmDialog
import com.gymfit.app.ui.components.EmptyState
import com.gymfit.app.ui.components.ExerciseMedia
import com.gymfit.app.ui.components.ExerciseThumb
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.GfSheet
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.MuscleLine
import com.gymfit.app.ui.components.NodeBadge
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.SetsRepsDialog
import com.gymfit.app.ui.components.StatRow
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.TextInputDialog
import com.gymfit.app.ui.components.gfTextFieldColors
import com.gymfit.app.ui.components.prescription
import com.gymfit.app.ui.home.focusSummary
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import java.time.LocalDate
import kotlinx.coroutines.launch

private sealed interface EditorDialog {
    data object RenamePlan : EditorDialog
    data object DeletePlan : EditorDialog
    data object AddDay : EditorDialog
    data class RenameDay(val day: PlanDay) : EditorDialog
    data class DeleteDay(val day: PlanDay) : EditorDialog
    data class EditEntry(val dayId: String, val entry: PlanExercise) : EditorDialog
}

/** One plan day: first exercise with its clip, the rest on a numbered timeline. */
@Composable
fun PlanEditorScreen(nav: AppNavigator, planId: String, initialDayId: String?) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val plan by container.plans.plan(planId).collectAsStateWithLifecycle(initialValue = null)
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    var loaded by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var reorder by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<EditorDialog?>(null) }
    var menuEntry by remember { mutableStateOf<PlanExercise?>(null) }
    var swapEntry by remember { mutableStateOf<PlanExercise?>(null) }
    var planMenu by remember { mutableStateOf(false) }
    val log by container.log.state.collectAsStateWithLifecycle(initialValue = LogState())
    val today = remember { LocalDate.now() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(plan) {
        val p = plan ?: return@LaunchedEffect
        if (!loaded) {
            loaded = true
            val target = initialDayId ?: state.lastOpenedDays[p.id]
            target?.let { id -> p.days.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { selected = it } }
        }
        if (selected > p.days.lastIndex) selected = p.days.lastIndex.coerceAtLeast(0)
    }
    val p = plan
    val dayId = p?.days?.getOrNull(selected)?.id
    LaunchedEffect(dayId) { if (p != null && dayId != null) container.plans.setLastOpened(p.id, dayId) }

    if (p == null) {
        Box(Modifier.fillMaxSize().background(c.bg))
        return
    }
    val day = p.days.getOrNull(selected)
    val doneIds = day?.let { log.dayLog(today, p.id, it.id)?.done?.toSet() }.orEmpty()
    val doneDays = p.days.filter { d -> d.exercises.isNotEmpty() && log.dayLog(today, p.id, d.id)?.done?.containsAll(d.exercises.map { it.id }) == true }
        .map { it.id }.toSet()
    val dayDone = day != null && day.id in doneDays
    val pager = rememberPagerState(pageCount = { day?.exercises?.size ?: 0 })
    LaunchedEffect(day?.id) { if (pager.pageCount > 0) pager.scrollToPage(0) }

    fun updateDay(transform: (PlanDay) -> PlanDay) {
        val d = day ?: return
        container.appScope.launch { container.plans.updateDay(p.id, d.id, transform) }
    }
    fun move(entry: PlanExercise, delta: Int) = updateDay { d ->
        val list = d.exercises.toMutableList()
        val i = list.indexOfFirst { it.id == entry.id }
        val j = i + delta
        if (i < 0 || j !in list.indices) d else d.copy(exercises = list.apply { add(j, removeAt(i)) })
    }
    fun remove(entry: PlanExercise) = updateDay { d -> d.copy(exercises = d.exercises.filterNot { it.id == entry.id }) }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        if (reorder && day != null) {
            GfTopBar(onBack = null, title = "Reorder ${day.name}") {
                PrimaryButton("Done", onClick = { reorder = false }, height = 44.dp, modifier = Modifier.padding(end = 8.dp))
            }
        } else {
            GfTopBar(onBack = nav::back, overline = if (day != null) "Day ${selected + 1} of ${p.days.size} · ${p.name}" else p.name) {
                Box {
                    IconAction(Icons.Filled.MoreVert, "Plan options", onClick = { planMenu = true })
                    DropdownMenu(planMenu, { planMenu = false }, containerColor = c.surfaceRaised) {
                        if (state.activePlanId != p.id) MenuItem("Set as current plan") { planMenu = false; container.appScope.launch { container.plans.setActive(p.id) } }
                        MenuItem("Rename plan") { planMenu = false; dialog = EditorDialog.RenamePlan }
                        MenuItem("Add a day") { planMenu = false; dialog = EditorDialog.AddDay }
                        if (day != null && day.exercises.isNotEmpty()) {
                            if (!dayDone) MenuItem("Mark ${day.name} done") { planMenu = false; container.appScope.launch { container.log.setDayDone(p, day, true) } }
                            if (doneIds.isNotEmpty()) MenuItem("Clear today's done marks") { planMenu = false; container.appScope.launch { container.log.setDayDone(p, day, false) } }
                        }
                        if (day != null) {
                            MenuItem("Rename \"${day.name}\"") { planMenu = false; dialog = EditorDialog.RenameDay(day) }
                            if (p.days.size > 1) MenuItem("Delete \"${day.name}\"", danger = true) { planMenu = false; dialog = EditorDialog.DeleteDay(day) }
                        }
                        MenuItem("Delete plan", danger = true) { planMenu = false; dialog = EditorDialog.DeletePlan }
                    }
                }
            }
        }

        val hasBar = !reorder && day != null && day.exercises.isNotEmpty()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(if (hasBar) Modifier else Modifier.navigationBarsPadding())) {
            val landscape = maxWidth > maxHeight && maxWidth >= 600.dp
            when {
                day == null -> EmptyState(
                    Icons.Outlined.FitnessCenter, "No days yet", "Add a training day to this plan.", Modifier.padding(16.dp),
                ) { PrimaryButton("Add a day", onClick = { dialog = EditorDialog.AddDay }, modifier = Modifier.fillMaxWidth()) }
                reorder -> ReorderList(day, onMove = ::move)
                else -> {
                    val header: @Composable () -> Unit = {
                        DayHeader(p, day, selected, doneDays, onSelect = { selected = it }, onAddDay = { dialog = EditorDialog.AddDay })
                        if (dayDone) DayDoneBanner(day.name, Streaks.info(log.workoutDates, today).current, onCalendar = nav::calendar)
                    }
                    val handlers = RowHandlers(
                        open = { nav.exercise(it.exerciseId) },
                        swap = { swapEntry = it },
                        more = { menuEntry = it },
                        edit = { dialog = EditorDialog.EditEntry(day.id, it) },
                        toggle = { entry ->
                            val marking = entry.id !in doneIds
                            container.appScope.launch { container.log.toggleExercise(p, day, entry.id) }
                            // After ticking the shown exercise off, move on to the next one still to do.
                            val i = day.exercises.indexOfFirst { it.id == entry.id }
                            if (marking && i == pager.currentPage) {
                                val next = (day.exercises.indices.drop(i + 1) + day.exercises.indices.take(i))
                                    .firstOrNull { day.exercises[it].id !in doneIds && it != i }
                                if (next != null) scope.launch { pager.animateScrollToPage(next) }
                            }
                        },
                        select = { i -> scope.launch { pager.animateScrollToPage(i) } },
                    )
                    val view = DayView(day, doneIds, pager)
                    if (landscape) LandscapeDay(p, view, header, handlers, onReorder = { reorder = true }, nav = nav)
                    else PortraitDay(p, view, header, handlers, onReorder = { reorder = true }, nav = nav)
                }
            }
        }

        if (hasBar) {
            BottomActionBar {
                Column(Modifier.weight(1f)) {
                    val done = day.exercises.count { it.id in doneIds }
                    Text(
                        when {
                            dayDone -> "All ${day.exercises.size} done today"
                            done > 0 -> "$done of ${day.exercises.size} done"
                            else -> "${day.exercises.size} exercises"
                        },
                        style = GymFitType.bodyStrong, color = if (dayDone) c.accentText else c.ink,
                    )
                    Text("${day.exercises.sumOf { it.sets }} working sets", style = GymFitType.meta, color = c.inkMuted)
                }
                PrimaryButton("Add exercise", onClick = { nav.picker(p.id, day.id) }, icon = Icons.Filled.Add)
            }
        }
    }

    // ---- sheets
    menuEntry?.let { entry ->
        val ex = container.catalog.get(entry.exerciseId)
        val index = day?.exercises?.indexOfFirst { it.id == entry.id } ?: 0
        ExerciseMenuSheet(
            entry, ex, index, day?.exercises?.size ?: 0, day?.name.orEmpty(),
            onDismiss = { menuEntry = null },
            onSwap = { menuEntry = null; swapEntry = entry },
            onEdit = { menuEntry = null; dialog = EditorDialog.EditEntry(day!!.id, entry) },
            onHowTo = { menuEntry = null; nav.exercise(entry.exerciseId) },
            onReorder = { menuEntry = null; reorder = true },
            onRemove = { menuEntry = null; remove(entry) },
        )
    }
    swapEntry?.let { entry ->
        if (day != null) SwapSheet(p.id, day.id, entry, day.exercises.map { it.exerciseId }.toSet(), nav, onDismiss = { swapEntry = null })
    }

    // ---- dialogs
    val close = { dialog = null }
    when (val d = dialog) {
        null -> Unit
        EditorDialog.RenamePlan -> TextInputDialog("Rename plan", p.name, "Plan name", onConfirm = { name ->
            container.appScope.launch { container.plans.update(p.id) { it.copy(name = name) } }
        }, onDismiss = close)
        EditorDialog.DeletePlan -> ConfirmDialog("Delete plan?", "\"${p.name}\" and all its days will be removed.", "Delete", onConfirm = {
            container.appScope.launch { container.plans.delete(p.id) }
            nav.back()
        }, onDismiss = close)
        EditorDialog.AddDay -> AddDayDialog(p, onDismiss = close) { name, focus ->
            container.appScope.launch { container.plans.update(p.id) { it.copy(days = it.days + PlanDay(name = name, focus = focus.map(Muscle::id))) } }
            selected = p.days.size
        }
        is EditorDialog.RenameDay -> TextInputDialog("Rename day", d.day.name, "Day name", onConfirm = { name ->
            container.appScope.launch { container.plans.updateDay(p.id, d.day.id) { it.copy(name = name) } }
        }, onDismiss = close)
        is EditorDialog.DeleteDay -> ConfirmDialog(
            "Delete \"${d.day.name}\"?", "This day and its ${d.day.exercises.size} exercises will be removed.", "Delete",
            onConfirm = { container.appScope.launch { container.plans.update(p.id) { pl -> pl.copy(days = pl.days.filterNot { it.id == d.day.id }) } } },
            onDismiss = close,
        )
        is EditorDialog.EditEntry -> {
            val ex = container.catalog.get(d.entry.exerciseId)
            SetsRepsDialog(
                ex?.name ?: "Exercise", d.entry.sets, d.entry.reps, d.entry.restSec, d.entry.note,
                onConfirm = { sets, reps, rest, note ->
                    container.appScope.launch {
                        container.plans.updateDay(p.id, d.dayId) { day ->
                            day.copy(exercises = day.exercises.map { if (it.id == d.entry.id) it.copy(sets = sets, reps = reps, restSec = rest, note = note) else it })
                        }
                    }
                },
                onDismiss = close,
            )
        }
    }
}

private class RowHandlers(
    val open: (PlanExercise) -> Unit,
    val swap: (PlanExercise) -> Unit,
    val more: (PlanExercise) -> Unit,
    val edit: (PlanExercise) -> Unit,
    /** Marks an exercise done (or not done) for today. */
    val toggle: (PlanExercise) -> Unit,
    /** Shows exercise [Int] in the swipeable card. */
    val select: (Int) -> Unit,
)

/** The day being shown, what is done today and which exercise the card shows. */
private class DayView(val day: PlanDay, val doneIds: Set<String>, val pager: PagerState)

@Composable
private fun MenuItem(text: String, danger: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = if (danger) GymFit.colors.danger else GymFit.colors.ink) }, onClick = onClick)
}

@Composable
private fun DayHeader(plan: Plan, day: PlanDay, selected: Int, doneDays: Set<String>, onSelect: (Int) -> Unit, onAddDay: () -> Unit) {
    val c = GymFit.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(day.name, style = GymFitType.display, color = c.ink, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(focusSummary(day.focus), style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyRow(
            Modifier.padding(top = 14.dp),
            contentPadding = PaddingValues(start = 24.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(plan.days, key = { _, d -> d.id }) { i, d ->
                GfChip(if (d.id in doneDays) "${d.name} ✓" else d.name, selected = i == selected, onClick = { onSelect(i) }, count = d.exercises.size)
            }
            item {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, c.borderControl, RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onAddDay),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Add, contentDescription = "Add a day", tint = c.ink) }
            }
        }
    }
}

@Composable
private fun CoachNote(text: String) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), radius = 16.dp) {
        Row {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accentText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Coach note", style = GymFitType.meta.copy(fontWeight = GymFitType.bodyStrong.fontWeight), color = c.ink)
                Text(text, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun EmptyDay(plan: Plan, day: PlanDay, nav: AppNavigator) {
    val container = LocalAppContainer.current
    val template = WorkoutMethods.byId(plan.methodId)?.days?.firstOrNull { it.name == day.name }
    val defaults = template?.defaults.orEmpty().mapNotNull { def -> container.catalog.get(def.exerciseId)?.let { def to it } }
    EmptyState(
        Icons.Outlined.FitnessCenter,
        "No exercises on ${day.name} yet",
        "Pick exercises and machines for ${focusSummary(day.focus).lowercase()}, or start from the recommended picks and change them later.",
        Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
    ) {
        PrimaryButton("Add exercises", onClick = { nav.picker(plan.id, day.id) }, icon = Icons.Filled.Add, modifier = Modifier.fillMaxWidth())
        if (defaults.isNotEmpty()) {
            SecondaryButton(
                "Use recommended (${defaults.size} exercises)",
                onClick = {
                    container.appScope.launch {
                        container.plans.updateDay(plan.id, day.id) { d ->
                            d.copy(exercises = defaults.map { (def, ex) -> PlanExercise(exerciseId = ex.id, sets = def.sets, reps = def.reps, restSec = ex.restSec) })
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(), height = 52.dp, radius = 16.dp,
            )
        }
    }
}

@Composable
private fun PortraitDay(plan: Plan, v: DayView, header: @Composable () -> Unit, h: RowHandlers, onReorder: () -> Unit, nav: AppNavigator) {
    val container = LocalAppContainer.current
    val day = v.day
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { header() }
        if (plan.notes.isNotBlank()) item { CoachNote(plan.notes) }
        if (day.exercises.isEmpty()) {
            item { EmptyDay(plan, day, nav) }
            return@LazyColumn
        }
        item(key = "cards") { ExercisePager(v, h, Modifier.padding(top = 16.dp)) }
        item { ListHeader(day.exercises.count { it.id in v.doneIds }, day.exercises.size, onReorder) }
        itemsIndexed(day.exercises, key = { _, e -> e.id }) { i, entry ->
            val ex = container.catalog.get(entry.exerciseId) ?: return@itemsIndexed
            TimelineRow(
                entry, ex, number = i + 1, last = i == day.exercises.lastIndex,
                shown = i == v.pager.currentPage, done = entry.id in v.doneIds, h = h, modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun LandscapeDay(plan: Plan, v: DayView, header: @Composable () -> Unit, h: RowHandlers, onReorder: () -> Unit, nav: AppNavigator) {
    val container = LocalAppContainer.current
    val day = v.day
    if (day.exercises.isEmpty()) {
        LazyColumn { item { header() }; item { EmptyDay(plan, day, nav) } }
        return
    }
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(0.46f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { header() }
            item { ExercisePager(v, h, Modifier.padding(top = 16.dp), maxClip = 200) }
        }
        LazyColumn(Modifier.weight(0.54f), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
            item { ListHeader(day.exercises.count { it.id in v.doneIds }, day.exercises.size, onReorder) }
            itemsIndexed(day.exercises, key = { _, e -> e.id }) { i, entry ->
                val ex = container.catalog.get(entry.exerciseId) ?: return@itemsIndexed
                TimelineRow(entry, ex, number = i + 1, last = i == day.exercises.lastIndex, shown = i == v.pager.currentPage, done = entry.id in v.doneIds, h = h)
            }
        }
    }
}

@Composable
private fun ListHeader(done: Int, total: Int, onReorder: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Overline(if (done > 0) "Exercises · $done of $total done" else "Exercises", Modifier.weight(1f))
        TextAction("Reorder", onClick = onReorder)
    }
}

/** "Push A done for today", with the streak. */
@Composable
private fun DayDoneBanner(dayName: String, streak: Int, onCalendar: () -> Unit) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), selected = true, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("$dayName done for today", style = GymFitType.bodyStrong, color = c.ink)
                Text(if (streak > 0) "$streak-day streak" else "Nice work", style = GymFitType.meta, color = c.inkMuted)
            }
            TextAction("Calendar", onClick = onCalendar)
        }
    }
}

/** One card per exercise; swipe sideways to move through the day. */
@Composable
private fun ExercisePager(v: DayView, h: RowHandlers, modifier: Modifier, maxClip: Int = 0) {
    val catalog = LocalAppContainer.current.catalog
    val c = GymFit.colors
    Column(modifier) {
        HorizontalPager(
            state = v.pager,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 8.dp,
            verticalAlignment = Alignment.Top,
            key = { v.day.exercises.getOrNull(it)?.id ?: it },
        ) { page ->
            val entry = v.day.exercises.getOrNull(page) ?: return@HorizontalPager
            val ex = catalog.get(entry.exerciseId) ?: return@HorizontalPager
            ExerciseCard(entry, ex, page, v.day.exercises.size, entry.id in v.doneIds, h, maxClip)
        }
        if (v.day.exercises.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
                v.day.exercises.forEachIndexed { i, e ->
                    val on = i == v.pager.currentPage
                    Box(
                        Modifier.padding(horizontal = 3.dp).size(width = if (on) 16.dp else 6.dp, height = 6.dp).clip(CircleShape)
                            .background(if (on) c.accent else if (e.id in v.doneIds) c.accentText.copy(alpha = 0.45f) else c.surfaceRaised),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExerciseCard(entry: PlanExercise, ex: Exercise, index: Int, total: Int, done: Boolean, h: RowHandlers, maxClip: Int) {
    val c = GymFit.colors
    // Every card has the same layout and reserves the same lines, so all cards are the same height.
    GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(8.dp), selected = done) {
        // Swiping on the media switches between the video and the animation; swiping anywhere
        // else on the card moves to the next exercise.
        ExerciseMedia(
            ex,
            Modifier.fillMaxWidth().then(if (maxClip > 0) Modifier.heightIn(max = maxClip.dp) else Modifier).aspectRatio(16f / 9f),
            indicatorAlignment = Alignment.BottomEnd,
        ) {
            Badge(if (done) "Exercise ${index + 1} of $total · Done" else "Exercise ${index + 1} of $total", Modifier.align(Alignment.TopStart).padding(10.dp),
                color = if (done) c.accentText else c.ink)
            Badge(ex.equipment.label, Modifier.align(Alignment.TopEnd).padding(10.dp), color = c.inkMuted)
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.bg)
                    .clickable(role = Role.Button) { h.open(entry) }
                    .padding(start = 10.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = c.ink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("How to do it", style = GymFitType.meta.copy(fontWeight = GymFitType.bodyStrong.fontWeight), color = c.ink)
            }
        }
        Row(Modifier.padding(start = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(ex.name, style = GymFitType.title, color = c.ink, modifier = Modifier.weight(1f), minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            IconAction(Icons.Filled.SwapHoriz, "Swap ${ex.name}", onClick = { h.swap(entry) })
            IconAction(Icons.Filled.MoreHoriz, "More options for ${ex.name}", onClick = { h.more(entry) }, tint = c.inkMuted)
        }
        MuscleLine(ex, Modifier.padding(horizontal = 10.dp))
        StatRow(entry.sets, entry.reps, entry.restSec, Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp), onClick = { h.edit(entry) })
        // Your note for this exercise, or else its first tip; always two lines tall.
        Text(
            entry.note.ifBlank { ex.tips.firstOrNull()?.let { "Tip: $it" }.orEmpty() },
            style = GymFitType.meta, color = if (entry.note.isNotBlank()) c.ink else c.inkMuted,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
        )
        if (done) {
            SecondaryButton("Done · tap to undo", onClick = { h.toggle(entry) }, icon = Icons.Filled.CheckCircle, textColor = c.accentText,
                height = 48.dp, radius = 14.dp, modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 10.dp, bottom = 2.dp))
        } else {
            PrimaryButton("Mark done", onClick = { h.toggle(entry) }, icon = Icons.Filled.Check, height = 48.dp,
                modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 10.dp, bottom = 2.dp))
        }
    }
}

@Composable
private fun TimelineRow(
    entry: PlanExercise,
    ex: Exercise,
    number: Int,
    last: Boolean,
    shown: Boolean,
    done: Boolean,
    h: RowHandlers,
    modifier: Modifier = Modifier,
) {
    val c = GymFit.colors
    val rail = c.surfaceRaised
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .background(if (shown) c.surface else Color.Transparent)
            .clickable(role = Role.Button) { h.open(entry) }
            .drawBehind {
                if (shown) drawRect(c.accent, size = Size(3.dp.toPx(), size.height))
                if (!last) {
                    val x = 24.dp.toPx() + 14.dp.toPx()
                    drawLine(rail, Offset(x, size.height / 2 + 16.dp.toPx()), Offset(x, size.height + size.height / 2 - 16.dp.toPx()), strokeWidth = 2.dp.toPx())
                }
            }
            .padding(start = 24.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Tapping the number shows that exercise in the card above.
        Box(
            Modifier.size(28.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Show in card") { h.select(number - 1) },
            contentAlignment = Alignment.Center,
        ) { NodeBadge(if (done) "✓" else number.toString(), accent = shown || done, size = 24.dp) }
        Spacer(Modifier.width(10.dp))
        ExerciseThumb(ex)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(ex.name, style = GymFitType.bodyStrong, color = if (done) c.inkMuted else c.ink)
            Text(prescription(entry.sets, entry.reps, entry.restSec), style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 3.dp))
            if (entry.note.isNotBlank()) Text(entry.note, style = GymFitType.caption, color = c.inkSubtle, modifier = Modifier.padding(top = 2.dp))
        }
        DoneToggle(done, ex.name) { h.toggle(entry) }
        IconAction(Icons.Filled.MoreHoriz, "More options for ${ex.name}", onClick = { h.more(entry) }, tint = c.inkSubtle)
    }
}

/** Round tick button: outlined when not done, filled accent when done. */
@Composable
private fun DoneToggle(done: Boolean, name: String, onClick: () -> Unit) {
    val c = GymFit.colors
    Box(
        Modifier.size(48.dp).clickable(role = Role.Checkbox, onClickLabel = if (done) "Mark $name not done" else "Mark $name done", onClick = onClick)
            .semantics { stateDescription = if (done) "Done" else "Not done" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape)
                .then(if (done) Modifier.background(c.accent) else Modifier.border(1.5.dp, c.borderControl, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Filled.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun ReorderList(day: PlanDay, onMove: (PlanExercise, Int) -> Unit) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                "Use the arrows to change the order. Sets and reps stay with each exercise.",
                style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            )
        }
        itemsIndexed(day.exercises, key = { _, e -> e.id }) { i, entry ->
            val ex = container.catalog.get(entry.exerciseId)
            Row(
                Modifier.fillMaxWidth().animateItem().clip(RoundedCornerShape(14.dp)).background(c.surface).border(1.dp, c.hairline, RoundedCornerShape(14.dp)).padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", style = GymFitType.titleSm, color = c.inkSubtle, modifier = Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(ex?.name ?: entry.exerciseId, style = GymFitType.bodyStrong, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(prescription(entry.sets, entry.reps, entry.restSec), style = GymFitType.caption, color = c.inkMuted)
                }
                IconAction(Icons.Filled.KeyboardArrowUp, "Move ${ex?.name} up", onClick = { onMove(entry, -1) }, tint = if (i > 0) c.ink else c.hairline)
                IconAction(Icons.Filled.KeyboardArrowDown, "Move ${ex?.name} down", onClick = { onMove(entry, 1) }, tint = if (i < day.exercises.lastIndex) c.ink else c.hairline)
                Icon(Icons.Filled.DragHandle, contentDescription = null, tint = c.inkSubtle, modifier = Modifier.padding(end = 10.dp).size(20.dp))
            }
        }
    }
}

@Composable
private fun ExerciseMenuSheet(
    entry: PlanExercise,
    ex: Exercise?,
    index: Int,
    total: Int,
    dayName: String,
    onDismiss: () -> Unit,
    onSwap: () -> Unit,
    onEdit: () -> Unit,
    onHowTo: () -> Unit,
    onReorder: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = GymFit.colors
    GfSheet(onDismiss) {
        Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ex != null) ExerciseThumb(ex)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(ex?.name ?: "Exercise", style = GymFitType.titleSm, color = c.ink)
                Text("Exercise ${index + 1} of $total · ${prescription(entry.sets, entry.reps, entry.restSec)}", style = GymFitType.meta, color = c.inkMuted)
            }
        }
        Hairline()
        SheetRow(Icons.Filled.SwapHoriz, "Swap for another exercise", onClick = onSwap)
        SheetRow(Icons.Outlined.Edit, "Edit sets, reps and rest", onClick = onEdit)
        SheetRow(Icons.Outlined.PlayCircle, "How to do it", onClick = onHowTo)
        SheetRow(Icons.Outlined.SwapVert, "Change order", onClick = onReorder)
        SheetRow(Icons.Outlined.Delete, "Remove from $dayName", danger = true, onClick = onRemove)
    }
}

@Composable
fun SheetRow(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) {
    val c = GymFit.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) c.danger else c.inkMuted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Text(text, style = GymFitType.body.copy(fontSize = GymFitType.bodyStrong.fontSize, fontWeight = GymFitType.bodyStrong.fontWeight), color = if (danger) c.danger else c.ink)
    }
}

@Composable
private fun AddDayDialog(plan: Plan, onDismiss: () -> Unit, onAdd: (String, List<Muscle>) -> Unit) {
    val c = GymFit.colors
    var name by remember { mutableStateOf("Day ${plan.days.size + 1}") }
    var focus by remember { mutableStateOf<List<Muscle>>(emptyList()) }
    val method = WorkoutMethods.byId(plan.methodId)
    val suggestions: List<Pair<String, List<Muscle>>> = buildList {
        method?.days?.forEach { add(it.name to it.focus) }
        if (plan.methodId == WorkoutMethods.SINGLE_MUSCLE.id || plan.methodId == WorkoutMethods.CUSTOM.id) addAll(WorkoutMethods.singleMuscleDayOptions)
    }.distinctBy { it.first }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Add a day", style = GymFitType.title, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Day name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp))
                if (suggestions.isNotEmpty()) {
                    Overline("Quick pick")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggestions.forEach { (n, f) -> GfChip(n, selected = name == n, onClick = { name = n; focus = f }, height = 40.dp) }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onAdd(name.trim(), focus); onDismiss() }) { Text("Add", color = c.accentText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.ink) } },
    )
}
