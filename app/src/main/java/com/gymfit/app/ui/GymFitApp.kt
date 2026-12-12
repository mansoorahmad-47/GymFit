package com.gymfit.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(onTab, enter = expandVertically(), exit = shrinkVertically()) {
                NavigationBar {
                    for (t in tabs) {
                        val selected = destination?.hierarchy?.any { it.hasRoute(t.route::class) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigator.tab(t.route) },
                            icon = { Icon(if (selected) t.selectedIcon else t.icon, contentDescription = null) },
                            label = { Text(t.label, maxLines = 1) },
                        )
                    }
                }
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
}
