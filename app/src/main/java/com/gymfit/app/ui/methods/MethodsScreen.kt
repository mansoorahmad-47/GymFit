@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.methods

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import com.gymfit.app.data.methods.WorkoutMethod
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.MovementPhoto
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.Tag
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.launch

private val DAY_OPTIONS = listOf("2–3 days", "4 days", "5–6 days", "Not sure")
private val LEVELS = listOf("Beginner", "Intermediate", "Advanced")
private val PLACES = listOf("Gym", "Home, no equipment")

private fun fitsDays(m: WorkoutMethod, choice: Int): Boolean {
    val n = m.days.size
    return when (choice) {
        0 -> n <= 3
        1 -> n == 4
        2 -> n >= 5
        else -> true
    }
}

private fun fitsLevel(m: WorkoutMethod, level: Int?): Boolean =
    level == null || m.level == "All levels" || m.level.equals(LEVELS[level], ignoreCase = true)

/** Guided method chooser: how often you can train + experience -> matching splits. */
@Composable
fun MethodsScreen(nav: AppNavigator, preselectedId: String?) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    var days by rememberSaveable { mutableIntStateOf(3) }
    var level by rememberSaveable { mutableStateOf<Int?>(null) }
    var place by rememberSaveable { mutableIntStateOf(if (WorkoutMethods.byId(preselectedId)?.atHome == true) 1 else 0) }
    var showAll by rememberSaveable { mutableStateOf(preselectedId != null) }
    var picked by rememberSaveable { mutableStateOf(preselectedId) }
    var creating by remember { mutableStateOf(false) }

    val atHome = place == 1
    val candidates = WorkoutMethods.all.filter { it.id != WorkoutMethods.CUSTOM.id && it.atHome == atHome }
    // There are few home plans, so the day count and level only narrow down gym plans.
    val matches = if (atHome) candidates else candidates.filter { fitsDays(it, days) && fitsLevel(it, level) }
    val also = if (atHome) emptyList() else candidates.filter { fitsDays(it, days) && !fitsLevel(it, level) }
    val selected = WorkoutMethods.byId(picked) ?: matches.firstOrNull()
    val isBest = selected != null && selected == matches.firstOrNull()

    fun create(m: WorkoutMethod) {
        if (creating) return
        creating = true
        container.appScope.launch {
            val withDefaults = m.days.any { it.defaults.isNotEmpty() }
            val plan = container.plans.fromMethod(m, if (m.id == WorkoutMethods.CUSTOM.id) "My plan" else m.name, withDefaults)
            container.plans.save(plan, makeActive = true)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { nav.newPlan(plan.id) }
        }
    }

    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { GfTopBar(onBack = nav::back, overline = "New plan") }
        item {
            Text("Where do you train?", style = GymFitType.heading, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp))
        }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PLACES.forEachIndexed { i, label ->
                    GfChip(label, selected = place == i, onClick = { place = i; picked = null }, modifier = Modifier.weight(if (i == 1) 1.6f else 1f))
                }
            }
        }
        item { Overline("How often can you train?", Modifier.padding(start = 24.dp, top = 18.dp, bottom = 8.dp)) }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DAY_OPTIONS.forEachIndexed { i, label ->
                    GfChip(label, selected = days == i, onClick = { days = i; picked = null }, modifier = Modifier.weight(1f))
                }
            }
        }
        item { Overline("Your experience", Modifier.padding(start = 24.dp, top = 18.dp, bottom = 8.dp)) }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LEVELS.forEachIndexed { i, label ->
                    GfChip(label, selected = level == i, onClick = { level = if (level == i) null else i; picked = null }, modifier = Modifier.weight(if (i == 1) 1.25f else 1f))
                }
            }
        }

        item {
            Overline(
                when (matches.size) { 0 -> "No exact match"; 1 -> "1 method fits"; else -> "${matches.size} methods fit" },
                Modifier.padding(start = 24.dp, top = 22.dp, bottom = 8.dp),
            )
        }
        if (selected != null) {
            item { SelectedMethodCard(selected, isBest, creating) { create(selected) } }
        }
        items(matches.filter { it != selected }, key = { "m-" + it.id }) { m -> MethodRow(m) { picked = m.id } }
        if (also.isNotEmpty() && level != null) {
            item {
                Text(
                    "Also possible: " + also.joinToString { "${it.name} (${it.days.size} days, ${it.level.lowercase()})" },
                    style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp),
                )
            }
        }
        if (!showAll) {
            item { TextAction("See all ${WorkoutMethods.all.size} methods", onClick = { showAll = true }, modifier = Modifier.padding(start = 18.dp, top = 6.dp)) }
        } else {
            item { Overline("All methods", Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp)) }
            items(WorkoutMethods.all.filter { it != selected }, key = { "a-" + it.id }) { m -> MethodRow(m) { picked = m.id } }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.navigationBarsPadding()) }
    }
}

@Composable
private fun SelectedMethodCard(m: WorkoutMethod, best: Boolean, busy: Boolean, onUse: () -> Unit) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), selected = true) {
        Overline(if (best) "Best match" else "Selected", color = c.accentText)
        Text(m.name, style = GymFitType.title, color = c.ink, modifier = Modifier.padding(top = 4.dp))
        Text("${m.tagline} · ${m.daysPerWeek} · ${m.level}", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            m.days.forEach { Tag(it.name) }
        }
        val hasDefaults = m.days.any { it.defaults.isNotEmpty() }
        Text(
            if (hasDefaults) "Starts with recommended exercises for every day. Change or swap any of them later."
            else "Starts with empty days that you fill with your own exercises.",
            style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 12.dp),
        )
        PrimaryButton(if (busy) "Creating…" else "Use ${m.name}", onClick = onUse, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
private fun MethodRow(m: WorkoutMethod, onClick: () -> Unit) {
    val c = GymFit.colors
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val first = m.days.firstOrNull()?.defaults?.firstOrNull()
            MovementPhoto(LocalAppContainer.current.catalog.get(first?.exerciseId), Modifier.width(72.dp).height(58.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name, style = GymFitType.titleSm, color = c.ink)
                Text("${m.tagline} · ${m.daysPerWeek} · ${m.level}", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkSubtle)
        }
        Hairline()
    }
}
