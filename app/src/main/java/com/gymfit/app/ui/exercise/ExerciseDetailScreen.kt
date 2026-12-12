@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gymfit.app.ui.exercise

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.anim.ExerciseAnimation
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BackTopBar
import com.gymfit.app.ui.components.ExerciseRow
import com.gymfit.app.ui.components.InfoTag
import com.gymfit.app.ui.components.MusclePills
import com.gymfit.app.ui.components.SectionHeader
import com.gymfit.app.ui.components.formatRest
import kotlinx.coroutines.launch

@Composable
fun ExerciseDetailScreen(nav: AppNavigator, exerciseId: String) {
    val container = LocalAppContainer.current
    val exercise = remember(exerciseId) { container.catalog.get(exerciseId) } ?: return
    val substitutes = remember(exerciseId) { container.catalog.substitutes(exercise) }
    var playing by rememberSaveable { mutableStateOf(true) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var showMuscles by rememberSaveable { mutableStateOf(true) }
    var addToPlan by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        topBar = { BackTopBar(exercise.name, nav::back) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { addToPlan = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add to plan") },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 96.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box {
                        ExerciseAnimation(
                            exercise,
                            Modifier.fillMaxWidth().aspectRatio(1f).heightIn(max = 380.dp).padding(8.dp),
                            playing = playing, speed = speed, showMuscles = showMuscles,
                        )
                        Row(
                            Modifier.align(Alignment.BottomStart).padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalIconButton(onClick = { playing = !playing }) {
                                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (playing) "Pause" else "Play")
                            }
                            FilterChip(selected = speed < 1f, onClick = { speed = if (speed < 1f) 1f else 0.5f }, label = { Text("Slow") })
                            FilterChip(selected = showMuscles, onClick = { showMuscles = !showMuscles }, label = { Text("Muscles") })
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 16.dp)) {
                    Text(exercise.name, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.size(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoTag(exercise.equipment.label)
                        InfoTag(exercise.category.label)
                        InfoTag(exercise.mechanic.replaceFirstChar { it.uppercase() })
                        InfoTag(exercise.level.replaceFirstChar { it.uppercase() })
                    }
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "Typical: ${exercise.sets} sets × ${exercise.reps} · ${formatRest(exercise.restSec)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (exercise.description.isNotBlank()) {
                        Spacer(Modifier.size(8.dp))
                        Text(exercise.description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item { SectionHeader("Muscles worked") }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        BodyMapPair(
                            primary = exercise.primary.toSet(),
                            secondary = exercise.secondary.toSet(),
                            onMuscleClick = { nav.muscle(it.id) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        )
                        Spacer(Modifier.size(10.dp))
                        MusclePills(exercise, onMuscleClick = { nav.muscle(it.id) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (exercise.instructions.isNotEmpty()) {
                item { SectionHeader("How to do it") }
                itemsIndexed(exercise.instructions) { i, step -> NumberedStep(i + 1, step) }
            }
            if (exercise.tips.isNotEmpty()) {
                item { SectionHeader("Tips") }
                items(exercise.tips) { BulletLine(Icons.Default.CheckCircle, it, MaterialTheme.colorScheme.secondary) }
            }
            if (exercise.mistakes.isNotEmpty()) {
                item { SectionHeader("Common mistakes") }
                items(exercise.mistakes) { BulletLine(Icons.Default.Warning, it, MaterialTheme.colorScheme.error) }
            }
            if (substitutes.isNotEmpty()) {
                item { SectionHeader("Can be replaced by") }
                item {
                    Text(
                        "No ${exercise.equipment.label.lowercase()} free? These train the same muscles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(substitutes, key = { it.exercise.id }) { sub ->
                    ExerciseRow(sub.exercise, Modifier.padding(horizontal = 0.dp), subtitle = sub.reason, onClick = { nav.exercise(sub.exercise.id) })
                }
            }
        }
    }

    val scope = rememberCoroutineScope()
    if (addToPlan) {
        AddToPlanDialog(exercise, onDismiss = { addToPlan = false }, onCreatePlan = { addToPlan = false; nav.methods() }) { planName, dayName ->
            scope.launch { snackbar.showSnackbar("Added to $dayName · $planName") }
        }
    }
}

@Composable
private fun NumberedStep(n: Int, text: String) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(26.dp)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text("$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(top = 3.dp))
    }
}

@Composable
private fun BulletLine(icon: ImageVector, text: String, tint: androidx.compose.ui.graphics.Color) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AddToPlanDialog(
    exercise: Exercise,
    onDismiss: () -> Unit,
    onCreatePlan: () -> Unit,
    onAdded: (planName: String, dayName: String) -> Unit,
) {
    val container = LocalAppContainer.current
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val plans = state.plans
    var planId by remember(state.activePlanId) { mutableStateOf(state.activePlanId ?: plans.firstOrNull()?.id) }
    val plan = plans.firstOrNull { it.id == planId }
    var dayId by remember(planId) { mutableStateOf(plan?.days?.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add ${exercise.name}") },
        text = {
            if (plans.isEmpty()) {
                Text("You don't have a plan yet. Create one first.")
            } else {
                Column {
                    if (plans.size > 1) {
                        Text("Plan", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            plans.forEach { p -> FilterChip(selected = p.id == planId, onClick = { planId = p.id }, label = { Text(p.name) }) }
                        }
                        Spacer(Modifier.size(8.dp))
                    }
                    Text("Day", style = MaterialTheme.typography.labelLarge)
                    plan?.days?.forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = d.id == dayId, onClick = { dayId = d.id })
                            Text(d.name + if (d.exercises.any { it.exerciseId == exercise.id }) "  (already added)" else "")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (plans.isEmpty()) {
                TextButton(onClick = onCreatePlan) { Text("Create plan") }
            } else {
                TextButton(enabled = plan != null && dayId != null, onClick = {
                    val p = plan ?: return@TextButton
                    val d = p.days.firstOrNull { it.id == dayId } ?: return@TextButton
                    // App scope: the write must outlive this dialog.
                    container.appScope.launch {
                        container.plans.updateDay(p.id, d.id) { day ->
                            day.copy(exercises = day.exercises + PlanExercise(exerciseId = exercise.id, sets = exercise.sets, reps = exercise.reps, restSec = exercise.restSec))
                        }
                    }
                    onAdded(p.name, d.name)
                    onDismiss()
                }) { Text("Add") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
