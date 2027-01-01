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
    /** The parts of its [primary] muscles the exercise is mainly for. */
    val parts: List<MusclePart> = emptyList(),
    /** The parts that help: of its [secondary] muscles, and the rest of a primary muscle as far as it works too. */
    val helpingParts: List<MusclePart> = emptyList(),
) {
    val allMuscles: List<Muscle> get() = primary + secondary

    /** The parts of [muscle] it is for, or that help when [muscle] is a secondary one. */
    fun partsOf(muscle: Muscle): List<MusclePart> = (if (muscle in primary) parts else helpingParts).filter { it.muscle == muscle }

    /** "Upper chest" when the exercise works one part of [muscle] the most, else "Chest". */
    fun nameOf(muscle: Muscle): String = partsOf(muscle).singleOrNull()?.fullName ?: muscle.label

    /** What the exercise is mainly for, as exact as known: "Upper chest" or "Triceps (long head, outer heads)". */
    val mainNames: List<String> get() = primary.map { detail(it, parts) }

    /** What helps: first the rest of the main muscles, then the secondary ones. */
    val helpingNames: List<String>
        get() = primary.filter { m -> helpingParts.any { it.muscle == m } }.map { detail(it, helpingParts) } +
            secondary.map { detail(it, helpingParts) }

    private fun detail(muscle: Muscle, among: List<MusclePart>): String {
        val worked = among.filter { it.muscle == muscle }
        return when {
            worked.size == 1 -> worked.single().fullName
            worked.isEmpty() || worked.containsAll(MusclePart.wholeOf(muscle)) -> muscle.label
            else -> "${muscle.label} (${worked.joinToString { it.label.lowercase() }})"
        }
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
    val helping: List<String> = emptyList(),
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
        helpingParts = helping.mapNotNull { MusclePart.fromId(it) },
    )
}
