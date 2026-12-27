package com.gymfit.app.data.food

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.plans.newId
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/** Grams, except [kcal] and [sodiumMg]. */
@Serializable
data class Nutrients(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fiber: Double = 0.0,
    val sugar: Double = 0.0,
    val saturatedFat: Double = 0.0,
    val sodiumMg: Double = 0.0,
) {
    operator fun plus(o: Nutrients) = Nutrients(
        kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat,
        fiber + o.fiber, sugar + o.sugar, saturatedFat + o.saturatedFat, sodiumMg + o.sodiumMg,
    )

    operator fun times(n: Double) = Nutrients(
        kcal * n, protein * n, carbs * n, fat * n, fiber * n, sugar * n, saturatedFat * n, sodiumMg * n,
    )
}

/** One thing on the plate, e.g. "Roti", "2 medium", 240 kcal. */
@Serializable
data class FoodPart(val name: String, val amount: String = "", val kcal: Double = 0.0)

@Serializable
enum class FoodVerdict(val label: String) { GOOD("Good choice"), OKAY("Fine in moderation"), LIMIT("Go easy on this") }

/** A meal or snack: what is in it, and what is good or bad about it. Typed-in food has no [verdict]. */
@Serializable
data class Food(
    val name: String,
    val nutrients: Nutrients,
    val parts: List<FoodPart> = emptyList(),
    val good: List<String> = emptyList(),
    val bad: List<String> = emptyList(),
    val summary: String = "",
    val verdict: FoodVerdict? = null,
)

/** [food] eaten on [date], [portion] times the amount it describes. */
@Serializable
data class FoodEntry(val date: String, val food: Food, val portion: Double = 1.0, val id: String = newId()) {
    val total: Nutrients get() = food.nutrients * portion
}

@Serializable
data class FoodState(
    val profile: BodyProfile? = null,
    val entries: List<FoodEntry> = emptyList(),
    /** The file was damaged and started again empty; the copy in Google Drive can fill it. */
    val lost: Boolean = false,
    val cardio: List<CardioEntry> = emptyList(),
    val stepGoal: Int = 10_000,
) {
    fun cardioOn(date: LocalDate): List<CardioEntry> = date.toString().let { d -> cardio.filter { it.date == d } }

    fun canFit(entry: CardioEntry): Boolean {
        val used = cardio.filter { it.date == entry.date && it.id != entry.id }.sumOf { it.minutes }
        return entry.minutes in 1..(1440 - used)
    }

    fun withCardio(entry: CardioEntry): FoodState {
        require(canFit(entry))
        return copy(cardio = cardio.filterNot { it.id == entry.id } + entry)
    }

    fun on(date: LocalDate): List<FoodEntry> = date.toString().let { d -> entries.filter { it.date == d } }

    fun eaten(date: LocalDate): Nutrients = on(date).fold(Nutrients()) { sum, e -> sum + e.total }

    /** Foods eaten before, latest first, for adding again. */
    fun recent(limit: Int): List<Food> = entries.asReversed().map { it.food }.distinctBy { it.name.lowercase() }.take(limit)
}

object FoodSerializer : Serializer<FoodState> {
    override val defaultValue = FoodState()

    override suspend fun readFrom(input: InputStream): FoodState = try {
        AppJson.decodeFromString(FoodState.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Cannot read the food diary", e)
    }

    override suspend fun writeTo(t: FoodState, output: OutputStream) {
        output.write(AppJson.encodeToString(FoodState.serializer(), t).encodeToByteArray())
    }
}

private val Context.foodStore: DataStore<FoodState> by dataStore(
    fileName = "food.json",
    serializer = FoodSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { FoodState(lost = true) },
)

/** The food diary and the body details used for the calorie target. */
class FoodRepository(context: Context) {

    private val store = context.applicationContext.foodStore

    val state: Flow<FoodState> = store.data

    /** For data that comes back from the user's Google Drive. */
    suspend fun restore(change: (FoodState) -> FoodState) {
        store.updateData { change(it) }
    }

    suspend fun setProfile(profile: BodyProfile) {
        store.updateData { it.copy(profile = profile) }
    }

    /** Adds [entry], or replaces the one with the same id. */
    suspend fun save(entry: FoodEntry) {
        store.updateData { s ->
            if (s.entries.any { it.id == entry.id }) s.copy(entries = s.entries.map { if (it.id == entry.id) entry else it })
            else s.copy(entries = s.entries + entry)
        }
    }

    suspend fun setStepGoal(goal: Int) {
        require(goal in 1..999_999)
        store.updateData { it.copy(stepGoal = goal) }
    }

    /** A sync may have changed the day or removed the edited session while its sheet was open. */
    suspend fun saveCardio(entry: CardioEntry, original: CardioEntry?): Boolean {
        val saved = store.updateData { state ->
            if (state.cardio.find { it.id == entry.id } != original || !state.canFit(entry)) state
            else state.withCardio(entry)
        }
        return entry in saved.cardio
    }

    suspend fun deleteCardio(id: String) {
        store.updateData { s -> s.copy(cardio = s.cardio.filterNot { it.id == id }) }
    }

    suspend fun delete(id: String) {
        store.updateData { s -> s.copy(entries = s.entries.filterNot { it.id == id }) }
    }
}
