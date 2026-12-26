package com.gymfit.app.data.log

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/**
 * What was done on one date for one plan day. [done] holds PlanExercise ids.
 * [manual] marks a workout logged from the calendar without ticking exercises.
 */
@Serializable
data class DayLog(
    val date: String,
    val planId: String = "",
    val dayId: String = "",
    val dayName: String = "",
    val done: List<String> = emptyList(),
    val total: Int = 0,
    val completed: Boolean = false,
    val manual: Boolean = false,
) {
    val localDate: LocalDate get() = LocalDate.parse(date)
    val counts: Boolean get() = completed || manual
}

/**
 * How a plan day stands in one Monday-Sunday week. Marks last the whole week. Training the same
 * day again in that week starts a new round, and [done] is about the latest one.
 */
data class WeekMarks(
    val done: Set<String> = emptySet(),
    /** Last date the day was finished this week. */
    val finishedOn: LocalDate? = null,
    /** The latest round has some exercises done, but not all. */
    val inProgress: Boolean = false,
) {
    val finished: Boolean get() = finishedOn != null && !inProgress
}

@Serializable
data class LogState(
    val days: List<DayLog> = emptyList(),
    /** The file was damaged and started again empty; the copy in Google Drive can fill it. */
    val lost: Boolean = false,
) {

    fun on(date: LocalDate): List<DayLog> = date.toString().let { d -> days.filter { it.date == d } }

    fun dayLog(date: LocalDate, planId: String, dayId: String): DayLog? =
        date.toString().let { d -> days.firstOrNull { it.date == d && it.planId == planId && it.dayId == dayId } }

    /** Dates that count as workouts: a plan day finished, or a day marked on the calendar. */
    val workoutDates: Set<LocalDate> get() = days.filter { it.counts }.map { it.localDate }.toSet()

    /** Dates with some exercises done but no finished day. */
    val partialDates: Set<LocalDate> get() = days.filter { !it.counts && it.done.isNotEmpty() }.map { it.localDate }.toSet() - workoutDates

    private fun inWeek(date: LocalDate): List<DayLog> {
        val monday = Streaks.weekStart(date)
        val week = monday.toString()..monday.plusDays(6).toString()
        return days.filter { it.date in week }
    }

    /** The latest round of a plan day in the week of [date]: its logs since the finished round before it, oldest first. */
    private fun round(planId: String, dayId: String, date: LocalDate): List<DayLog> {
        val logs = inWeek(date).filter { it.planId == planId && it.dayId == dayId }.sortedBy { it.date }
        return logs.drop(logs.dropLast(1).indexOfLast { it.completed } + 1)
    }

    /** Where [day] stands in the week of [date]. */
    fun week(planId: String, day: PlanDay, date: LocalDate): WeekMarks {
        val round = round(planId, day.id, date)
        val last = round.lastOrNull() ?: return WeekMarks()
        val done = round.flatMap { it.done }.toSet()
        // All ticks can also be there because an unfinished exercise was removed from the plan.
        if (last.completed || done.containsAll(day.exercises.map { it.id })) return WeekMarks(done, last.localDate)
        val before = inWeek(date).filter { it.planId == planId && it.dayId == day.id && it.completed }.maxOfOrNull { it.date }
        return WeekMarks(done, before?.let(LocalDate::parse), inProgress = true)
    }

    /** The exercises of [log] done on its own date, without the ticks carried over from earlier in its round. */
    fun trainedOnDate(log: DayLog): Set<String> {
        val before = inWeek(log.localDate).filter { it.planId == log.planId && it.dayId == log.dayId && it.date < log.date }
            .sortedBy { it.date }.takeLastWhile { !it.completed }
        return log.done.toSet() - before.flatMap { it.done }.toSet()
    }

    /**
     * The day of [plan] to train next: the one in progress, else the first day after the last finished
     * one that is not done yet this week (after the last day comes the first). Once every day is done,
     * it is the day after the last finished one. A new week starts at the first day.
     */
    fun nextDay(plan: Plan, today: LocalDate): PlanDay? {
        val trainable = plan.days.filter { it.exercises.isNotEmpty() }
        val last = inWeek(today).filter { l -> l.planId == plan.id && trainable.any { it.id == l.dayId } }
            .sortedBy { it.date }.lastOrNull() ?: return trainable.firstOrNull() ?: plan.days.firstOrNull()
        val i = trainable.indexOfFirst { it.id == last.dayId }
        if (week(plan.id, trainable[i], today).inProgress) return trainable[i]
        val following = trainable.drop(i + 1) + trainable.take(i + 1)
        return following.firstOrNull { week(plan.id, it, today).finishedOn == null } ?: following.first()
    }

    /** Applies [change] to the exercises done on [day] on [date]; the day is complete when all of them are done. */
    fun withDone(planId: String, day: PlanDay, date: LocalDate, change: (Set<String>) -> Set<String>): LogState {
        val old = dayLog(date, planId, day.id)
        val ids = day.exercises.map { it.id }
        val done = change(old?.done.orEmpty().toSet())
        val log = DayLog(
            date = date.toString(), planId = planId, dayId = day.id, dayName = day.name,
            done = ids.filter { it in done },
            total = ids.size,
            // A finished day stays finished when exercises are added to the plan afterwards.
            completed = ids.isNotEmpty() && (done.containsAll(ids) || (old?.completed == true && done.containsAll(old.done))),
        )
        val others = days.filterNot { it === old }
        return copy(days = if (log.done.isEmpty()) others else others + log)
    }

    /**
     * Ticks [entryId] on or off for the week of [date]. A new tick is logged on [date], together with the
     * round's earlier ones; on a finished day it joins that day. [again] starts a new round.
     */
    fun withToggled(planId: String, day: PlanDay, entryId: String, date: LocalDate, again: Boolean = false): LogState {
        val round = if (again) emptyList() else round(planId, day.id, date)
        val marks = round.flatMap { it.done }.toSet()
        if (entryId in marks) return copy(days = days.mapNotNull { log ->
            if (log !in round || entryId !in log.done) log
            else log.copy(done = log.done - entryId, completed = false).takeIf { it.done.isNotEmpty() }
        })
        return withDone(planId, day, round.lastOrNull()?.takeIf { it.completed }?.localDate ?: date) { it + marks + entryId }
    }

    /** Finishes this week's round of [day] on [date], or moves it there if it was finished on another date. */
    fun withRoundDone(planId: String, day: PlanDay, date: LocalDate, again: Boolean = false): LogState {
        val round = if (again) emptyList() else round(planId, day.id, date)
        val replaced = round.filter { it.completed || it.date > date.toString() }.toSet()
        return copy(days = days - replaced).withDone(planId, day, date) { day.exercises.map { e -> e.id }.toSet() }
    }

    /** Clears this week's latest round of a plan day. */
    fun withoutRound(planId: String, dayId: String, date: LocalDate): LogState =
        copy(days = days - round(planId, dayId, date).toSet())

    /** Adds or removes a workout logged on the calendar for [date]. */
    fun withManual(date: LocalDate, on: Boolean): LogState {
        val d = date.toString()
        val rest = days.filterNot { it.date == d && it.manual }
        return copy(days = if (on) rest + DayLog(date = d, dayName = "Workout", manual = true) else rest)
    }
}

object LogSerializer : Serializer<LogState> {
    override val defaultValue = LogState()

    override suspend fun readFrom(input: InputStream): LogState = try {
        AppJson.decodeFromString(LogState.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Cannot read the workout log", e)
    }

    override suspend fun writeTo(t: LogState, output: OutputStream) {
        output.write(AppJson.encodeToString(LogState.serializer(), t).encodeToByteArray())
    }
}

private val Context.logStore: DataStore<LogState> by dataStore(
    fileName = "workout-log.json",
    serializer = LogSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { LogState(lost = true) },
)

/** The user's training record: exercises ticked off, days finished, for the streak and calendar. */
class WorkoutLogRepository(context: Context) {

    private val store = context.applicationContext.logStore

    val state: Flow<LogState> = store.data

    /** For data that comes back from the user's Google Drive. */
    suspend fun restore(change: (LogState) -> LogState) {
        store.updateData { change(it) }
    }

    /** See [LogState.withToggled]. */
    suspend fun toggleExercise(plan: Plan, day: PlanDay, entryId: String, date: LocalDate, again: Boolean) {
        store.updateData { it.withToggled(plan.id, day, entryId, date, again) }
    }

    /** See [LogState.withRoundDone]. */
    suspend fun finishRound(plan: Plan, day: PlanDay, date: LocalDate, again: Boolean) {
        store.updateData { it.withRoundDone(plan.id, day, date, again) }
    }

    /** See [LogState.withoutRound]. */
    suspend fun clearRound(plan: Plan, day: PlanDay, date: LocalDate) {
        store.updateData { it.withoutRound(plan.id, day.id, date) }
    }

    /** Marks every exercise of [day] done on [date], or clears that date, whatever else was logged that week. */
    suspend fun setDayDone(plan: Plan, day: PlanDay, done: Boolean, date: LocalDate) {
        store.updateData { it.withDone(plan.id, day, date) { if (done) day.exercises.map { e -> e.id }.toSet() else emptySet() } }
    }

    /** Logs (or removes) a workout on [date] that was done outside the plan. */
    suspend fun setManualWorkout(date: LocalDate, on: Boolean) {
        store.updateData { it.withManual(date, on) }
    }
}
