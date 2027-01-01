package com.gymfit.app.data.catalog

import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.model.MusclePart

/**
 * Word-based exercise search. Every word of the query has to match the exercise name, one of
 * its muscles or their parts, its equipment or its category, in any order: "incline press" finds Incline
 * Dumbbell Press, "pullup" finds Pull-Up, "curls" finds every curl and "db" means dumbbell.
 * Exercises whose name matches come first, those found only through a muscle or the
 * equipment last; within a rank the catalog order stays.
 */
object ExerciseSearch {

    private val aliases = mapOf(
        "db" to "dumbbell", "dumbell" to "dumbbell", "bb" to "barbell", "kb" to "kettlebell",
        "bw" to "bodyweight", "ez" to "ez bar", "rdl" to "romanian deadlift", "ohp" to "overhead press",
    )

    private val partNames = MusclePart.entries.associateWith { normalize(it.fullName).split(' ') }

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
        // "upper chest" means that part: not a chest-supported row for the upper back.
        val meant = partNames.filterValues { words.containsAll(it) }.keys
        if (meant.isNotEmpty() && exercise.parts.none { it in meant } && !words.all { matches(name, it) }) return null
        val other = exercise.allMuscles.map { normalize(it.label) } + partsIn(exercise, words) +
            normalize(exercise.equipment.label) + normalize(exercise.category.label)
        if (!words.all { w -> matches(name, w) || other.any { matches(it, w) } }) return null
        return when {
            name.startsWith(q) || name.replace(" ", "").startsWith(q.replace(" ", "")) -> 0
            " $name".contains(" $q") -> 1
            words.all { matches(name, it) } -> 2
            else -> 3
        }
    }

    /**
     * The parts of its muscles the query means, as in "upper chest dumbbell" or "long head". Single words don't count
     * across parts: "lower back" must not find an exercise for the lower chest and the upper back.
     */
    private fun partsIn(exercise: Exercise, words: List<String>): List<String> = exercise.parts.map { normalize(it.fullName) }
        .filter { part -> words.all { matches(part, it) } || part.split(' ').all { p -> words.any { matches(p, it) } } }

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
