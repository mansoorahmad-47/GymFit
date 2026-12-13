package com.gymfit.app.data.log

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Streak rules:
 * - Sunday is a rest day and never breaks a streak (a Sunday workout still counts).
 * - Weeks run Monday to Sunday. Each week allows one missed day out of Monday-Saturday,
 *   so training 5 of those 6 days keeps the streak. A second missed day in the same week ends it.
 * - Today only counts as missed once it is over.
 * The streak is the number of workout days in the current unbroken run.
 */
object Streaks {

    const val WEEKLY_TARGET = 5
    private const val ALLOWED_MISSES = 1

    data class Info(
        val current: Int,
        val best: Int,
        val thisWeek: Int,
        /** Rest days (Monday-Saturday) still allowed this week without breaking the streak: 1 or 0. */
        val skipsLeft: Int,
    )

    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun info(workouts: Set<LocalDate>, today: LocalDate): Info {
        val (current, start) = run(workouts, today)
        return Info(
            current = current,
            best = maxOf(best(workouts, today), current),
            thisWeek = workouts.count { weekStart(it) == weekStart(today) && !it.isAfter(today) },
            skipsLeft = if (start == null) ALLOWED_MISSES else ALLOWED_MISSES - missesThisWeek(workouts, today, start),
        )
    }

    /** Workout days in the run that is still alive today. */
    fun current(workouts: Set<LocalDate>, today: LocalDate): Int = run(workouts, today).first

    /** (workout days in the live run, its first workout date). */
    private fun run(workouts: Set<LocalDate>, today: LocalDate): Pair<Int, LocalDate?> {
        val first = workouts.minOrNull() ?: return 0 to null
        var count = 0
        var start: LocalDate? = null
        var week = weekStart(today)
        var misses = 0
        var d = if (today in workouts) today else today.minusDays(1)
        while (!d.isBefore(first)) {
            val w = weekStart(d)
            if (w != week) {
                week = w
                misses = 0
            }
            when {
                d in workouts -> {
                    count++
                    start = d
                }
                d.dayOfWeek == DayOfWeek.SUNDAY -> Unit
                ++misses > ALLOWED_MISSES -> break
            }
            d = d.minusDays(1)
        }
        return count to start
    }

    /** Longest run ever, by the same rules. */
    fun best(workouts: Set<LocalDate>, today: LocalDate): Int {
        val first = workouts.minOrNull() ?: return 0
        var best = 0
        var run = 0
        var week = weekStart(first)
        var misses = 0
        var d = first
        while (!d.isAfter(today)) {
            val w = weekStart(d)
            if (w != week) {
                week = w
                misses = 0
            }
            when {
                d in workouts -> run++
                d.dayOfWeek == DayOfWeek.SUNDAY || d == today -> Unit
                ++misses > ALLOWED_MISSES -> run = 0
            }
            best = maxOf(best, run)
            d = d.plusDays(1)
        }
        return best
    }

    /** Missed Monday-Saturday days this week, before today and not before [from]. */
    fun missesThisWeek(workouts: Set<LocalDate>, today: LocalDate, from: LocalDate = weekStart(today)): Int {
        var d = maxOf(weekStart(today), from)
        var misses = 0
        while (d.isBefore(today)) {
            if (d !in workouts && d.dayOfWeek != DayOfWeek.SUNDAY) misses++
            d = d.plusDays(1)
        }
        return misses
    }
}
