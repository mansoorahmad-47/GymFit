package com.gymfit.app.data.catalog

import com.gymfit.app.data.model.Exercise

/**
 * Word-based exercise search. Every word of the query has to match the exercise name, one of
 * its muscles, its equipment or its category, in any order: "incline press" finds Incline
 * Dumbbell Press, "pullup" finds Pull-Up, "curls" finds every curl and "db" means dumbbell.
 * Exercises whose name matches come first, those found only through a muscle or the
 * equipment last; within a rank the catalog order stays.
 */
object ExerciseSearch {

    private val aliases = mapOf(
        "db" to "dumbbell", "dumbell" to "dumbbell", "bb" to "barbell", "kb" to "kettlebell",
        "bw" to "bodyweight", "ez" to "ez bar", "rdl" to "romanian deadlift", "ohp" to "overhead press",
    )

    fun filter(exercises: List<Exercise>, query: String): List<Exercise> {
        if (normalize(query).isEmpty()) return exercises
        return exercises.mapNotNull { ex -> rank(ex, query)?.let { ex to it } }.sortedBy { it.second }.map { it.first }
    }

    /** 0 is the best match; null when [exercise] does not match [query]. A blank query matches everything. */
    fun rank(exercise: Exercise, query: String): Int? {
        val q = normalize(query)
        if (q.isEmpty()) return 0
        val name = normalize(exercise.name)
        val words = q.split(' ')
        val other = exercise.allMuscles.map { normalize(it.label) } +
            normalize(exercise.equipment.label) + normalize(exercise.category.label)
        if (!words.all { w -> matches(name, w) || other.any { matches(it, w) } }) return null
        return when {
            name.startsWith(q) || name.replace(" ", "").startsWith(q.replace(" ", "")) -> 0
            " $name".contains(" $q") -> 1
            words.all { matches(name, it) } -> 2
            else -> 3
        }
    }

    fun normalize(s: String): String = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun matches(field: String, word: String): Boolean {
        val joined = field.replace(" ", "")
        return forms(word).any { f -> field.contains(f) || joined.contains(f.replace(" ", "")) }
    }

    /** The word itself, its alias and its singular ("presses" → "press", "curls" → "curl"). */
    private fun forms(word: String): List<String> = buildList {
        add(word)
        aliases[word]?.let(::add)
        if (word.length > 4 && word.endsWith("es")) add(word.dropLast(2))
        if (word.length > 3 && word.endsWith("s") && !word.endsWith("ss")) add(word.dropLast(1))
    }
}
