package com.gymfit.app.data.catalog

import android.content.Context
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.model.Category
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.model.ExerciseFile
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MusclePart

/** A suggested replacement with a human readable reason ("Same movement · Dumbbell"). */
data class Substitute(val exercise: Exercise, val score: Int, val reason: String)

/**
 * The built-in exercise database (assets/exercises.json): lookup, search and
 * "what can replace this exercise" suggestions.
 */
class ExerciseCatalog(private val context: Context) {

    val all: List<Exercise> by lazy {
        val text = context.assets.open("exercises.json").bufferedReader().use { it.readText() }
        AppJson.decodeFromString(ExerciseFile.serializer(), text).exercises.map { it.toModel() }
    }

    private val byId: Map<String, Exercise> by lazy { all.associateBy { it.id } }
    private val byName: Map<String, Exercise> by lazy { all.associateBy { normalize(it.name) } }

    fun get(id: String?): Exercise? = id?.let { byId[it] }

    /** Resolves an id or a loosely written name (used for AI output). */
    fun resolve(idOrName: String?): Exercise? {
        if (idOrName.isNullOrBlank()) return null
        byId[idOrName.trim()]?.let { return it }
        val n = normalize(idOrName)
        byId[n.replace(' ', '_')]?.let { return it }
        byName[n]?.let { return it }
        return all.firstOrNull { normalize(it.name).contains(n) || n.contains(normalize(it.name)) }
    }

    /** Exercises that train [muscle], or emphasise its [part]: primary movers first, then the ones that hit it secondarily. */
    fun forMuscle(muscle: Muscle, part: MusclePart? = null): Pair<List<Exercise>, List<Exercise>> {
        val offered = if (part == null) all else all.filter { part in it.parts }
        val primary = offered.filter { muscle in it.primary }
        val secondary = offered.filter { muscle !in it.primary && muscle in it.secondary }
        return primary to secondary
    }

    fun search(
        query: String = "",
        muscles: Set<Muscle> = emptySet(),
        equipment: Set<Equipment> = emptySet(),
        categories: Set<Category> = emptySet(),
        primaryOnly: Boolean = true,
    ): List<Exercise> {
        val filtered = all.filter { ex ->
            (muscles.isEmpty() || (if (primaryOnly) ex.primary else ex.allMuscles).any { it in muscles }) &&
                (equipment.isEmpty() || ex.equipment in equipment) &&
                (categories.isEmpty() || ex.category in categories)
        }
        return ExerciseSearch.filter(filtered, query)
    }

    /**
     * Ranked replacements: the curated list from exercises.json first, then any
     * exercise with the same movement pattern or the same primary muscles.
     */
    fun substitutes(exercise: Exercise, limit: Int = 8): List<Substitute> {
        val curated = exercise.substituteIds.mapIndexedNotNull { i, id ->
            byId[id]?.let { Substitute(it, 1000 - i, reasonFor(exercise, it)) }
        }
        val curatedIds = curated.map { it.exercise.id }.toSet() + exercise.id
        val computed = all.asSequence()
            .filter { it.id !in curatedIds }
            .map { candidate -> candidate to score(exercise, candidate) }
            .filter { it.second >= 30 }
            .sortedByDescending { it.second }
            .map { (c, s) -> Substitute(c, s, reasonFor(exercise, c)) }
            .toList()
        return (curated + computed).take(limit)
    }

    private fun score(a: Exercise, b: Exercise): Int {
        var s = 0
        if (a.pattern.isNotEmpty() && a.pattern == b.pattern) s += 40
        s += 15 * a.primary.count { it in b.primary }
        s += 4 * a.primary.count { it in b.secondary }
        s += 2 * a.secondary.count { it in b.secondary || it in b.primary }
        if (a.category == b.category) s += 5
        if (a.mechanic == b.mechanic) s += 3
        // Must share at least a primary muscle to be a sensible replacement.
        if (a.primary.none { it in b.primary }) s -= 25
        return s
    }

    private fun reasonFor(original: Exercise, candidate: Exercise): String {
        val parts = mutableListOf<String>()
        if (original.pattern.isNotEmpty() && original.pattern == candidate.pattern) parts += "Same movement"
        val shared = original.primary.filter { it in candidate.primary }
        if (shared.isNotEmpty() && parts.isEmpty()) parts += "Hits " + shared.joinToString(" & ") { it.label }
        parts += candidate.equipment.label
        return parts.joinToString(" · ")
    }

    private fun normalize(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
}
