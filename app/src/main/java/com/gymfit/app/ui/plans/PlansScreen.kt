@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.gymfit.app.ui.components.InfoTag
import kotlinx.coroutines.launch

@Composable
fun PlansScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val plans = state.plans.sortedByDescending { it.updatedAt }
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Plan?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("My plans") }) },
        floatingActionButton = {
            if (plans.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { nav.methods() },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("New plan") },
                )
            }
        },
    ) { padding ->
        if (plans.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxWidth()) {
                EmptyState(
                    Icons.Default.CalendarMonth,
                    "No plans yet",
                    "Create a plan from a method like Push Pull Legs, or let the AI coach build one for you.",
                ) {
                    Button(onClick = { nav.methods() }) { Text("Create a plan") }
                }
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(plans, key = { it.id }) { plan ->
                val active = plan.id == state.activePlanId
                PlanCard(
                    plan = plan,
                    active = active,
                    onOpen = { nav.plan(plan.id) },
                    onActivate = { scope.launch { container.plans.setActive(plan.id) } },
                    onDuplicate = { scope.launch { container.plans.duplicate(plan.id) } },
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
            onConfirm = { scope.launch { container.plans.delete(p.id) } },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun PlanCard(
    plan: Plan,
    active: Boolean,
    onOpen: () -> Unit,
    onActivate: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        colors = if (active) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (active) InfoTag("ACTIVE", color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                    if (plan.source == "ai") {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Made by AI", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(0.dp))
                    }
                }
                Text(plan.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${WorkoutMethods.byId(plan.methodId)?.name ?: "Custom"} · ${plan.days.size} days · ${plan.days.sumOf { it.exercises.size }} exercises",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    plan.days.joinToString("  ·  ") { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Plan options") }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    if (!active) DropdownMenuItem(text = { Text("Set as current plan") }, onClick = { menu = false; onActivate() })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}
