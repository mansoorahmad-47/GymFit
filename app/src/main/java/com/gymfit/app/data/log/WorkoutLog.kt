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

@Serializable
data class LogState(val days: List<DayLog> = emptyList()) {

    fun on(date: LocalDate): List<DayLog> = date.toString().let { d -> days.filter { it.date == d } }

    fun dayLog(date: LocalDate, planId: String, dayId: String): DayLog? =
        date.toString().let { d -> days.firstOrNull { it.date == d && it.planId == planId && it.dayId == dayId } }

    /** Dates that count as workouts: a plan day finished, or a day marked on the calendar. */
    val workoutDates: Set<LocalDate> get() = days.filter { it.counts }.map { it.localDate }.toSet()

    /** Dates with some exercises done but no finished day. */
    val partialDates: Set<LocalDate> get() = days.filter { !it.counts && it.done.isNotEmpty() }.map { it.localDate }.toSet() - workoutDates

    /** Applies [change] to the exercises done on [day] on [date]; the day is complete when all of them are done. */
    fun withDone(planId: String, day: PlanDay, date: LocalDate, change: (Set<String>) -> Set<String>): LogState {
        val d = date.toString()
        val old = days.firstOrNull { it.date == d && it.planId == planId && it.dayId == day.id }
        val ids = day.exercises.map { it.id }.toSet()
        val done = change(old?.done.orEmpty().toSet()).intersect(ids)
        val others = days.filterNot { it === old }
        val log = DayLog(
            date = d, planId = planId, dayId = day.id, dayName = day.name,
            done = day.exercises.map { it.id }.filter { it in done },
            total = ids.size,
            completed = ids.isNotEmpty() && done.containsAll(ids),
        )
        return copy(days = if (done.isEmpty()) others else others + log)
    }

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
    corruptionHandler = ReplaceFileCorruptionHandler { LogState() },
)

/** The user's training record: exercises ticked off, days finished, for the streak and calendar. */
class WorkoutLogRepository(context: Context) {

    private val store = context.applicationContext.logStore

    val state: Flow<LogState> = store.data

    /** Ticks [entryId] on [day] for [date] on or off. */
    suspend fun toggleExercise(plan: Plan, day: PlanDay, entryId: String, date: LocalDate = LocalDate.now()) {
        store.updateData { it.withDone(plan.id, day, date) { done -> if (entryId in done) done - entryId else done + entryId } }
    }

    /** Marks every exercise of [day] done, or clears them all. */
    suspend fun setDayDone(plan: Plan, day: PlanDay, done: Boolean, date: LocalDate = LocalDate.now()) {
        store.updateData { it.withDone(plan.id, day, date) { if (done) day.exercises.map { e -> e.id }.toSet() else emptySet() } }
    }

    /** Logs (or removes) a workout on [date] that was done outside the plan. */
    suspend fun setManualWorkout(date: LocalDate, on: Boolean) {
        store.updateData { it.withManual(date, on) }
    }
}
