package com.gymfit.app

import com.gymfit.app.core.AppJson
import com.gymfit.app.data.catalog.ExerciseSearch
import com.gymfit.app.data.model.ExerciseFile
import com.gymfit.app.data.model.Muscle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Exercise search over the bundled catalog. */
class ExerciseSearchTest {

    private val all by lazy {
        AppJson.decodeFromString(ExerciseFile.serializer(), File("src/main/assets/exercises.json").readText()).exercises.map { it.toModel() }
    }

    private fun ids(query: String) = ExerciseSearch.filter(all, query).map { it.id }

    @Test
    fun blankQueryKeepsEverythingInOrder() {
        assertEquals(all.map { it.id }, ids(""))
        assertEquals(all.map { it.id }, ids("  -  "))
    }

    @Test
    fun wordsMatchInAnyOrderAndAcrossHyphens() {
        assertTrue("incline_dumbbell_press" in ids("incline press"))
        assertTrue("incline_dumbbell_press" in ids("press incline"))
        assertTrue("pull_up" in ids("pullup"))
        assertTrue("pull_up" in ids("pull up"))
        assertTrue("one_arm_dumbbell_row" in ids("db row"))
        assertTrue(ids("curls").containsAll(listOf("barbell_curl", "hammer_curl")))
    }

    @Test
    fun nameMatchesComeBeforeMuscleMatches() {
        val found = ExerciseSearch.filter(all, "bench press")
        assertTrue(found.take(6).all { it.name.contains("Bench Press") })
        val chest = ExerciseSearch.filter(all, "chest")
        val firstByMuscle = chest.indexOfFirst { !it.name.contains("Chest", ignoreCase = true) }
        val lastByName = chest.indexOfLast { it.name.contains("Chest", ignoreCase = true) }
        assertTrue("name matches should come first", firstByMuscle == -1 || lastByName < firstByMuscle)
    }

    @Test
    fun muscleSearchOnlyFindsThatMuscle() {
        val found = ExerciseSearch.filter(all, "biceps")
        assertTrue(found.isNotEmpty())
        assertTrue(found.all { Muscle.BICEPS in it.allMuscles || it.name.contains("Biceps", ignoreCase = true) })
    }

    @Test
    fun nonsenseFindsNothing() {
        assertTrue(ids("xyzzy").isEmpty())
        assertTrue(ids("curl xyzzy").isEmpty())
    }
}
