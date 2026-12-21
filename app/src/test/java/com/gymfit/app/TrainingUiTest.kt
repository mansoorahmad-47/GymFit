package com.gymfit.app

import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.ui.home.focusSummary
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.ui.coach.firstExerciseMention
import com.gymfit.app.ui.plans.resumeIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrainingUiTest {
    private val day = PlanDay(name = "Push A", exercises = listOf(
        PlanExercise(id = "1", exerciseId = "press"),
        PlanExercise(id = "2", exerciseId = "fly"),
        PlanExercise(id = "3", exerciseId = "dip"),
    ))

    @Test
    fun focusDistinguishesLegDaysFromFullBodyWorkouts() {
        assertEquals("Legs · Core", focusSummary(WorkoutMethods.LEGS.map { it.id }))
        assertEquals("Whole body", focusSummary(WorkoutMethods.FULL.map { it.id }))
        assertEquals("Chest · Shoulders · Triceps", focusSummary(WorkoutMethods.PUSH.map { it.id }))
        assertEquals("Any muscles", focusSummary(listOf("unknown")))
    }

    @Test
    fun resumeUsesFirstUnfinishedEntryEvenAfterReordering() {
        assertEquals(1, day.resumeIndex(setOf("1", "3", "deleted")))
        assertEquals(0, day.copy(exercises = day.exercises.reversed()).resumeIndex(setOf("1", "2")))
        assertEquals(2, day.resumeIndex(setOf("1", "2")))
    }

    @Test
    fun completedAndEmptyWorkoutsOpenAtTheStart() {
        assertEquals(0, day.resumeIndex(setOf("1", "2", "3")))
        assertEquals(0, day.copy(exercises = emptyList()).resumeIndex(emptySet()))
        assertEquals(0, day.resumeIndex(emptySet()))
    }

    @Test
    fun guideLinkUsesTheFirstFullExerciseName() {
        val names = listOf("Bench Press", "Push-Up", "Barbell Bench Press", "Barbell Bench Press Machine")
        assertEquals("Barbell Bench Press Machine",
            firstExerciseMention("Try **barbell bench press machine**, then Push-Up.", names))
        assertEquals("Push-Up", firstExerciseMention("Push-Up then Bench Press", names))
        assertNull(firstExerciseMention("Both bench presses increase the load.", names))
        assertNull(firstExerciseMention("Try a new split.", names))
    }
}
