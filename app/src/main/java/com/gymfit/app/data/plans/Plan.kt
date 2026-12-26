package com.gymfit.app.data.plans

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Serializable
data class PlanExercise(
    val id: String = newId(),
    val exerciseId: String,
    val sets: Int = 3,
    val reps: String = "8-12",
    val restSec: Int = 90,
    val note: String = "",
)

@Serializable
data class PlanDay(
    val id: String = newId(),
    val name: String,
    /** Muscle ids this day targets; used to filter the exercise picker. Empty = everything. */
    val focus: List<String> = emptyList(),
    val exercises: List<PlanExercise> = emptyList(),
)

@Serializable
data class Plan(
    val id: String = newId(),
    val name: String,
    val methodId: String,
    val days: List<PlanDay>,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** "manual" or "ai". */
    val source: String = "manual",
    val notes: String = "",
)

@Serializable
data class PlansState(
    val plans: List<Plan> = emptyList(),
    val activePlanId: String? = null,
    /** The file was damaged and started again empty; the copy in Google Drive can fill it. */
    val lost: Boolean = false,
) {
    /** The active plan, else the most recently changed one. */
    val current: Plan? get() = plans.firstOrNull { it.id == activePlanId } ?: plans.maxByOrNull { it.updatedAt }
}
