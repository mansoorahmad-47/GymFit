package com.gymfit.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.bodymap.BodyView
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MusclePart
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.ChoiceChips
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
    var part by rememberSaveable(shownId) { mutableStateOf<MusclePart?>(null) }
    val (primary, secondary) = remember(muscle, part) { catalog.forMuscle(muscle, part) }
    val parts = remember(muscle) { MusclePart.of(muscle) }
    val name = part?.fullName ?: muscle.label
    val list = rememberLazyListState()
    val target = setOf(muscle)
    val view = BodyView.forTargets(target)

    Column(Modifier.fillMaxSize().background(c.bg).navigationBarsPadding()) {
        GfTopBar(onBack = nav::back, overline = muscle.group.label)
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(name, style = GymFitType.heading, color = c.ink)
                    Text(part?.anatomical ?: muscle.anatomical, style = GymFitType.meta, color = c.inkMuted,
                        modifier = Modifier.padding(top = 4.dp))
                }
                BodyMapPair(
                    primary = target, secondary = emptySet(), selected = muscle, part = part,
                    view = view, showLegend = false, showLabels = false,
                    onMuscleClick = { next ->
                        if (next != muscle) {
                            shownId = next.id
                            list.requestScrollToItem(0)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)
                        .wrapContentWidth().widthIn(max = if (view == BodyView.LOWER) 372.dp else 416.dp),
                )
            }
            item {
                ChoiceChips(parts, part, { it.label }, count = { p -> catalog.forMuscle(muscle, p).let { it.first.size + it.second.size } },
                    choose = { part = it }, modifier = Modifier.padding(top = 16.dp))
                if (part != null) Text("These work it the most. The rest of the muscle always helps.", style = GymFitType.caption,
                    color = c.inkMuted, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp))
            }
            if (primary.isNotEmpty()) item { Overline("Best for $name · ${primary.size}", Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp)) }
            items(primary, key = { "p" + it.id }) { ex -> ExerciseListRow(ex, muscleRowMeta(ex), onClick = { nav.exercise(ex.id) }) }
            if (secondary.isNotEmpty()) {
                item { Overline("Also works it · ${secondary.size}", Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp)) }
                items(secondary, key = { "s" + it.id }) { ex ->
                    ExerciseListRow(ex, ex.primary.joinToString(" · ") { ex.nameOf(it) } + " first · " + ex.equipment.label, onClick = { nav.exercise(ex.id) })
                }
            }
        }
    }
}
