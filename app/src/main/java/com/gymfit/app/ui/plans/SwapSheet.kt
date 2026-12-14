@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.ExerciseThumb
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.GfSheet
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.prescription
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.launch

/** What is free right now, as equipment groups. */
private val FREE_OPTIONS: List<Pair<String, Set<Equipment>?>> = listOf(
    "Anything" to null,
    "Dumbbells or a plate" to setOf(Equipment.DUMBBELL, Equipment.KETTLEBELL, Equipment.PLATE),
    "Barbell" to setOf(Equipment.BARBELL, Equipment.EZ_BAR),
    "Machine" to setOf(Equipment.MACHINE),
    "Cable" to setOf(Equipment.CABLE),
    "Smith machine" to setOf(Equipment.SMITH),
    "Nothing (bodyweight)" to setOf(Equipment.BODYWEIGHT, Equipment.AB_WHEEL),
)

/**
 * "What's free right now?" swap: alternatives filtered by the equipment that is available.
 * Exercises already on the day ([inDay], exercise ids) are never offered, so a day can't end up with one twice.
 */
@Composable
fun SwapSheet(planId: String, dayId: String, entry: PlanExercise, inDay: Set<String>, nav: AppNavigator, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val original = container.catalog.get(entry.exerciseId)
    if (original == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val all = remember(original.id) { container.catalog.substitutes(original, limit = 40) }
    var choice by remember { mutableIntStateOf(0) }
    val allowed = FREE_OPTIONS[choice].second
    val subs = all.filter { (allowed == null || it.exercise.equipment in allowed) && it.exercise.id !in inDay }.take(8)

    GfSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Overline("Swap ${original.name}")
            Text("What's free right now?", style = GymFitType.title.copy(fontSize = GymFitType.title.fontSize * 1.1f), color = c.ink, modifier = Modifier.padding(top = 4.dp))
        }
        FlowRow(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FREE_OPTIONS.forEachIndexed { i, (label, _) -> GfChip(label, selected = choice == i, onClick = { choice = i }, height = 40.dp) }
        }
        Text(
            (if (subs.isEmpty()) "No swaps with ${FREE_OPTIONS[choice].first.lowercase()}" else "${subs.size} swaps") +
                " · keeps ${prescription(entry.sets, entry.reps, entry.restSec)}",
            style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
            items(subs, key = { it.exercise.id }) { sub ->
                Hairline()
                Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExerciseThumb(sub.exercise, size = 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sub.exercise.name, style = GymFitType.bodyStrong, color = c.ink)
                        Text(sub.reason, style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 3.dp))
                    }
                    SecondaryButton("Swap", height = 40.dp, onClick = {
                        container.appScope.launch {
                            container.plans.updateDay(planId, dayId) { d ->
                                if (d.exercises.any { it.exerciseId == sub.exercise.id }) d
                                else d.copy(exercises = d.exercises.map { if (it.id == entry.id) it.copy(exerciseId = sub.exercise.id) else it })
                            }
                        }
                        onDismiss()
                    })
                }
            }
        }
        TextAction("Browse all exercises", onClick = { onDismiss(); nav.picker(planId, dayId, entry.id) }, modifier = Modifier.padding(start = 14.dp, top = 8.dp))
    }
}
