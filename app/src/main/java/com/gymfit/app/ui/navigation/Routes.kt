package com.gymfit.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object PlansRoute
@Serializable data object LibraryRoute
@Serializable data object CoachRoute
@Serializable data object SettingsRoute
@Serializable data object UpdateRoute
@Serializable data object CalendarRoute
@Serializable data object FoodRoute

/** Pick a training method; [methodId] pre-opens the create dialog for that method. */
@Serializable data class MethodsRoute(val methodId: String? = null)

@Serializable data class PlanEditorRoute(val planId: String, val dayId: String? = null)

/** Add exercises to a day, or replace [replaceEntryId] when set. */
@Serializable data class ExercisePickerRoute(val planId: String, val dayId: String, val replaceEntryId: String? = null)

@Serializable data class ExerciseDetailRoute(val exerciseId: String)

@Serializable data class MuscleRoute(val muscleId: String)
