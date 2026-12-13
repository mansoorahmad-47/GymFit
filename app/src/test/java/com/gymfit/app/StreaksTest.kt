package com.gymfit.app

import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.log.Streaks
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Streak rules (Sunday off, 5 of Monday-Saturday per week) and done marks. */
class StreaksTest {

    private val mon = LocalDate.of(2026, 12, 7)

    private fun days(vararg offsets: Long) = offsets.map { mon.plusDays(it) }.toSet()

    @Test
    fun theTestWeekStartsOnMonday() {
        assertEquals(DayOfWeek.MONDAY, mon.dayOfWeek)
    }

    @Test
    fun sundayNeverBreaksTheStreak() {
        // Mon-Sat trained, Sunday off, today is next Monday and not trained yet.
        val w = days(0, 1, 2, 3, 4, 5)
        assertEquals(6, Streaks.current(w, mon.plusDays(7)))
        // Training next Monday continues it.
        assertEquals(7, Streaks.current(w + mon.plusDays(7), mon.plusDays(7)))
    }

    @Test
    fun fiveDaysAWeekKeepTheStreak() {
        // Week 1: rest Wednesday. Week 2: rest Friday. Both weeks have 5 workouts.
        val w = days(0, 1, 3, 4, 5, 7, 8, 9, 10, 12)
        assertEquals(10, Streaks.current(w, mon.plusDays(12)))
    }

    @Test
    fun aSecondRestDayInTheSameWeekBreaksIt() {
        // Rest Tuesday and Wednesday: only Thursday onwards counts.
        val w = days(0, 3, 4, 5)
        assertEquals(3, Streaks.current(w, mon.plusDays(5)))
        // Two missed days before today, nothing since: streak is over.
        assertEquals(0, Streaks.current(days(0), mon.plusDays(3)))
    }

    @Test
    fun todayDoesNotCountAsMissedUntilItIsOver() {
        val w = days(0, 1)
        assertEquals(2, Streaks.current(w, mon.plusDays(2)))
        assertEquals(1, Streaks.info(w, mon.plusDays(2)).skipsLeft)
    }

    @Test
    fun restDaysLeftThisWeek() {
        val w = days(0, 2) // missed Tuesday
        val info = Streaks.info(w, mon.plusDays(3))
        assertEquals(2, info.current)
        assertEquals(0, info.skipsLeft)
        assertEquals(2, info.thisWeek)
    }

    @Test
    fun startingMidWeekDoesNotCountEarlierDaysAsMissed() {
        val w = days(3) // first ever workout on Thursday
        val info = Streaks.info(w, mon.plusDays(3))
        assertEquals(1, info.current)
        assertEquals(1, info.skipsLeft)
    }

    @Test
    fun bestStreakIsRemembered() {
        val w = days(0, 1, 2, 3, 4, 5, 14)
        val info = Streaks.info(w, mon.plusDays(14))
        assertEquals(1, info.current)
        assertEquals(6, info.best)
    }

    @Test
    fun aDayIsCompleteWhenEveryExerciseIsDone() {
        val day = PlanDay(name = "Legs A", exercises = listOf(
            PlanExercise(exerciseId = "bodyweight_squat"), PlanExercise(exerciseId = "wall_sit"),
        ))
        val (a, b) = day.exercises.map { it.id }
        var log = LogState().withDone("plan", day, mon) { it + a }
        assertFalse(log.dayLog(mon, "plan", day.id)!!.completed)
        assertTrue(mon in log.partialDates)
        assertTrue(log.workoutDates.isEmpty())

        log = log.withDone("plan", day, mon) { it + b }
        assertTrue(log.dayLog(mon, "plan", day.id)!!.completed)
        assertEquals(setOf(mon), log.workoutDates)

        log = log.withDone("plan", day, mon) { it - a }
        assertFalse(log.dayLog(mon, "plan", day.id)!!.completed)
        log = log.withDone("plan", day, mon) { emptySet() }
        assertEquals(null, log.dayLog(mon, "plan", day.id))
    }

    @Test
    fun calendarMarksCountAsWorkouts() {
        var log = LogState().withManual(mon, true)
        assertEquals(setOf(mon), log.workoutDates)
        log = log.withManual(mon, false)
        assertTrue(log.workoutDates.isEmpty())
    }
}
