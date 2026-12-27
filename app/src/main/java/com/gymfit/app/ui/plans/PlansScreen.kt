@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BrandRow
import com.gymfit.app.ui.components.ConfirmDialog
import com.gymfit.app.ui.components.EmptyState
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.MovementPhoto
import com.gymfit.app.ui.components.MuscleFigure
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.TrainingCover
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
        BrandRow(nav::settings)
        Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("My plans", style = GymFitType.display, color = c.ink, modifier = Modifier.weight(1f))
            if (plans.isNotEmpty()) IconAction(Icons.Outlined.AddCircleOutline, "New plan", onClick = { nav.methods() })
        }
        if (plans.isEmpty()) {
            EmptyState(
                Icons.Outlined.CalendarMonth, "No plans yet",
                "Create a plan from a method like Push Pull Legs, or let the AI coach build one for you.",
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            ) {
                PrimaryButton("Create a plan", onClick = { nav.methods() }, modifier = Modifier.fillMaxWidth())
                SecondaryButton("Build with AI Coach", onClick = nav::buildPlanWithCoach, modifier = Modifier.fillMaxWidth())
            }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val activeId = state.activePlanId ?: plans.first().id
            val firstOther = plans.firstOrNull { it.id != activeId }
            items(plans, key = { it.id }) { plan ->
                if (plan.id == firstOther?.id) Text("Other plans", style = GymFitType.title, color = c.ink,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                PlanCard(
                    plan = plan,
                    active = plan.id == activeId,
                    onDay = { nav.plan(plan.id, it) },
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
private fun PlanCard(plan: Plan, active: Boolean, onDay: (String) -> Unit, onOpen: () -> Unit, onActivate: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    val c = GymFit.colors
    var menu by remember { mutableStateOf(false) }
    val catalog = LocalAppContainer.current.catalog
    val options: @Composable () -> Unit = {
        Box {
            IconAction(Icons.Filled.MoreHoriz, "Options for ${plan.name}", onClick = { menu = true }, tint = if (active) Color.White else c.inkMuted)
            DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = c.surfaceRaised) {
                if (!active) DropdownMenuItem(text = { Text("Set as current plan", color = c.ink) }, onClick = { menu = false; onActivate() })
                DropdownMenuItem(text = { Text("Duplicate", color = c.ink) }, onClick = { menu = false; onDuplicate() })
                DropdownMenuItem(text = { Text("Delete", color = c.danger) }, onClick = { menu = false; onDelete() })
            }
        }
    }
    if (active) {
        TrainingCover(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
            Column(Modifier.padding(start = 18.dp, end = 48.dp, top = 24.dp, bottom = 24.dp)) {
                Overline("Current plan", color = c.accent)
                Text(plan.name, style = GymFitType.heading, color = Color.White, modifier = Modifier.padding(vertical = 6.dp))
                Text("${plan.days.size} days · ${plan.days.sumOf { it.exercises.size }} exercises",
                    style = GymFitType.body, color = Color.White)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) { options() }
        }
        plan.days.take(3).forEach { day ->
            Row(Modifier.fillMaxWidth().clickable { onDay(day.id) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val first = day.exercises.firstOrNull()?.let { catalog.get(it.exerciseId) }
                val focus = day.focus.mapNotNull { Muscle.fromId(it) }.toSet().ifEmpty { first?.primary.orEmpty().toSet() }
                Box(Modifier.width(68.dp).height(60.dp), contentAlignment = Alignment.Center) {
                    if (focus.isEmpty()) MovementPhoto(first, Modifier.fillMaxSize())
                    else MuscleFigure(focus, emptySet(), width = 30.dp)
                }
                Text(day.name, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                Text(if (day.exercises.size == 1) "1 exercise" else "${day.exercises.size} exercises",
                    style = GymFitType.meta, color = c.inkMuted)
                Icon(Icons.Filled.ChevronRight, null, tint = c.inkMuted)
            }
            Hairline()
        }
        if (plan.days.size > 3) TextAction("View all ${plan.days.size} days →", onClick = onOpen)
    } else {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val first = plan.days.firstNotNullOfOrNull { it.exercises.firstOrNull() }
            MovementPhoto(first?.let { catalog.get(it.exerciseId) }, Modifier.width(84.dp).height(63.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(plan.name, style = GymFitType.bodyStrong, color = c.ink)
                Text("${plan.days.size} days" + if (plan.source == "ai") " · AI Coach" else "",
                    style = GymFitType.meta, color = c.inkMuted)
            }
            options()
        }
        Hairline()
    }
}
