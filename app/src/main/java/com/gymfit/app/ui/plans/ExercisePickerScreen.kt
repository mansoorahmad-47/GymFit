@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MuscleGroup
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BackTopBar
import com.gymfit.app.ui.components.ExerciseRow
import kotlinx.coroutines.launch

/** Pick exercises/machines for one day of a plan (or a replacement for one exercise). */
@Composable
fun ExercisePickerScreen(nav: AppNavigator, planId: String, dayId: String, replaceEntryId: String?) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val plan by container.plans.plan(planId).collectAsStateWithLifecycle(initialValue = null)
    val day = plan?.days?.firstOrNull { it.id == dayId }
    val replacing = replaceEntryId?.let { id -> day?.exercises?.firstOrNull { it.id == id } }
    val focus = day?.focus?.mapNotNull { Muscle.fromId(it) }.orEmpty()

    var query by rememberSaveable { mutableStateOf("") }
    var onlyFocus by rememberSaveable { mutableStateOf(true) }
    var group by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var equipment by rememberSaveable { mutableStateOf<Equipment?>(null) }

    val results = remember(query, onlyFocus, group, equipment, focus) {
        val muscles = when {
            group != null -> Muscle.inGroup(group!!).toSet()
            onlyFocus && focus.isNotEmpty() -> focus.toSet()
            else -> emptySet()
        }
        container.catalog.search(
            query = query,
            muscles = muscles,
            equipment = setOfNotNull(equipment),
        )
    }
    val inDay = day?.exercises?.map { it.exerciseId }?.toSet().orEmpty()

    val title = when {
        replacing != null -> "Replace " + (container.catalog.get(replacing.exerciseId)?.name ?: "exercise")
        day != null -> "Add to ${day.name}"
        else -> "Exercises"
    }

    Scaffold(topBar = { BackTopBar(title, nav::back) }) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
            OutlinedTextField(
                query, { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("Search exercises, machines, muscles") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (focus.isNotEmpty()) {
                    item {
                        FilterChip(
                            selected = onlyFocus && group == null,
                            onClick = { onlyFocus = !onlyFocus; group = null },
                            label = { Text("Fits ${day?.name}") },
                        )
                    }
                }
                items(MuscleGroup.entries) { g ->
                    FilterChip(selected = group == g, onClick = { group = if (group == g) null else g }, label = { Text(g.label) })
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Equipment.entries) { e ->
                    FilterChip(selected = equipment == e, onClick = { equipment = if (equipment == e) null else e }, label = { Text(e.label) })
                }
            }
            Text(
                "${results.size} exercises" + if (replacing == null) " · tap to add or remove" else " · tap to choose",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)) {
                items(results, key = { it.id }) { ex ->
                    val added = ex.id in inDay
                    ExerciseRow(
                        ex,
                        onClick = {
                            scope.launch {
                                if (replacing != null) {
                                    container.plans.updateDay(planId, dayId) { d ->
                                        d.copy(exercises = d.exercises.map { if (it.id == replacing.id) it.copy(exerciseId = ex.id) else it })
                                    }
                                    nav.back()
                                } else if (added) {
                                    container.plans.updateDay(planId, dayId) { d -> d.copy(exercises = d.exercises.filterNot { it.exerciseId == ex.id }) }
                                } else {
                                    container.plans.updateDay(planId, dayId) { d ->
                                        d.copy(exercises = d.exercises + PlanExercise(exerciseId = ex.id, sets = ex.sets, reps = ex.reps, restSec = ex.restSec))
                                    }
                                }
                            }
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { nav.exercise(ex.id) }) { Icon(Icons.Outlined.Info, contentDescription = "How to do ${ex.name}") }
                                if (replacing == null) {
                                    Icon(
                                        if (added) Icons.Default.CheckCircle else Icons.Default.AddCircleOutline,
                                        contentDescription = if (added) "Added" else "Add",
                                        tint = if (added) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
