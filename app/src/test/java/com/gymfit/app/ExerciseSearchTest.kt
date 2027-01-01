package com.gymfit.app

import com.gymfit.app.core.AppJson
import com.gymfit.app.data.catalog.ExerciseSearch
import com.gymfit.app.data.model.ExerciseFile
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MusclePart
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
    fun partsOfAMuscleAreFound() {
        val upper = ExerciseSearch.filter(all, "upper chest")
        assertTrue("incline_dumbbell_press" in upper.map { it.id })
        assertTrue(upper.map { it.id }.toString(), upper.all { MusclePart.CHEST_UPPER in it.parts })
        assertTrue(ids("dumbbell upper chest").let { "incline_dumbbell_press" in it && "incline_barbell_bench_press" !in it })
        assertTrue("overhead_cable_tricep_extension" in ids("long head"))
        assertTrue(ExerciseSearch.filter(all, "triceps long head").all { MusclePart.TRICEPS_LONG in it.parts })
        assertTrue("push_up" in ids("push up chest"))
        // Words of different muscles are not mixed.
        assertTrue(ExerciseSearch.filter(all, "lower back").all { Muscle.LOWER_BACK in it.allMuscles })
    }

    /** "traps" has to start with shrugs, not with the presses that use them a little. */
    @Test
    fun exercisesForAMuscleComeBeforeThoseWhereItHelps() {
        for (muscle in Muscle.entries) {
            val found = ExerciseSearch.filter(all, muscle.label).filterNot { ExerciseSearch.normalize(muscle.label).split(' ').all { w -> w in ExerciseSearch.normalize(it.name) } }
            val firstHelper = found.indexOfFirst { muscle !in it.primary }.let { if (it < 0) found.size else it }
            val late = found.drop(firstHelper).filter { muscle in it.primary }.map { it.id }
            assertTrue("$muscle: $late come after exercises where it only helps", late.isEmpty())
        }
        assertTrue(ids("lats").let { "plate_front_raise" !in it && "dumbbell_lateral_raise" !in it })
    }

    @Test
    fun namesSayWhichPartIsTrained() {
        fun ex(id: String) = all.first { it.id == id }
        assertEquals("Upper chest", ex("incline_dumbbell_press").nameOf(Muscle.CHEST))
        assertEquals("Triceps outer heads", ex("incline_dumbbell_press").nameOf(Muscle.TRICEPS))
        assertEquals("Biceps", ex("pull_up").nameOf(Muscle.BICEPS))
        assertEquals(listOf("Upper traps"), ex("dumbbell_shrug").mainNames)
        assertEquals(listOf("Middle traps", "Forearms"), ex("dumbbell_shrug").helpingNames)
        assertEquals(listOf("Quads"), ex("leg_extension").mainNames)
        // The exercise page names exactly what the body map colours, the rest of the main muscle included.
        assertEquals(listOf("Upper chest"), ex("incline_dumbbell_press").mainNames)
        assertTrue("Middle chest" in ex("incline_dumbbell_press").helpingNames)
    }

    @Test
    fun nonsenseFindsNothing() {
        assertTrue(ids("xyzzy").isEmpty())
        assertTrue(ids("curl xyzzy").isEmpty())
    }
}
