@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.library

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.data.model.Category
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MuscleGroup
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.ExerciseRow
import com.gymfit.app.ui.components.SectionHeader

@Composable
fun LibraryScreen(nav: AppNavigator) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(topBar = { TopAppBar(title = { Text("Exercises") }) }) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("By muscle") })
                Tab(tab == 1, { tab = 1 }, text = { Text("All exercises") })
            }
            if (tab == 0) MuscleExplorer(nav) else AllExercises(nav)
        }
    }
}

@Composable
private fun MuscleExplorer(nav: AppNavigator) {
    val catalog = LocalAppContainer.current.catalog
    val counts = remember { Muscle.entries.associateWith { m -> catalog.all.count { m in it.primary } } }
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            Text(
                "Tap a muscle on the body to see every exercise that trains it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            BodyMapPair(
                primary = emptySet(), secondary = emptySet(),
                onMuscleClick = { nav.muscle(it.id) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 16.dp),
            )
        }
        MuscleGroup.entries.forEach { g ->
            item(key = g.name) { SectionHeader(g.label) }
            items(Muscle.inGroup(g), key = { it.id }) { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { nav.muscle(m.id) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(m.label, style = MaterialTheme.typography.bodyLarge)
                        Text(m.anatomical, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${counts[m]} exercises", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun AllExercises(nav: AppNavigator) {
    val catalog = LocalAppContainer.current.catalog
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var equipment by rememberSaveable { mutableStateOf<Equipment?>(null) }
    val results = remember(query, category, equipment) {
        catalog.search(query = query, categories = setOfNotNull(category), equipment = setOfNotNull(equipment))
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            OutlinedTextField(
                query, { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search exercises, machines, muscles") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
            )
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Category.entries) { c ->
                    FilterChip(selected = category == c, onClick = { category = if (category == c) null else c }, label = { Text(c.label) })
                }
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Equipment.entries) { e ->
                    FilterChip(selected = equipment == e, onClick = { equipment = if (equipment == e) null else e }, label = { Text(e.label) })
                }
            }
        }
        items(results, key = { it.id }) { ex -> ExerciseRow(ex, onClick = { nav.exercise(ex.id) }) }
    }
}
