package com.gymfit.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import com.gymfit.app.update.UpdateStatus
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.gymfit.app.ui.coach.CoachScreen
import com.gymfit.app.ui.exercise.ExerciseDetailScreen
import com.gymfit.app.ui.home.HomeScreen
import com.gymfit.app.ui.library.LibraryScreen
import com.gymfit.app.ui.library.MuscleScreen
import com.gymfit.app.ui.methods.MethodsScreen
import com.gymfit.app.ui.calendar.CalendarScreen
import com.gymfit.app.ui.navigation.CalendarRoute
import com.gymfit.app.ui.navigation.CoachRoute
import com.gymfit.app.ui.navigation.ExerciseDetailRoute
import com.gymfit.app.ui.navigation.ExercisePickerRoute
import com.gymfit.app.ui.navigation.HomeRoute
import com.gymfit.app.ui.navigation.LibraryRoute
import com.gymfit.app.ui.navigation.MethodsRoute
import com.gymfit.app.ui.navigation.MuscleRoute
import com.gymfit.app.ui.navigation.PlanEditorRoute
import com.gymfit.app.ui.navigation.PlansRoute
import com.gymfit.app.ui.navigation.SettingsRoute
import com.gymfit.app.ui.navigation.UpdateRoute
import com.gymfit.app.ui.plans.ExercisePickerScreen
import com.gymfit.app.ui.plans.PlanEditorScreen
import com.gymfit.app.ui.plans.PlansScreen
import com.gymfit.app.ui.settings.SettingsScreen
import com.gymfit.app.ui.update.UpdatePrompt
import com.gymfit.app.ui.update.UpdateScreen
import kotlinx.coroutines.flow.MutableStateFlow

private data class Tab(val route: Any, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(HomeRoute, "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Tab(PlansRoute, "Plans", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    Tab(LibraryRoute, "Exercises", Icons.Outlined.FitnessCenter, Icons.Filled.FitnessCenter),
    Tab(CoachRoute, "AI Coach", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    Tab(SettingsRoute, "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
)

/** Navigation shortcuts shared by all screens. */
class AppNavigator(private val nav: NavHostController) {
    /** Ignores repeated taps while a screen transition is still running. */
    fun back() {
        val current = nav.currentBackStackEntry ?: return
        if (!current.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (nav.previousBackStackEntry == null) return
        nav.popBackStack()
    }

    fun tab(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    fun exercise(id: String) = nav.navigate(ExerciseDetailRoute(id))
    fun muscle(id: String) = nav.navigate(MuscleRoute(id))
    fun methods(methodId: String? = null) = nav.navigate(MethodsRoute(methodId))
    fun plan(planId: String, dayId: String? = null) = nav.navigate(PlanEditorRoute(planId, dayId)) {
        launchSingleTop = true
    }

    /** Opens a freshly created plan, removing the screens used to create it from the back stack. */
    fun newPlan(planId: String) = nav.navigate(PlanEditorRoute(planId)) {
        popUpTo(nav.graph.findStartDestination().id)
        launchSingleTop = true
    }

    fun picker(planId: String, dayId: String, replaceEntryId: String? = null) =
        nav.navigate(ExercisePickerRoute(planId, dayId, replaceEntryId))

    fun update() = nav.navigate(UpdateRoute) { launchSingleTop = true }
    fun calendar() = nav.navigate(CalendarRoute) { launchSingleTop = true }
}

@Composable
fun GymFitApp(openUpdateRequest: MutableStateFlow<Boolean>) {
    val nav = rememberNavController()
    val navigator = androidx.compose.runtime.remember(nav) { AppNavigator(nav) }
    val backStack by nav.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val onTab = tabs.any { t -> destination?.hierarchy?.any { it.hasRoute(t.route::class) } == true }

    LaunchedEffect(Unit) {
        openUpdateRequest.collect { open ->
            if (open) {
                openUpdateRequest.value = false
                navigator.update()
            }
        }
    }

    val updateStatus by LocalAppContainer.current.updater.status.collectAsStateWithLifecycle()
    val updateReady = updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.ReadyToInstall

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = GymFit.colors.bg,
        contentColor = GymFit.colors.ink,
        bottomBar = {
            AnimatedVisibility(onTab, enter = expandVertically(), exit = shrinkVertically()) {
                GfNavBar(
                    isSelected = { t -> destination?.hierarchy?.any { it.hasRoute(t.route::class) } == true },
                    onSelect = { navigator.tab(it.route) },
                    settingsBadge = updateReady,
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = HomeRoute,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            composable<HomeRoute> { HomeScreen(navigator) }
            composable<PlansRoute> { PlansScreen(navigator) }
            composable<LibraryRoute> { LibraryScreen(navigator) }
            composable<CoachRoute> { CoachScreen(navigator) }
            composable<SettingsRoute> { SettingsScreen(navigator) }
            composable<UpdateRoute> { UpdateScreen(navigator) }
            composable<CalendarRoute> { CalendarScreen(navigator) }
            composable<MethodsRoute> { MethodsScreen(navigator, it.toRoute<MethodsRoute>().methodId) }
            composable<PlanEditorRoute> {
                val r = it.toRoute<PlanEditorRoute>()
                PlanEditorScreen(navigator, r.planId, r.dayId)
            }
            composable<ExercisePickerRoute> {
                val r = it.toRoute<ExercisePickerRoute>()
                ExercisePickerScreen(navigator, r.planId, r.dayId, r.replaceEntryId)
            }
            composable<ExerciseDetailRoute> { ExerciseDetailScreen(navigator, it.toRoute<ExerciseDetailRoute>().exerciseId) }
            composable<MuscleRoute> { MuscleScreen(navigator, it.toRoute<MuscleRoute>().muscleId) }
        }
    }
    // The update screen already shows the same thing.
    UpdatePrompt(hidden = destination?.hasRoute(UpdateRoute::class) == true)
}

@Composable
private fun GfNavBar(isSelected: (Tab) -> Boolean, onSelect: (Tab) -> Unit, settingsBadge: Boolean) {
    val c = GymFit.colors
    Column(Modifier.fillMaxWidth().background(c.surfaceBar)) {
        Hairline()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp)) {
            for (t in tabs) {
                val on = isSelected(t)
                val badge = settingsBadge && t.route == SettingsRoute
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) { onSelect(t) }
                        .semantics(mergeDescendants = true) {
                            selected = on
                            contentDescription = if (badge) "${t.label}, update ready" else t.label
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(width = 56.dp, height = 30.dp).clip(RoundedCornerShape(999.dp)).background(if (on) c.surfaceRaised else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (on) t.selectedIcon else t.icon, contentDescription = null, tint = if (on) c.accentText else c.inkSubtle, modifier = Modifier.size(22.dp))
                        if (badge) Box(Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 13.dp).size(8.dp).background(c.accent, CircleShape))
                    }
                    Text(t.label, style = GymFitType.caption.copy(fontWeight = FontWeight.SemiBold), color = if (on) c.ink else c.inkSubtle, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
