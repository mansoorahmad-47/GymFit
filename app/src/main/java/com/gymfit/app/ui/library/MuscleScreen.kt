@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BackTopBar
import com.gymfit.app.ui.components.ExerciseRow
import com.gymfit.app.ui.components.SectionHeader

/** One muscle: where it is on the body and every exercise that trains it. */
@Composable
fun MuscleScreen(nav: AppNavigator, muscleId: String) {
    val muscle = Muscle.fromId(muscleId) ?: return
    val catalog = LocalAppContainer.current.catalog
    val (primary, secondary) = remember(muscle) { catalog.forMuscle(muscle) }

    Scaffold(topBar = { BackTopBar(muscle.label, nav::back) }) { padding ->
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp)) {
            item {
                Text(
                    "${muscle.anatomical} · ${muscle.group.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                BodyMapPair(
                    primary = setOf(muscle), secondary = emptySet(),
                    selected = muscle,
                    onMuscleClick = { if (it != muscle) nav.muscle(it.id) },
                    showLegend = false,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 12.dp),
                )
            }
            item { SectionHeader("Best exercises for ${muscle.label.lowercase()} (${primary.size})", Modifier.padding(horizontal = 16.dp)) }
            items(primary, key = { "p" + it.id }) { ex -> ExerciseRow(ex, onClick = { nav.exercise(ex.id) }) }
            if (secondary.isNotEmpty()) {
                item { SectionHeader("Also works it (${secondary.size})", Modifier.padding(horizontal = 16.dp)) }
                items(secondary, key = { "s" + it.id }) { ex -> ExerciseRow(ex, onClick = { nav.exercise(ex.id) }) }
            }
        }
    }
}
