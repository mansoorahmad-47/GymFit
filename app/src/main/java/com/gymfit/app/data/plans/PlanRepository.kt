package com.gymfit.app.data.plans

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.catalog.ExerciseCatalog
import com.gymfit.app.data.methods.WorkoutMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import java.io.InputStream
import java.io.OutputStream

object PlansSerializer : Serializer<PlansState> {
    override val defaultValue: PlansState = PlansState()

    override suspend fun readFrom(input: InputStream): PlansState = try {
        AppJson.decodeFromString(PlansState.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Cannot read plans", e)
    }

    override suspend fun writeTo(t: PlansState, output: OutputStream) {
        output.write(AppJson.encodeToString(PlansState.serializer(), t).encodeToByteArray())
    }
}

private val Context.plansStore: DataStore<PlansState> by dataStore(
    fileName = "plans.json",
    serializer = PlansSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { PlansState() },
)

/** A day never lists the same exercise twice: later repeats are dropped (the screens prevent them too). */
internal fun Plan.withoutRepeats(): Plan =
    if (days.none { d -> d.exercises.size != d.exercises.distinctBy { it.exerciseId }.size }) this
    else copy(days = days.map { d -> d.copy(exercises = d.exercises.distinctBy { it.exerciseId }) })

/** Stores the user's workout plans (as JSON, via DataStore) and which one is active. */
class PlanRepository(context: Context, private val catalog: ExerciseCatalog) {

    private val store = context.applicationContext.plansStore

    val state: Flow<PlansState> = store.data
    val plans: Flow<List<Plan>> = store.data.map { s -> s.plans.sortedByDescending { it.updatedAt } }
    val activePlan: Flow<Plan?> = store.data.map { s -> s.plans.firstOrNull { it.id == s.activePlanId } }

    fun plan(id: String): Flow<Plan?> = store.data.map { s -> s.plans.firstOrNull { it.id == id } }

    suspend fun get(id: String): Plan? = store.data.first().plans.firstOrNull { it.id == id }

    suspend fun save(plan: Plan, makeActive: Boolean = false) {
        store.updateData { s ->
            val updated = plan.withoutRepeats().copy(updatedAt = System.currentTimeMillis())
            val list = if (s.plans.any { it.id == plan.id }) s.plans.map { if (it.id == plan.id) updated else it } else s.plans + updated
            s.copy(plans = list, activePlanId = if (makeActive || s.activePlanId == null) plan.id else s.activePlanId)
        }
    }

    suspend fun update(planId: String, transform: (Plan) -> Plan) {
        store.updateData { s ->
            s.copy(plans = s.plans.map { if (it.id == planId) transform(it).withoutRepeats().copy(updatedAt = System.currentTimeMillis()) else it })
        }
    }

    suspend fun updateDay(planId: String, dayId: String, transform: (PlanDay) -> PlanDay) =
        update(planId) { p -> p.copy(days = p.days.map { if (it.id == dayId) transform(it) else it }) }

    suspend fun delete(planId: String) {
        store.updateData { s ->
            val remaining = s.plans.filterNot { it.id == planId }
            s.copy(
                plans = remaining,
                activePlanId = if (s.activePlanId == planId) remaining.maxByOrNull { it.updatedAt }?.id else s.activePlanId,
            )
        }
    }

    /** Remembers the day last looked at, so Home can offer it first. */
    suspend fun setLastOpened(planId: String, dayId: String) {
        store.updateData { s -> if (s.lastOpenedDays[planId] == dayId) s else s.copy(lastOpenedDays = s.lastOpenedDays + (planId to dayId)) }
    }

    suspend fun setActive(planId: String) {
        store.updateData { it.copy(activePlanId = planId) }
    }

    suspend fun duplicate(planId: String): Plan? {
        val original = get(planId) ?: return null
        val copy = original.copy(
            id = newId(),
            name = original.name + " (copy)",
            days = original.days.map { d -> d.copy(id = newId(), exercises = d.exercises.map { it.copy(id = newId()) }) },
            createdAt = System.currentTimeMillis(),
        )
        save(copy)
        return copy
    }

    /** Builds a new plan from a method template, optionally pre-filled with its recommended exercises. */
    fun fromMethod(method: WorkoutMethod, name: String, withDefaults: Boolean): Plan = Plan(
        name = name.ifBlank { method.name },
        methodId = method.id,
        days = method.days.map { t ->
            PlanDay(
                name = t.name,
                focus = t.focus.map { it.id },
                exercises = if (!withDefaults) emptyList() else t.defaults.mapNotNull { d ->
                    catalog.get(d.exerciseId)?.let { ex ->
                        PlanExercise(exerciseId = ex.id, sets = d.sets, reps = d.reps, restSec = ex.restSec)
                    }
                },
            )
        },
    )
}
