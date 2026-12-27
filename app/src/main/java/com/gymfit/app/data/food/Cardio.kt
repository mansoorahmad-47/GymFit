package com.gymfit.app.data.food

import com.gymfit.app.data.plans.newId
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Gross METs from the 2024 Adult Compendium, https://pacompendium.com/.
 * Keep the order of paces stable. The stored selection is an index into this list.
 */
data class Pace(val label: String, val met: Double)

@Serializable
enum class CardioType(val label: String, vararg options: Pace) {
    JUMP_ROPE("Jump rope", Pace("Slow", 8.3), Pace("Moderate", 11.8), Pace("Fast", 12.3)),
    WALK("Walking", Pace("Easy", 2.8), Pace("Moderate", 3.8), Pace("Brisk", 4.8)),
    RUN("Running", Pace("Jog", 7.5), Pace("8 km/h", 8.5), Pace("10 km/h", 9.3)),
    CYCLE("Cycling", Pace("Leisure", 4.0), Pace("Moderate", 8.0), Pace("Fast", 10.0)),
    SWIM("Swimming", Pace("Easy laps", 5.8), Pace("Fast laps", 9.8)),
    ROW("Rowing machine", Pace("Moderate", 5.0), Pace("Vigorous", 7.3)),
    ELLIPTICAL("Elliptical", Pace("Moderate", 5.0), Pace("Vigorous", 9.0)),
    STAIRS("Stair climber", Pace("General", 9.3)),
    DANCE("Dance cardio", Pace("Low impact", 4.8), Pace("High impact", 8.0)),
    BOXING("Boxing", Pace("Heavy bag", 5.8), Pace("Sparring", 7.8)),
    SOCCER("Football / soccer", Pace("Casual", 7.0), Pace("Competitive", 9.5)),
    BASKETBALL("Basketball", Pace("Practice", 6.0), Pace("Game", 8.0)),
    BADMINTON("Badminton", Pace("Casual", 5.5), Pace("Competitive", 7.0)),
    OTHER("Other activity");

    val paces = options.toList()
    val defaultPace get() = if (paces.size == 3) 1 else 0

    /** Only count energy above rest, which is already in the daily baseline. */
    fun calories(kg: Double?, minutes: Int, pace: Int): Int? {
        val met = paces.getOrNull(pace)?.met ?: return null
        if (kg == null) return null
        return ((met - 1.0) * kg * minutes / 60.0).roundToInt()
    }
}

/** The Compendium's rope-skipping pace bands, using the exact rate before rounding. */
fun ropePace(jumps: Int, minutes: Int): Int = when {
    jumps < minutes * 100 -> 0
    jumps <= minutes * 120 -> 1
    else -> 2
}

@Serializable
data class CardioEntry(
    val date: String,
    val type: CardioType,
    val minutes: Int,
    val pace: Int = type.defaultPace,
    val jumps: Int? = null,
    val name: String = "",
    val activeKcal: Int? = null,
    val includedSteps: Int = 0,
    val id: String = newId(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val label get() = name.ifBlank { type.label }

    fun calories(profile: BodyProfile?) = activeKcal ?: type.calories(profile?.weightKg, minutes, pace)
}
