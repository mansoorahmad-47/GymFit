package com.gymfit.app

import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.data.plans.withoutRepeats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PlanRepeatsTest {

    private fun day(vararg ids: String) = PlanDay(name = "Push A", exercises = ids.map { PlanExercise(exerciseId = it) })

    @Test
    fun repeatedExerciseOnADayIsDropped() {
        // Two exercises swapped for the same one used to leave it on the day twice.
        val plan = Plan(name = "PPL", methodId = "ppl", days = listOf(day("pec_deck", "push_up", "pec_deck", "dip")))
        val fixed = plan.withoutRepeats()
        assertEquals(listOf("pec_deck", "push_up", "dip"), fixed.days[0].exercises.map { it.exerciseId })
        // The first one is kept, with its own sets and reps.
        assertEquals(plan.days[0].exercises[0].id, fixed.days[0].exercises[0].id)
    }

    @Test
    fun sameExerciseOnDifferentDaysIsFine() {
        val plan = Plan(name = "PPL", methodId = "ppl", days = listOf(day("squat", "leg_press"), day("squat", "lunge")))
        assertSame(plan, plan.withoutRepeats())
    }
}
