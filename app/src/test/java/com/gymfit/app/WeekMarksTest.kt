package com.gymfit.app

import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.log.WeekMarks
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Done marks last from Monday to Sunday, and Home offers the split after the last finished one. */
class WeekMarksTest {

    private val mon = LocalDate.of(2026, 12, 21)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val sun = mon.plusDays(6)
    private val nextMon = mon.plusDays(7)

    private fun day(name: String, exercises: Int = 3) =
        PlanDay(id = name, name = name, exercises = List(exercises) { PlanExercise(id = "$name$it", exerciseId = "x$it") })

    private val push = day("push")
    private val pull = day("pull")
    private val legs = day("legs")
    private val plan = Plan(id = "p", name = "PPL", methodId = "ppl", days = listOf(push, pull, legs))
    private val all = push.exercises.map { it.id }.toSet()

    private fun LogState.finish(day: PlanDay, date: LocalDate) = withRoundDone("p", day, date)
    private fun LogState.tick(n: Int, date: LocalDate, again: Boolean = false) = withToggled("p", push, "push$n", date, again)
    private fun LogState.push(date: LocalDate) = week("p", push, date)

    @Test
    fun aFinishedDayStaysTickedUntilSunday() {
        val log = LogState().finish(push, mon)
        for (d in listOf(mon, tue, sun)) assertEquals(WeekMarks(all, mon), log.push(d))
        assertEquals(WeekMarks(), log.push(nextMon))
        assertEquals(WeekMarks(), log.week("p", pull, tue))
    }

    @Test
    fun ticksCarryOverToTheNextDayAndTheWorkoutCountsWhenItIsFinished() {
        val half = LogState().tick(0, mon).tick(1, mon)
        assertEquals(WeekMarks(setOf("push0", "push1"), inProgress = true), half.push(tue))
        val done = half.tick(2, tue)
        assertEquals(WeekMarks(all, tue), done.push(wed))
        assertEquals(setOf(tue), done.workoutDates)
        assertEquals(setOf(mon), done.partialDates)
        assertEquals(setOf("push2"), done.trainedOnDate(done.dayLog(tue, "p", "push")!!))
    }

    @Test
    fun undoingATickLaterRemovesItFromEveryDayOfTheRound() {
        val log = LogState().tick(0, mon).tick(1, mon).tick(2, tue).tick(0, wed)
        assertEquals(WeekMarks(setOf("push1", "push2"), inProgress = true), log.push(wed))
        assertTrue(log.workoutDates.isEmpty())
        // Ticking it again for the day it was finished on keeps the workout there.
        assertEquals(tue, log.tick(0, tue).push(wed).finishedOn)
    }

    @Test
    fun aFinishedWorkoutCanMoveToAnotherDay() {
        val moved = LogState().tick(0, mon).finish(push, wed).finish(push, tue)
        assertEquals(tue, moved.push(thu).finishedOn)
        assertEquals(setOf(tue), moved.workoutDates)
        assertEquals(setOf(thu), moved.finish(push, thu).workoutDates)
        // Earlier than the first ticks: they belong to the workout now.
        val monday = LogState().tick(0, tue).finish(push, mon)
        assertEquals(WeekMarks(all, mon), monday.push(wed))
    }

    @Test
    fun trainingADayTwiceInAWeekStartsANewRound() {
        val first = LogState().finish(push, mon)
        val again = first.tick(0, thu, again = true)
        assertEquals(WeekMarks(setOf("push0"), mon, inProgress = true), again.push(thu))
        val twice = again.tick(1, thu).tick(2, thu)
        assertEquals(WeekMarks(all, thu), twice.push(thu))
        assertEquals(setOf(mon, thu), twice.workoutDates)
        assertEquals(setOf(mon, wed), first.withRoundDone("p", push, wed, again = true).workoutDates)
        // Clearing the second round leaves the first.
        assertEquals(WeekMarks(all, mon), again.withoutRound("p", "push", thu).push(thu))
    }

    @Test
    fun exercisesAddedToAFinishedDayDoNotUntickIt() {
        val log = LogState().finish(push, mon)
        val longer = push.copy(exercises = push.exercises + listOf(PlanExercise("n1", "a"), PlanExercise("n2", "b")))
        assertTrue(log.week("p", longer, tue).finished)
        val more = log.withToggled("p", longer, "n1", wed)
        assertEquals(WeekMarks(all + "n1", mon), more.week("p", longer, wed))
        assertEquals(setOf(mon), more.workoutDates)
    }

    @Test
    fun removingTheLastOpenExerciseFinishesTheDay() {
        val log = LogState().tick(0, mon).tick(1, mon)
        assertEquals(mon, log.week("p", push.copy(exercises = push.exercises.take(2)), tue).finishedOn)
    }

    @Test
    fun homeShowsTheDayAfterTheLastFinishedOne() {
        var log = LogState()
        assertEquals(push, log.nextDay(plan, mon))
        log = log.finish(push, mon)
        assertEquals(pull, log.nextDay(plan, mon))
        assertEquals(pull, log.nextDay(plan, wed))
        // Skipping ahead continues from there, then comes back to what is still open.
        val skipped = log.finish(legs, tue)
        assertEquals(pull, skipped.nextDay(plan, wed))
        // Everything done: the next one in turn, even though it is ticked.
        assertEquals(push, log.finish(pull, tue).finish(legs, wed).nextDay(plan, thu))
        // Logged later but done earlier: the latest date counts.
        assertEquals(legs, LogState().finish(pull, tue).finish(push, mon).nextDay(plan, wed))
        // A new week starts over.
        assertEquals(push, log.nextDay(plan, nextMon))
    }

    @Test
    fun homeShowsAStartedDayUntilItIsFinished() {
        val log = LogState().finish(push, mon).withToggled("p", legs, "legs0", tue)
        assertEquals(legs, log.nextDay(plan, wed))
    }

    @Test
    fun homeSkipsDaysWithoutExercises() {
        val rest = day("rest", exercises = 0)
        val withRest = plan.copy(days = listOf(push, rest, legs))
        assertEquals(legs, LogState().finish(push, mon).nextDay(withRest, tue))
        assertEquals(rest, LogState().nextDay(plan.copy(days = listOf(rest)), tue))
        assertNull(LogState().nextDay(plan.copy(days = emptyList()), tue))
    }

    @Test
    fun calendarTicksOnlyChangeTheirOwnDate() {
        val today = LogState().tick(0, wed)
        val log = today.withDone("p", push, mon) { all }
        assertEquals(WeekMarks(setOf("push0"), mon, inProgress = true), log.push(wed))
        assertEquals(today, log.withDone("p", push, mon) { emptySet() })
        assertFalse(log.workoutDates.contains(wed))
    }
}
