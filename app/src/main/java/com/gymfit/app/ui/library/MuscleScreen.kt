package com.gymfit.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.ExerciseListRow
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType

/**
 * One muscle and its exercises. Tapping another muscle on the body map switches this page to it
 * rather than opening a new page, so Back always leaves the muscle page in one step.
 */
@Composable
fun MuscleScreen(nav: AppNavigator, muscleId: String) {
    var shownId by rememberSaveable(muscleId) { mutableStateOf(muscleId) }
    val muscle = Muscle.fromId(shownId) ?: return
    val c = GymFit.colors
    val catalog = LocalAppContainer.current.catalog
    val (primary, secondary) = remember(muscle) { catalog.forMuscle(muscle) }
    val list = rememberLazyListState()
    LaunchedEffect(muscle) { if (list.firstVisibleItemIndex > 0) list.scrollToItem(0) }

    Column(Modifier.fillMaxSize().background(c.bg).navigationBarsPadding()) {
        GfTopBar(onBack = nav::back, overline = muscle.group.label)
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(muscle.label, style = GymFitType.display, color = c.ink)
                        Text(muscle.anatomical, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp))
                        Text("Main muscle in ${primary.size} exercises", style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(top = 14.dp))
                        if (secondary.isNotEmpty()) Text("Helps in ${secondary.size} more", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    BodyMapPair(
                        primary = setOf(muscle), secondary = emptySet(), selected = muscle,
                        onMuscleClick = { shownId = it.id },
                        showLegend = false,
                        modifier = Modifier.width(150.dp),
                    )
                }
            }
            item { Overline("Best for ${muscle.label} · ${primary.size}", Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp)) }
            items(primary, key = { "p" + it.id }) { ex -> ExerciseListRow(ex, muscleRowMeta(ex), onClick = { nav.exercise(ex.id) }) }
            if (secondary.isNotEmpty()) {
                item { Overline("Also works it · ${secondary.size}", Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp)) }
                items(secondary, key = { "s" + it.id }) { ex ->
                    ExerciseListRow(ex, ex.primary.joinToString(" · ") { it.label } + " first · " + ex.equipment.label, onClick = { nav.exercise(ex.id) })
                }
            }
        }
    }
}
