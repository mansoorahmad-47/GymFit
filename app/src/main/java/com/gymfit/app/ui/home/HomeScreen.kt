@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gymfit.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.bodymap.BodyMapPair
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.InfoTag
import com.gymfit.app.ui.components.SectionHeader
import com.gymfit.app.ui.navigation.CoachRoute
import com.gymfit.app.ui.navigation.LibraryRoute
import com.gymfit.app.update.UpdateStatus

@Composable
fun HomeScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val active by container.plans.activePlan.collectAsStateWithLifecycle(initialValue = null)
    val plans by container.plans.plans.collectAsStateWithLifecycle(initialValue = emptyList())
    val update by container.updater.status.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("GymFit") }) }) { padding ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp)) {
            val u = update
            if (u is UpdateStatus.Available || u is UpdateStatus.ReadyToInstall) {
                item {
                    val version = (u as? UpdateStatus.Available)?.release?.version ?: (u as UpdateStatus.ReadyToInstall).release.version
                    Card(
                        onClick = nav::update,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                if (u is UpdateStatus.ReadyToInstall) "Version $version is ready to install" else "Version $version is available",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    }
                }
            }

            item {
                val plan = active ?: plans.firstOrNull()
                if (plan != null) ActivePlanCard(plan, isActive = active != null, nav)
                else GetStartedCard(nav)
            }

            item { SectionHeader("Training methods") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(WorkoutMethods.all, key = { it.id }) { m ->
                        ElevatedCard(onClick = { nav.methods(m.id) }, modifier = Modifier.width(220.dp).height(150.dp)) {
                            Column(Modifier.padding(14.dp)) {
                                Text(m.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    m.tagline, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.weight(1f))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    InfoTag(m.daysPerWeek)
                                    InfoTag(m.level)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader("Explore by muscle") {
                    TextButton(onClick = { nav.tab(LibraryRoute) }) { Text("All exercises") }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "Tap a muscle to see the exercises that train it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        BodyMapPair(
                            primary = emptySet(), secondary = emptySet(),
                            onMuscleClick = { nav.muscle(it.id) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        )
                    }
                }
            }

            item { SectionHeader("AI coach") }
            item {
                Card(onClick = { nav.tab(CoachRoute) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Let AI build your plan", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Connect ChatGPT, Claude or Gemini and get a plan with exercises picked for you.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePlanCard(plan: Plan, isActive: Boolean, nav: AppNavigator) {
    val method = WorkoutMethods.byId(plan.methodId)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (isActive) "YOUR CURRENT PLAN" else "LATEST PLAN",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            )
            Text(plan.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                (method?.name ?: "Custom") + " · ${plan.days.size} days · ${plan.days.sumOf { it.exercises.size }} exercises",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                plan.days.forEach { d ->
                    AssistChip(
                        onClick = { nav.plan(plan.id, d.id) },
                        label = { Text("${d.name} · ${d.exercises.size}") },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { nav.plan(plan.id) }) { Text("Open plan") }
        }
    }
}

@Composable
private fun GetStartedCard(nav: AppNavigator) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Build your training plan", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                "Pick a method like Push Pull Legs, choose exercises for every day (Push A, Pull B, Legs A…), " +
                    "and see exactly how to do each movement and which muscles it trains.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { nav.methods() }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create plan")
                }
                OutlinedButton(onClick = { nav.tab(CoachRoute) }) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ask AI")
                }
            }
        }
    }
}
