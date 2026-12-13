@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.ConfirmDialog
import com.gymfit.app.ui.components.EmptyState
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.ScreenTitle
import com.gymfit.app.ui.components.Tag
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.launch

@Composable
fun PlansScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val plans = state.plans.sortedWith(compareByDescending<Plan> { it.id == state.activePlanId }.thenByDescending { it.updatedAt })
    var deleting by remember { mutableStateOf<Plan?>(null) }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        ScreenTitle("My plans") {
            if (plans.isNotEmpty()) PrimaryButton("New plan", onClick = { nav.methods() }, icon = Icons.Filled.Add, height = 44.dp)
        }
        if (plans.isEmpty()) {
            EmptyState(
                Icons.Outlined.CalendarMonth, "No plans yet",
                "Create a plan from a method like Push Pull Legs, or let the AI coach build one for you.",
                Modifier.padding(16.dp),
            ) { PrimaryButton("Create a plan", onClick = { nav.methods() }, modifier = Modifier.fillMaxWidth()) }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(plans, key = { it.id }) { plan ->
                PlanCard(
                    plan = plan,
                    active = plan.id == state.activePlanId,
                    onOpen = { nav.plan(plan.id) },
                    onActivate = { container.appScope.launch { container.plans.setActive(plan.id) } },
                    onDuplicate = { container.appScope.launch { container.plans.duplicate(plan.id) } },
                    onDelete = { deleting = plan },
                )
            }
        }
    }

    deleting?.let { p ->
        ConfirmDialog(
            title = "Delete plan?",
            message = "\"${p.name}\" and all its days will be removed.",
            confirmLabel = "Delete",
            onConfirm = { container.appScope.launch { container.plans.delete(p.id) } },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun PlanCard(plan: Plan, active: Boolean, onOpen: () -> Unit, onActivate: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    val c = GymFit.colors
    var menu by remember { mutableStateOf(false) }
    GfCard(Modifier.fillMaxWidth(), selected = active, onClick = onOpen) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                when {
                    active -> Overline("Current plan", Modifier.padding(bottom = 4.dp), color = c.accentText)
                    plan.source == "ai" -> Overline("Made by AI coach", Modifier.padding(bottom = 4.dp), color = c.accentText)
                }
                Text(plan.name, style = GymFitType.title.copy(fontSize = GymFitType.titleSm.fontSize * 1.1f), color = c.ink)
                Text(
                    "${WorkoutMethods.byId(plan.methodId)?.name ?: "Custom"} · ${plan.days.size} days · ${plan.days.sumOf { it.exercises.size }} exercises",
                    style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box {
                IconAction(Icons.Filled.MoreHoriz, "Options for ${plan.name}", onClick = { menu = true }, tint = c.inkSubtle, modifier = Modifier.padding(top = 0.dp))
                DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = c.surfaceRaised) {
                    if (!active) DropdownMenuItem(text = { Text("Set as current plan", color = c.ink) }, onClick = { menu = false; onActivate() })
                    DropdownMenuItem(text = { Text("Duplicate", color = c.ink) }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Delete", color = c.danger) }, onClick = { menu = false; onDelete() })
                }
            }
        }
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            plan.days.forEach { Tag(it.name) }
        }
    }
}
