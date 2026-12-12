@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gymfit.app.ui.methods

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.methods.WorkoutMethod
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BackTopBar
import com.gymfit.app.ui.components.InfoTag
import kotlinx.coroutines.launch

/** Choose a training method (PPL, Upper/Lower, single muscle…) and create a plan from it. */
@Composable
fun MethodsScreen(nav: AppNavigator, preselectedId: String?) {
    var creating by rememberSaveable { mutableStateOf(preselectedId) }

    Scaffold(topBar = { BackTopBar("Choose a method", nav::back) }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Every method comes with ready-made days. You choose the exercises for each day yourself, " +
                        "or start from our recommended picks and swap anything you like.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(WorkoutMethods.all, key = { it.id }) { m -> MethodCard(m) { creating = m.id } }
        }
    }

    WorkoutMethods.byId(creating)?.let { method ->
        CreatePlanDialog(method, onDismiss = { creating = null }) { planId ->
            creating = null
            nav.newPlan(planId)
        }
    }
}

@Composable
private fun MethodCard(m: WorkoutMethod, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                InfoTag(m.daysPerWeek)
            }
            Text(m.tagline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(m.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                m.days.forEach { InfoTag(it.name, color = MaterialTheme.colorScheme.secondaryContainer) }
            }
            Spacer(Modifier.height(6.dp))
            Text("Level: ${m.level}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CreatePlanDialog(method: WorkoutMethod, onDismiss: () -> Unit, onCreated: (String) -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var name by remember(method.id) { mutableStateOf(method.name) }
    val hasDefaults = method.days.any { it.defaults.isNotEmpty() }
    var withDefaults by remember(method.id) { mutableStateOf(hasDefaults) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New ${method.name} plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Plan name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (hasDefaults) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Start with recommended exercises", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "You can change, swap or remove any of them.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(withDefaults, { withDefaults = it })
                    }
                }
                Text(
                    "Days: " + method.days.joinToString { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                scope.launch {
                    val plan = container.plans.fromMethod(method, name.trim(), withDefaults)
                    container.plans.save(plan, makeActive = true)
                    onCreated(plan.id)
                }
            }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
