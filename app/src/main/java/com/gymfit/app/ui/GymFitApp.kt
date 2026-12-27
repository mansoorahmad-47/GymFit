package com.gymfit.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.gymfit.app.ui.calendar.CalendarScreen
import com.gymfit.app.ui.coach.CoachScreen
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.exercise.ExerciseDetailScreen
import com.gymfit.app.ui.food.FoodScreen
import com.gymfit.app.ui.food.TrackSection
import com.gymfit.app.ui.home.HomeScreen
import com.gymfit.app.ui.library.LibraryScreen
import com.gymfit.app.ui.library.MuscleScreen
import com.gymfit.app.ui.methods.MethodsScreen
import com.gymfit.app.ui.navigation.CalendarRoute
import com.gymfit.app.ui.navigation.CoachRoute
import com.gymfit.app.ui.navigation.ExerciseDetailRoute
import com.gymfit.app.ui.navigation.ExercisePickerRoute
import com.gymfit.app.ui.navigation.HomeRoute
import com.gymfit.app.ui.navigation.LibraryRoute
import com.gymfit.app.ui.navigation.MethodsRoute
import com.gymfit.app.ui.navigation.MuscleRoute
import com.gymfit.app.ui.navigation.FoodRoute
import com.gymfit.app.ui.navigation.PlanEditorRoute
import com.gymfit.app.ui.navigation.PlansRoute
import com.gymfit.app.ui.navigation.SettingsRoute
import com.gymfit.app.ui.navigation.UpdateRoute
import com.gymfit.app.ui.plans.ExercisePickerScreen
import com.gymfit.app.ui.plans.PlanEditorScreen
import com.gymfit.app.ui.plans.PlansScreen
import com.gymfit.app.ui.settings.SettingsScreen
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import com.gymfit.app.ui.update.UpdatePrompt
import com.gymfit.app.ui.update.UpdateScreen
import kotlinx.coroutines.flow.MutableStateFlow

private data class Tab(val route: Any, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(HomeRoute, "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Tab(PlansRoute, "Plans", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    Tab(LibraryRoute, "Exercises", Icons.Outlined.FitnessCenter, Icons.Filled.FitnessCenter),
    Tab(CoachRoute, "AI Coach", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    Tab(FoodRoute, "Track", Icons.Outlined.MonitorHeart, Icons.Filled.MonitorHeart),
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

    fun buildPlanWithCoach() {
        tab(CoachRoute)
        nav.currentBackStackEntry?.savedStateHandle?.set("buildPlan", true)
    }

    fun muscleExplorer() {
        tab(LibraryRoute)
        nav.currentBackStackEntry?.savedStateHandle?.set("openMuscles", true)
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
    fun settings() = nav.navigate(SettingsRoute) { launchSingleTop = true }

    fun track(section: TrackSection) {
        tab(FoodRoute)
        nav.currentBackStackEntry?.savedStateHandle?.set("trackSection", section.ordinal)
    }
}

private fun NavBackStackEntry.isTab() = tabs.any { t -> destination.hierarchy.any { it.hasRoute(t.route::class) } }

/** Switching tabs crossfades cleanly; push/back uses 100% opaque horizontal card slides with zero text bleed-through. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() = initialState.isTab() && targetState.isTab()

private val openEnter: EnterTransition =
    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it }
private val openExit: ExitTransition =
    slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 }
private val backEnter: EnterTransition =
    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 4 }
private val backExit: ExitTransition =
    slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it }

private fun tabEnterTransition(): EnterTransition = fadeIn(tween(150))

private fun tabExitTransition(): ExitTransition = fadeOut(tween(120))

@Composable
fun GymFitApp(openUpdateRequest: MutableStateFlow<Boolean>) {
    val nav = rememberNavController()
    val navigator = androidx.compose.runtime.remember(nav) { AppNavigator(nav) }
    val backStack by nav.currentBackStackEntryAsState()
    val destination = backStack?.destination

    LaunchedEffect(Unit) {
        openUpdateRequest.collect { open ->
            if (open) {
                openUpdateRequest.value = false
                navigator.update()
            }
        }
    }

    /** A tab's screen with the tab bar under it. The bar belongs to the page, so it slides away with it. */
    @Composable
    fun TabPage(route: Any, content: @Composable () -> Unit) {
        var barHeight by remember { mutableIntStateOf(0) }
        val barDp = with(LocalDensity.current) { barHeight.toDp() }
        Column(Modifier.fillMaxSize().background(GymFit.colors.bg)) {
            // The bar covers the bottom inset (and sits under the keyboard), so the screen above it must not pad for it again.
            Box(Modifier.weight(1f).consumeWindowInsets(PaddingValues(bottom = barDp))) { content() }
            GfNavBar(
                isSelected = { it.route == route },
                onSelect = { navigator.tab(it.route) },
                modifier = Modifier.onSizeChanged { barHeight = it.height },
            )
        }
    }

    /** Every other screen: opaque, so the one sliding over it hides it completely. */
    @Composable
    fun Page(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(GymFit.colors.bg)) { content() }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = GymFit.colors.bg,
        contentColor = GymFit.colors.ink,
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = HomeRoute,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            enterTransition = { if (betweenTabs()) tabEnterTransition() else openEnter },
            exitTransition = { if (betweenTabs()) tabExitTransition() else openExit },
            popEnterTransition = { if (betweenTabs()) tabEnterTransition() else backEnter },
            popExitTransition = { if (betweenTabs()) tabExitTransition() else backExit },
            sizeTransform = { null },
        ) {
            composable<HomeRoute> { TabPage(HomeRoute) { HomeScreen(navigator) } }
            composable<PlansRoute> { TabPage(PlansRoute) { PlansScreen(navigator) } }
            composable<LibraryRoute> { entry ->
                val muscles by entry.savedStateHandle.getStateFlow("openMuscles", false).collectAsStateWithLifecycle()
                TabPage(LibraryRoute) {
                    LibraryScreen(navigator, muscles) { entry.savedStateHandle["openMuscles"] = false }
                }
            }
            composable<CoachRoute> { entry ->
                val build by entry.savedStateHandle.getStateFlow("buildPlan", false).collectAsStateWithLifecycle()
                TabPage(CoachRoute) {
                    CoachScreen(navigator, build) { entry.savedStateHandle["buildPlan"] = false }
                }
            }
            composable<SettingsRoute> { Page { SettingsScreen(navigator) } }
            composable<UpdateRoute> { Page { UpdateScreen(navigator) } }
            composable<CalendarRoute> { Page { CalendarScreen(navigator) } }
            composable<FoodRoute> { entry ->
                val section by entry.savedStateHandle.getStateFlow("trackSection", -1).collectAsStateWithLifecycle()
                TabPage(FoodRoute) {
                    FoodScreen(navigator, section) { entry.savedStateHandle["trackSection"] = -1 }
                }
            }
            composable<MethodsRoute> { Page { MethodsScreen(navigator, it.toRoute<MethodsRoute>().methodId) } }
            composable<PlanEditorRoute> {
                val r = it.toRoute<PlanEditorRoute>()
                Page { PlanEditorScreen(navigator, r.planId, r.dayId) }
            }
            composable<ExercisePickerRoute> {
                val r = it.toRoute<ExercisePickerRoute>()
                Page { ExercisePickerScreen(navigator, r.planId, r.dayId, r.replaceEntryId) }
            }
            composable<ExerciseDetailRoute> { Page { ExerciseDetailScreen(navigator, it.toRoute<ExerciseDetailRoute>().exerciseId) } }
            composable<MuscleRoute> { Page { MuscleScreen(navigator, it.toRoute<MuscleRoute>().muscleId) } }
        }
    }
    // The update screen already shows the same thing.
    UpdatePrompt(hidden = destination?.hasRoute(UpdateRoute::class) == true)
}

@Composable
private fun GfNavBar(isSelected: (Tab) -> Boolean, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    Column(modifier.fillMaxWidth().background(c.surfaceBar)) {
        Hairline()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp)) {
            for (t in tabs) {
                val on = isSelected(t)
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) { onSelect(t) }
                        .semantics(mergeDescendants = true) {
                            selected = on
                            contentDescription = t.label
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(width = 56.dp, height = 30.dp).clip(CircleShape)
                            .then(if (on) Modifier.background(c.accent.copy(alpha = .14f)) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (on) t.selectedIcon else t.icon, contentDescription = null, tint = if (on) c.accentText else c.ink, modifier = Modifier.size(24.dp))
                    }
                    Text(t.label, style = GymFitType.caption.copy(fontWeight = FontWeight.SemiBold), color = if (on) c.accentText else c.ink, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
