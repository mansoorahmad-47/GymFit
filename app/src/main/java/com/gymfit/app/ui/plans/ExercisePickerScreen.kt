package com.gymfit.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MuscleGroup
import com.gymfit.app.data.model.MusclePart
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BottomActionBar
import com.gymfit.app.ui.components.ChoiceChips
import com.gymfit.app.ui.components.ExerciseThumb
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.MuscleFigure
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SearchField
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.launch

private class MuscleTab(val label: String, val muscles: Set<Muscle>)

private fun groupLabel(m: Muscle) = when (m) {
    Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS -> "Shoulders"
    Muscle.LATS, Muscle.UPPER_BACK, Muscle.LOWER_BACK, Muscle.TRAPS -> "Back"
    Muscle.ABS, Muscle.OBLIQUES -> "Core"
    Muscle.ADDUCTORS, Muscle.ABDUCTORS -> "Hips"
    else -> m.label
}

private fun tabsFor(focus: List<Muscle>): List<MuscleTab> {
    if (focus.isEmpty()) return MuscleGroup.entries.map { MuscleTab(it.label, Muscle.inGroup(it).toSet()) }
    val groups = LinkedHashMap<String, MutableSet<Muscle>>()
    focus.forEach { groups.getOrPut(groupLabel(it)) { mutableSetOf() } += it }
    return groups.map { (label, muscles) -> MuscleTab(label, muscles) } + MuscleTab("All", emptySet())
}

private val EQUIPMENT_GROUPS = listOf(
    "Free weights" to setOf(Equipment.BARBELL, Equipment.DUMBBELL, Equipment.EZ_BAR, Equipment.KETTLEBELL, Equipment.PLATE),
    "Machines & cables" to setOf(Equipment.MACHINE, Equipment.CABLE, Equipment.SMITH),
    "Bodyweight" to setOf(Equipment.BODYWEIGHT, Equipment.AB_WHEEL),
)

/** Add exercises to a day by muscle, or pick a replacement ([replaceEntryId]). */
@Composable
fun ExercisePickerScreen(nav: AppNavigator, planId: String, dayId: String, replaceEntryId: String?) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val plan by container.plans.plan(planId).collectAsStateWithLifecycle(initialValue = null)
    val day = plan?.days?.firstOrNull { it.id == dayId }
    val replacing = replaceEntryId?.let { id -> day?.exercises?.firstOrNull { it.id == id } }
    val focus = day?.focus?.mapNotNull { Muscle.fromId(it) }.orEmpty()
    val tabs = remember(focus) { tabsFor(focus) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    /** One muscle of the open tab, and one part of that muscle. */
    var muscle by rememberSaveable { mutableStateOf<Muscle?>(null) }
    var part by rememberSaveable { mutableStateOf<MusclePart?>(null) }
    var equipment by rememberSaveable { mutableStateOf<Equipment?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var equipMenu by remember { mutableStateOf(false) }

    val current = tabs.getOrElse(tab) { tabs.first() }
    val all = container.catalog.all
    // A tab with one muscle needs no second choice of the muscle.
    val chosen = muscle ?: current.muscles.singleOrNull()
    val shown = chosen?.let { setOf(it) } ?: current.muscles
    fun trains(e: Exercise, muscles: Set<Muscle>) = muscles.isEmpty() || e.primary.any { it in muscles }
    val inTab = remember(current, equipment, muscle, part) {
        all.filter { e -> trains(e, shown) && (part == null || part in e.parts) && (equipment == null || e.equipment == equipment) }
    }
    val searchResults = remember(query) { if (query.isBlank()) emptyList() else container.catalog.search(query = query) }
    val inDay = day?.exercises?.map { it.exerciseId }?.toSet().orEmpty()
    // When replacing, exercises already on the day are left out, so the day can't end up with one twice.
    fun offered(ex: Exercise) = replacing == null || ex.id !in inDay

    fun toggle(ex: Exercise) {
        container.appScope.launch {
            container.plans.updateDay(planId, dayId) { d ->
                if (replacing != null) {
                    if (d.exercises.any { it.exerciseId == ex.id }) d
                    else d.copy(exercises = d.exercises.map { if (it.id == replacing.id) it.copy(exerciseId = ex.id) else it })
                }
                else if (ex.id in d.exercises.map { it.exerciseId }) d.copy(exercises = d.exercises.filterNot { it.exerciseId == ex.id })
                else d.copy(exercises = d.exercises + PlanExercise(exerciseId = ex.id, sets = ex.sets, reps = ex.reps, restSec = ex.restSec))
            }
        }
        if (replacing != null) nav.back()
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        GfTopBar(
            onBack = nav::back,
            title = if (replacing != null) "Replace " + (container.catalog.get(replacing.exerciseId)?.name ?: "exercise") else "Add to ${day?.name ?: "day"}",
        )
        SearchField(query, { query = it }, "Search exercises, machines, muscles", Modifier.padding(horizontal = 16.dp))

        LazyColumn(Modifier.weight(1f).then(if (replacing != null) Modifier.navigationBarsPadding() else Modifier), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (query.isNotBlank()) {
                val found = searchResults.filter(::offered)
                item { Overline(if (found.size == 1) "1 result" else "${found.size} results", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp)) }
                if (found.isEmpty()) {
                    item {
                        Text(
                            "Nothing matches \u201c${query.trim()}\u201d. Try a shorter word.",
                            style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        )
                    }
                }
                items(found, key = { "s-" + it.id }) { ex -> PickerRow(ex, ex.id in inDay, replacing != null, nav) { toggle(ex) } }
                return@LazyColumn
            }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(tabs) { i, t ->
                        val count = if (t.muscles.isEmpty()) all.size else all.count { e -> e.primary.any { it in t.muscles } }
                        MuscleTabButton(t.label, count, i == tab) { tab = i; muscle = null; part = null }
                    }
                }
            }
            item {
                ChoiceChips(
                    remember(current) { Muscle.entries.filter { it in current.muscles } }, muscle, { it.label },
                    count = { m -> all.count { trains(it, if (m == null) current.muscles else setOf(m)) } },
                    choose = { muscle = it; part = null },
                )
                // Parts that no exercise trains as its main muscle are not offered here.
                ChoiceChips(
                    remember(chosen) { MusclePart.of(chosen).filter { p -> all.any { p.muscle in it.primary && p in it.parts } } }, part, { it.label },
                    count = { p -> all.count { e -> trains(e, shown) && (p == null || p in e.parts) } },
                    choose = { part = it },
                )
            }
            item {
                GfCard(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp), padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), radius = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (current.muscles.isNotEmpty()) {
                            MuscleFigure(shown, emptySet(), width = 34.dp, part = part)
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(
                            (if (inTab.size == 1) "1 exercise" else "${inTab.size} exercises") + when {
                                current.muscles.isEmpty() -> ""
                                part != null -> " for the ${part?.fullName?.lowercase()}"
                                else -> " with ${(muscle?.label ?: current.label).lowercase()} as the main muscle"
                            },
                            style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.weight(1f),
                        )
                        Box {
                            SecondaryButton(equipment?.label ?: "Any equipment", onClick = { equipMenu = true }, height = 40.dp, radius = 10.dp)
                            DropdownMenu(equipMenu, { equipMenu = false }, containerColor = c.surfaceRaised) {
                                DropdownMenuItem(text = { Text("Any equipment", color = c.ink) }, onClick = { equipment = null; equipMenu = false })
                                Equipment.entries.forEach { e -> DropdownMenuItem(text = { Text(e.label, color = c.ink) }, onClick = { equipment = e; equipMenu = false }) }
                            }
                        }
                    }
                }
            }
            EQUIPMENT_GROUPS.forEach { (title, kinds) ->
                val group = inTab.filter { it.equipment in kinds && offered(it) }
                if (group.isNotEmpty()) {
                    item(key = "g-$title") { Overline(title, Modifier.padding(start = 24.dp, top = 18.dp, bottom = 4.dp)) }
                    items(group, key = { "e-" + it.id }) { ex -> PickerRow(ex, ex.id in inDay, replacing != null, nav) { toggle(ex) } }
                }
            }
        }

        if (replacing == null) {
            val added = day?.exercises?.size ?: 0
            BottomActionBar {
                Text(
                    if (added == 0) "Nothing added yet" else "$added on ${day?.name}",
                    style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f),
                )
                PrimaryButton("Done", onClick = nav::back)
            }
        }
    }
}

@Composable
private fun MuscleTabButton(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val c = GymFit.colors
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .width(104.dp)
            .height(56.dp)
            .clip(shape)
            .then(if (selected) Modifier.background(c.accent) else Modifier.border(1.dp, c.borderControl, shape))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = GymFitType.bodyStrong, color = if (selected) c.onAccent else c.ink, maxLines = 1, textAlign = TextAlign.Center)
        Text(count.toString(), style = GymFitType.caption, color = if (selected) c.onAccent else c.inkMuted)
    }
}

@Composable
private fun PickerRow(ex: Exercise, added: Boolean, replaceMode: Boolean, nav: AppNavigator, onToggle: () -> Unit) {
    val c = GymFit.colors
    Column(Modifier.padding(start = 24.dp, end = 4.dp)) {
        Hairline()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExerciseThumb(ex, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(ex.name, style = GymFitType.bodyStrong, color = c.ink)
                Text(
                    ex.equipment.label + if (ex.secondary.isNotEmpty()) " · also " + ex.secondary.take(2).joinToString(", ") { it.label.lowercase() } else "",
                    style = GymFitType.caption, color = c.inkMuted,
                )
            }
            IconAction(Icons.Outlined.Info, "How to do ${ex.name}", onClick = { nav.exercise(ex.id) }, tint = c.inkSubtle)
            if (replaceMode) {
                SecondaryButton("Use", onClick = onToggle, height = 40.dp, modifier = Modifier.padding(end = 8.dp))
            } else {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape)
                            .then(if (added) Modifier.background(c.accent) else Modifier.border(1.5.dp, c.borderControl, CircleShape)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (added) Icons.Filled.Check else Icons.Filled.Add,
                            contentDescription = if (added) "Added, tap to remove ${ex.name}" else "Add ${ex.name}",
                            tint = if (added) c.onAccent else c.ink, modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
