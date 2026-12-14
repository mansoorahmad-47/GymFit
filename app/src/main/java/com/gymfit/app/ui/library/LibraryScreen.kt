package com.gymfit.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.data.model.Category
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MuscleGroup
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.ExerciseListRow
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.ScreenTitle
import com.gymfit.app.ui.components.SearchField
import com.gymfit.app.ui.components.SegmentedTabs
import com.gymfit.app.ui.components.equipmentMeta
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType

@Composable
fun LibraryScreen(nav: AppNavigator) {
    val c = GymFit.colors
    val total = LocalAppContainer.current.catalog.all.size
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.isNotBlank()
    Column(Modifier.fillMaxSize().background(c.bg)) {
        ScreenTitle("Exercises")
        SearchField(query, { query = it }, "Search exercises, machines, muscles", Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        // Typing searches every exercise whichever tab is open; clearing the box brings the tab back.
        if (!searching) SegmentedTabs(listOf("By muscle", "All $total"), tab, { tab = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        if (!searching && tab == 0) MuscleExplorer(nav) else AllExercises(nav, query)
    }
}

@Composable
private fun MuscleExplorer(nav: AppNavigator) {
    val c = GymFit.colors
    val catalog = LocalAppContainer.current.catalog
    val counts = remember { Muscle.entries.associateWith { m -> catalog.all.count { m in it.primary } } }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            GfCard(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), padding = PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
                BodyMapPair(
                    primary = emptySet(), secondary = emptySet(),
                    onMuscleClick = { nav.muscle(it.id) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                )
                Text(
                    "Tap a muscle to see what trains it", style = GymFitType.caption, color = c.inkSubtle,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                )
            }
        }
        MuscleGroup.entries.forEach { g ->
            item(key = g.name) { Overline(g.label, Modifier.padding(start = 24.dp, top = 22.dp, bottom = 4.dp)) }
            items(Muscle.inGroup(g), key = { it.id }) { m ->
                Column(Modifier.padding(start = 24.dp)) {
                    Hairline()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) { nav.muscle(m.id) }.padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(m.label, style = GymFitType.bodyStrong, color = c.ink)
                            Text(m.anatomical, style = GymFitType.caption, color = c.inkMuted)
                        }
                        Text("${counts[m]}", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(end = 4.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkSubtle)
                    }
                }
            }
        }
    }
}

@Composable
private fun AllExercises(nav: AppNavigator, query: String) {
    val c = GymFit.colors
    val catalog = LocalAppContainer.current.catalog
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var equipment by rememberSaveable { mutableStateOf<Equipment?>(null) }
    val results = remember(query, category, equipment) {
        catalog.search(query = query, categories = setOfNotNull(category), equipment = setOfNotNull(equipment))
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(Category.entries) { k -> GfChip(k.label, selected = category == k, onClick = { category = if (category == k) null else k }, height = 40.dp) }
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(Equipment.entries) { e -> GfChip(e.label, selected = equipment == e, onClick = { equipment = if (equipment == e) null else e }, height = 40.dp) }
            }
        }
        item { Overline(if (results.size == 1) "1 exercise" else "${results.size} exercises", Modifier.padding(start = 24.dp, top = 18.dp, bottom = 4.dp)) }
        items(results, key = { it.id }) { ex ->
            ExerciseListRow(ex, ex.primary.joinToString(" · ") { it.label } + " · " + ex.equipment.label, onClick = { nav.exercise(ex.id) })
        }
        if (results.isEmpty()) {
            item {
                Text(
                    if (query.isNotBlank()) "Nothing matches \u201c${query.trim()}\u201d. Try a shorter word or another filter." else "No exercises with these filters.",
                    style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
                )
            }
        }
    }
}

/** Muscle list row meta, reused by [MuscleScreen]. */
internal fun muscleRowMeta(ex: com.gymfit.app.data.model.Exercise): String = equipmentMeta(ex)
