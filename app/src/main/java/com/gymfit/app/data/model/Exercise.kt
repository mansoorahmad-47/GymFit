package com.gymfit.app.data.model

import kotlinx.serialization.Serializable

/** Immutable catalog entry, built from assets/exercises.json. */
data class Exercise(
    val id: String,
    val name: String,
    val equipment: Equipment,
    val category: Category,
    val mechanic: String,
    val level: String,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
    val pattern: String,
    val animation: String,
    val sets: Int,
    val reps: String,
    val restSec: Int,
    val description: String,
    val instructions: List<String>,
    val tips: List<String>,
    val mistakes: List<String>,
    val substituteIds: List<String>,
    /** One-based action shot from Steps. Null uses a dedicated still from the demo video. */
    val thumbnailStep: Int? = null,
    /** What the exercise emphasises within its muscles. */
    val parts: List<MusclePart> = emptyList(),
) {
    val allMuscles: List<Muscle> get() = primary + secondary

    fun partsOf(muscle: Muscle): List<MusclePart> = parts.filter { it.muscle == muscle }

    /** "Upper chest" when the exercise emphasises one part of [muscle], else "Chest". */
    fun nameOf(muscle: Muscle): String = partsOf(muscle).singleOrNull()?.fullName ?: muscle.label

    /** Like [nameOf], with all parts when there are more: "Triceps (long head, outer heads)". */
    fun detailOf(muscle: Muscle): String = partsOf(muscle).let { parts ->
        if (parts.size > 1) "${muscle.label} (${parts.joinToString { it.label.lowercase() }})" else nameOf(muscle)
    }
}

@Serializable
data class ExerciseFile(
    val version: Int = 1,
    val exercises: List<ExerciseDto> = emptyList(),
)

@Serializable
data class ExerciseDto(
    val id: String,
    val name: String,
    val equipment: String = "bodyweight",
    val category: String = "core",
    val mechanic: String = "compound",
    val level: String = "beginner",
    val primary: List<String> = emptyList(),
    val secondary: List<String> = emptyList(),
    val parts: List<String> = emptyList(),
    val pattern: String = "",
    val animation: String = "",
    val sets: Int = 3,
    val reps: String = "8-12",
    val rest: Int = 90,
    val description: String = "",
    val instructions: List<String> = emptyList(),
    val tips: List<String> = emptyList(),
    val mistakes: List<String> = emptyList(),
    val substitutes: List<String> = emptyList(),
    val thumbnailStep: Int? = null,
) {
    fun toModel() = Exercise(
        id = id,
        name = name,
        equipment = Equipment.fromId(equipment),
        category = Category.fromId(category),
        mechanic = mechanic,
        level = level,
        primary = primary.mapNotNull { Muscle.fromId(it) },
        secondary = secondary.mapNotNull { Muscle.fromId(it) },
        pattern = pattern,
        animation = animation,
        sets = sets,
        reps = reps,
        restSec = rest,
        description = description,
        instructions = instructions,
        tips = tips,
        mistakes = mistakes,
        substituteIds = substitutes,
        thumbnailStep = thumbnailStep,
        parts = parts.mapNotNull { MusclePart.fromId(it) },
    )
}
