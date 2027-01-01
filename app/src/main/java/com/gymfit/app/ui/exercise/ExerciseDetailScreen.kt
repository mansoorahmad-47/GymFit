package com.gymfit.app.ui.exercise

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.bodymap.BodyView
import com.gymfit.app.bodymap.MuscleColorDot
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.Badge
import com.gymfit.app.ui.components.BottomActionBar
import com.gymfit.app.ui.components.ExerciseListRow
import com.gymfit.app.ui.components.ExerciseMedia
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.GfSheet
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.RadioDot
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.SegmentedTabs
import com.gymfit.app.ui.components.TrainingTabs
import com.gymfit.app.ui.components.formatRest
import com.gymfit.app.ui.components.prettyReps
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Form coach: the movement video (swipe for the app's animation). "Steps" slides the media over to
 * a picture of each instruction step, with Previous / Next.
 */
@Composable
fun ExerciseDetailScreen(nav: AppNavigator, exerciseId: String) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val exercise = remember(exerciseId) { container.catalog.get(exerciseId) } ?: return
    val substitutes = remember(exerciseId) { container.catalog.substitutes(exercise) }
    val steps = exercise.instructions.ifEmpty { listOfNotNull(exercise.description.ifBlank { null }) }
    var section by rememberSaveable(exerciseId) { androidx.compose.runtime.mutableIntStateOf(0) }
    val showSteps = section == 2
    val stepPager = rememberPagerState(pageCount = { steps.size })
    val step = stepPager.currentPage
    val scope = rememberCoroutineScope()
    fun goTo(i: Int) { scope.launch { stepPager.animateScrollToPage(i.coerceIn(0, (steps.size - 1).coerceAtLeast(0))) } }
    var playing by rememberSaveable { mutableStateOf(true) }
    var slow by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf("") }
    var view by rememberSaveable(exerciseId) {
        val focus = BodyView.forTargets(exercise.primary + exercise.secondary)
        mutableStateOf(if (focus == BodyView.UPPER) BodyView.UPPER else BodyView.FULL)
    }
    var adding by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(added) { if (added != null) { delay(3000); added = null } }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        GfTopBar(onBack = nav::back, title = "Exercise guide")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(exercise.name, style = GymFitType.heading, color = c.ink, modifier = Modifier.padding(horizontal = 20.dp))
                Text(exercise.equipment.label + " · " + exercise.level.replaceFirstChar { it.uppercase() },
                    style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(start = 20.dp, top = 6.dp))
                TrainingTabs(if (steps.isEmpty()) listOf("Demo", "Muscles") else listOf("Demo", "Muscles", "Steps"),
                    section) { section = it }
            }
            if (section == 1) item {
                SegmentedTabs(listOf("Full body", "Upper", "Lower"), view.ordinal,
                    onSelect = { view = BodyView.entries[it] },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                BodyMapPair(primary = exercise.primary.toSet(), secondary = exercise.secondary.toSet(),
                    parts = exercise.parts.toSet(), helpingParts = exercise.helpingParts.toSet(),
                    onMuscleClick = { nav.muscle(it.id) }, showLegend = false, showLabels = false, view = view,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).wrapContentWidth()
                        .widthIn(max = if (view == BodyView.FULL) 268.dp else 458.dp))
                MuscleTargets(exercise)
                Text("Tap a muscle to see its exercises", style = GymFitType.caption, color = c.inkMuted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                if (substitutes.isNotEmpty()) {
                    Text("Alternatives", style = GymFitType.title, color = c.ink,
                        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp))
                    substitutes.forEach { sub -> ExerciseListRow(sub.exercise, sub.reason, onClick = { nav.exercise(sub.exercise.id) }) }
                }
            } else item {
                // "Steps" slides from the video to the step pictures and "Video" slides back.
                AnimatedContent(
                    targetState = showSteps && steps.isNotEmpty(),
                    transitionSpec = {
                        val dir = if (targetState) 1 else -1
                        (slideInHorizontally { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir } + fadeOut()) using SizeTransform(clip = true)
                    },
                    label = "media",
                ) { stepsShown ->
                val mediaModifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().heightIn(max = 420.dp)
                if (stepsShown) {
                    StepPicturePager(exercise, steps, stepPager, mediaModifier.aspectRatio(4f / 3f)) {
                        Badge("Step ${step + 1} of ${steps.size}", Modifier.align(Alignment.TopStart).padding(10.dp))
                        MediaPill(
                            "Video", selected = false, Modifier.align(Alignment.TopEnd).padding(10.dp),
                            icon = { Icon(Icons.Filled.Videocam, contentDescription = null, tint = c.ink, modifier = Modifier.size(16.dp)) },
                        ) { section = 0 }
                    }
                } else ExerciseMedia(
                    exercise,
                    mediaModifier,
                    playing = playing, speed = if (slow) 0.5f else 1f, showFallbackLabel = true, fallbackAspect = 4f / 3f,
                    indicatorAlignment = Alignment.BottomStart,
                ) {
                    MediaPill(
                        if (slow) "0.5× slow" else "1× speed", selected = slow,
                        Modifier.align(Alignment.TopEnd).padding(10.dp),
                    ) { slow = !slow }
                    MediaPill(
                        if (playing) "Pause" else "Play", selected = false,
                        Modifier.align(Alignment.BottomEnd).padding(10.dp),
                        icon = { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, tint = c.ink, modifier = Modifier.size(16.dp)) },
                    ) { playing = !playing }
                }
                }
            }
            if (steps.isNotEmpty() && showSteps) {
                item {
                    if (steps.size > 1) {
                        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            steps.indices.forEach { i ->
                                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i <= step) c.accent else c.surfaceRaised))
                            }
                        }
                    }
                    Text(
                        steps[step.coerceIn(steps.indices)],
                        style = GymFitType.titleSm.copy(fontWeight = GymFitType.body.fontWeight),
                        color = c.ink,
                        modifier = Modifier
                            .padding(start = 24.dp, end = 24.dp, top = 14.dp)
                            .heightIn(min = 96.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    if (steps.size > 1) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryButton("Previous", onClick = { if (step > 0) goTo(step - 1) }, modifier = Modifier.weight(1f), height = 52.dp, radius = 16.dp, textColor = if (step > 0) c.ink else c.inkSubtle)
                            val last = step >= steps.lastIndex
                            PrimaryButton(if (last) "Done" else "Next step", onClick = { if (last) section = 0 else goTo(step + 1) }, modifier = Modifier.weight(1.4f))
                        }
                    }
                }
            }

            if (section != 1) item {
                Text("Typical ${exercise.sets} × ${prettyReps(exercise.reps)} · ${formatRest(exercise.restSec)} rest",
                    style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(20.dp))
            }
            if (exercise.description.isNotBlank() && exercise.instructions.isNotEmpty()) {
                item {
                    Expandable("About", null, open == "about", { open = if (open == "about") "" else "about" }) {
                        Text(exercise.description, style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
                    }
                }
            }
            if (exercise.tips.isNotEmpty()) item {
                Expandable("Tips", exercise.tips.size, open == "tips", { open = if (open == "tips") "" else "tips" }) { Bullets(exercise.tips, false) }
            }
            if (exercise.mistakes.isNotEmpty()) item {
                Expandable("Common mistakes", exercise.mistakes.size, open == "mistakes", { open = if (open == "mistakes") "" else "mistakes" }) { Bullets(exercise.mistakes, true) }
            }
            if (section != 1 && substitutes.isNotEmpty()) item {
                Expandable("Can be replaced by", substitutes.size, open == "subs", { open = if (open == "subs") "" else "subs" }) {
                    Text(
                        "No ${exercise.equipment.label.lowercase()} free? These train the same muscles.",
                        style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 6.dp),
                    )
                    substitutes.forEach { sub -> ExerciseListRow(sub.exercise, sub.reason, onClick = { nav.exercise(sub.exercise.id) }) }
                }
            }
            item { Hairline(Modifier.padding(horizontal = 16.dp)) }
        }
        BottomActionBar {
            val msg = added
            if (msg != null) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = c.accentText, modifier = Modifier.size(20.dp))
                Text(msg, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
            } else {
                PrimaryButton("Add to plan", onClick = { adding = true }, icon = Icons.Filled.Add, modifier = Modifier.weight(1f))
            }
        }
    }

    if (adding) AddToPlanSheet(exercise, onDismiss = { adding = false }, onCreatePlan = { adding = false; nav.methods() }) { added = it }
}

@Composable
private fun MediaPill(text: String, selected: Boolean, modifier: Modifier, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = GymFit.colors
    Row(
        modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) c.accent else c.bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.invoke()
        Text(text, style = GymFitType.meta.copy(fontWeight = GymFitType.bodyStrong.fontWeight), color = if (selected) c.onAccent else c.ink)
    }
}

@Composable
private fun MuscleTargets(ex: Exercise) {
    val c = GymFit.colors
    listOf(ex.mainNames, ex.helpingNames).forEachIndexed { i, names ->
        if (names.isNotEmpty()) {
            Hairline(Modifier.padding(horizontal = 20.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MuscleColorDot(main = i == 0)
                Text(names.joinToString(" · "), style = GymFitType.bodyStrong,
                    color = c.ink, modifier = Modifier.weight(1f))
                Text(if (i == 0) "Primary" else "Secondary", style = GymFitType.meta, color = c.inkMuted)
            }
        }
    }
    Hairline(Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun Expandable(title: String, count: Int?, expanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val c = GymFit.colors
    Column {
        Hairline(Modifier.padding(horizontal = 16.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
            if (count != null) Text(count.toString(), style = GymFitType.meta, color = c.inkSubtle, modifier = Modifier.padding(end = 8.dp))
            Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.inkSubtle)
        }
        AnimatedVisibility(expanded, enter = expandVertically(), exit = shrinkVertically()) { Column { content() } }
    }
}

@Composable
private fun Bullets(lines: List<String>, warning: Boolean) {
    val c = GymFit.colors
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lines.forEach { line ->
            Row {
                Box(Modifier.padding(top = 7.dp).size(6.dp).clip(RoundedCornerShape(3.dp)).background(if (warning) c.danger else c.accentText))
                Spacer(Modifier.width(12.dp))
                Text(line, style = GymFitType.body, color = c.ink, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AddToPlanSheet(exercise: Exercise, onDismiss: () -> Unit, onCreatePlan: () -> Unit, onAdded: (String) -> Unit) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val plans = state.plans
    var planId by remember(state.activePlanId, plans.size) { mutableStateOf(state.activePlanId ?: plans.firstOrNull()?.id) }
    val plan = plans.firstOrNull { it.id == planId }
    // Days that already have this exercise can't be picked: a day never lists an exercise twice.
    var dayId by remember(planId) { mutableStateOf(plan?.days?.firstOrNull { d -> d.exercises.none { it.exerciseId == exercise.id } }?.id) }

    GfSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Overline("Add ${exercise.name}")
            Text("Which day?", style = GymFitType.title, color = c.ink, modifier = Modifier.padding(top = 4.dp))
        }
        if (plans.isEmpty()) {
            Text("You don't have a plan yet. Create one first.", style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(20.dp))
            PrimaryButton("Create a plan", onClick = onCreatePlan, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            return@GfSheet
        }
        if (plans.size > 1) {
            androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(plans.size) { i -> val p = plans[i]; GfChip(p.name, selected = p.id == planId, onClick = { planId = p.id }, height = 40.dp) }
            }
        } else Spacer(Modifier.height(12.dp))
        plan?.days?.forEach { d ->
            val already = d.exercises.any { it.exerciseId == exercise.id }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = !already, role = Role.RadioButton) { dayId = d.id }.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioDot(d.id == dayId)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, style = GymFitType.bodyStrong, color = if (already) c.inkSubtle else c.ink)
                    Text(
                        if (already) "Already on this day" else "${d.exercises.size} exercises",
                        style = GymFitType.caption, color = if (already) c.accentText else c.inkMuted,
                    )
                }
            }
        }
        val chosen = plan?.days?.firstOrNull { it.id == dayId }
        PrimaryButton(
            when {
                chosen != null -> "Add to ${chosen.name}"
                plan != null && plan.days.all { d -> d.exercises.any { it.exerciseId == exercise.id } } -> "Already on every day"
                else -> "Pick a day"
            },
            enabled = chosen != null && chosen.exercises.none { it.exerciseId == exercise.id },
            onClick = {
                val p = plan ?: return@PrimaryButton
                val d = p.days.firstOrNull { it.id == dayId } ?: return@PrimaryButton
                container.appScope.launch {
                    container.plans.updateDay(p.id, d.id) { day ->
                        if (day.exercises.any { it.exerciseId == exercise.id }) day
                        else day.copy(exercises = day.exercises + PlanExercise(exerciseId = exercise.id, sets = exercise.sets, reps = exercise.reps, restSec = exercise.restSec))
                    }
                }
                onAdded("Added to ${d.name} · ${p.name}")
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
        )
    }
}
