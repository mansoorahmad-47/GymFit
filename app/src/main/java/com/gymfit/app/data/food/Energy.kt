package com.gymfit.app.data.food

import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.plans.Plan
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** [deficit] is how many calories below the day's burn to eat; negative means above it. */
@Serializable
enum class CalorieGoal(val label: String, val deficit: Int) {
    LOSE_FAST("Lose faster", 750),
    LOSE("Lose weight", 500),
    LOSE_SLOW("Lose slowly", 250),
    MAINTAIN("Keep my weight", 0),
    GAIN("Gain muscle", -250),
}

@Serializable
data class BodyProfile(
    val male: Boolean,
    val birthYear: Int,
    val heightCm: Int,
    val weightKg: Double,
    val goal: CalorieGoal = CalorieGoal.LOSE,
) {
    fun age(today: LocalDate): Int = today.year - birthYear

    /** Under 18, or already underweight, eating below what the body burns is not offered. */
    fun canLose(today: LocalDate): Boolean = age(today) >= 18 && weightKg / (heightCm / 100.0).let { it * it } >= 18.5

    fun goalOn(today: LocalDate): CalorieGoal = if (goal.deficit > 0 && !canLose(today)) CalorieGoal.MAINTAIN else goal

    /** A daily protein target that suits lifting. */
    val proteinTarget: Int get() = (weightKg * 1.6).roundToInt()
}

/** One day's calories. [everyday] covers the whole day without walks or workouts. */
data class EnergyDay(val everyday: Int, val steps: Int, val workout: Int, val eaten: Int, val target: Int, val cardio: Int = 0) {
    val burned: Int get() = everyday + steps + workout + cardio
    /** How far below the day's burn the food is; negative is a surplus. */
    val deficit: Int get() = burned - eaten
    val left: Int get() = target - eaten
}

/** Calorie estimates from body details, steps and logged workouts. */
object Energy {

    /** Energy in a kilogram of body fat. */
    const val KCAL_PER_KG = 7700

    /** Steps that are already part of an ordinary day, so they add nothing extra. */
    private const val EVERYDAY_STEPS = 3000
    private const val SET_SECONDS = 40
    private const val MANUAL_WORKOUT_MINUTES = 45

    /** Calories the body burns at rest (Mifflin-St Jeor). */
    fun resting(p: BodyProfile, today: LocalDate): Double =
        10 * p.weightKg + 6.25 * p.heightCm - 5 * p.age(today) + if (p.male) 5 else -161

    fun day(p: BodyProfile, date: LocalDate, eaten: Double, steps: Int, workoutMinutes: Int, cardio: List<CardioEntry> = emptyList()): EnergyDay {
        val everyday = resting(p, date) * 1.2
        // A step is about 0.414 of the height; walking costs about 0.5 kcal per kg and km on top of resting.
        // Preserve the displayed step count but avoid charging for the same activity twice.
        val extra = cardio.sumOf { it.calories(p) ?: 0 }
        val overlap = cardio.filter { it.calories(p) != null }.sumOf { it.includedSteps }
        val km = (steps - overlap - EVERYDAY_STEPS).coerceAtLeast(0) * p.heightCm * 0.414 / 100_000
        val walking = km * p.weightKg * 0.5
        // Lifting with rests between sets costs about 3 kcal per kg and hour on top of resting.
        val lifting = workoutMinutes / 60.0 * p.weightKg * 3
        // Eating less than this for long is not advised without a doctor.
        val least = if (p.male) 1500 else 1200
        val target = (everyday + walking + lifting + extra - p.goalOn(date).deficit).roundToInt().coerceAtLeast(least)
        return EnergyDay(everyday.roundToInt(), walking.roundToInt(), lifting.roundToInt(), eaten.roundToInt(), target, extra)
    }

    /** Rough length of the workouts logged on [date], from the sets and rests of the exercises done. */
    fun workoutMinutes(log: LogState, plans: List<Plan>, date: LocalDate): Int = log.on(date).sumOf { l ->
        if (l.manual) return@sumOf MANUAL_WORKOUT_MINUTES
        val exercises = plans.firstOrNull { it.id == l.planId }?.days?.firstOrNull { it.id == l.dayId }?.exercises.orEmpty()
        val done = log.trainedOnDate(l)
        exercises.filter { it.id in done }.sumOf { it.sets * (SET_SECONDS + it.restSec) } / 60
    }

    /** What today's numbers mean, in one sentence. */
    fun advice(day: EnergyDay): String {
        fun kcal(n: Int) = "%,d".format(Locale.getDefault(), abs(n))
        val planned = day.burned - day.target
        val goal = when {
            planned > 0 -> "end the day ${kcal(planned)} kcal under what you burn"
            planned < 0 -> "end the day ${kcal(planned)} kcal over what you burn"
            else -> "match what you burn"
        }
        return when {
            day.left > 0 -> "Eat ${kcal(day.left)} kcal more to $goal."
            day.left == 0 -> "You are right on your target."
            day.deficit > 0 -> "${kcal(day.left)} kcal over your target, but still ${kcal(day.deficit)} under what you burn."
            else -> "${kcal(day.left)} kcal over your target. A walk or a lighter next meal evens it out."
        }
    }
}

/** The calories of [date], or null until the body details are filled in. */
fun FoodState.energy(date: LocalDate, steps: StepHistory, log: LogState, plans: List<Plan>): EnergyDay? =
    profile?.let { Energy.day(it, date, eaten(date).kcal, steps.on(date), Energy.workoutMinutes(log, plans, date), cardioOn(date)) }
