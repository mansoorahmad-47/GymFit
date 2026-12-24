package com.gymfit.app.ai

import com.gymfit.app.core.AppJson
import com.gymfit.app.data.food.Food
import com.gymfit.app.data.food.FoodPart
import com.gymfit.app.data.food.FoodVerdict
import com.gymfit.app.data.food.Nutrients
import kotlinx.serialization.Serializable

@Serializable
private data class AiFoodDto(
    val food: Boolean = true,
    val name: String = "",
    val items: List<AiFoodItemDto> = emptyList(),
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fiber: Double = 0.0,
    val sugar: Double = 0.0,
    val saturated_fat: Double = 0.0,
    val sodium_mg: Double = 0.0,
    val verdict: String = "",
    val good: List<String> = emptyList(),
    val bad: List<String> = emptyList(),
    val summary: String = "",
)

@Serializable
private data class AiFoodItemDto(val name: String = "", val amount: String = "", val kcal: Double = 0.0)

internal val FOOD_PROMPT = """
    You are a careful nutrition assistant inside a gym app. You estimate what is in a meal from photos
    or a description, for any cuisine, including home-cooked South Asian food.
    Look at the plate size, cutlery and packaging to judge portions. Count cooking oil, ghee, butter,
    sugar, sauces and drinks. If a nutrition label is readable, use its numbers for the amount shown.
    Estimate the whole amount in the picture. Prefer a realistic middle estimate over a low one.
    Say what is good and bad about this food for this person's goal: protein, fibre, vegetables,
    vitamins and minerals, added sugar, saturated or trans fat, salt, frying, heavy processing, portion size.
    Be factual and kind. Never shame, never diagnose, never recommend skipping meals or fasting.

    Respond with ONLY a JSON object, no other text, in this shape:
    {
      "food": true,
      "name": "Chicken karahi with 2 roti",
      "items": [{"name": "Roti", "amount": "2 medium", "kcal": 240}],
      "kcal": 720, "protein": 42, "carbs": 58, "fat": 34, "fiber": 7, "sugar": 8, "saturated_fat": 9, "sodium_mg": 980,
      "verdict": "good, okay or limit",
      "good": ["High in protein (42 g), which helps muscle recovery"],
      "bad": ["Cooked in a lot of oil, about 200 kcal of it"],
      "summary": "one or two short sentences with the most useful advice for this meal"
    }
    Numbers are totals for the whole meal, in grams unless the name says otherwise. "items" lists every visible
    food with its own calories; together they add up to "kcal". Give 1-4 short points each for "good" and "bad";
    leave a list empty if there is nothing worth saying. If there is no food or drink, answer {"food": false}.
""".trimIndent()

/** Reads the answer to [FOOD_PROMPT]. */
internal fun parseFood(text: String): Food {
    val dto = runCatching { AppJson.decodeFromString(AiFoodDto.serializer(), extractJsonObject(text)) }
        .getOrElse { throw AiException("The AI answer could not be read. Try again.", it) }
    if (!dto.food) throw AiException("No food found. Try a clearer photo, or describe the meal.")
    fun amount(n: Double, max: Double) = if (n.isFinite()) n.coerceIn(0.0, max) else 0.0
    fun points(list: List<String>) = list.map { it.trim().take(200) }.filter { it.isNotEmpty() }.take(5)
    val parts = dto.items.filter { it.name.isNotBlank() }.take(20)
        .map { FoodPart(it.name.trim().take(60), it.amount.trim().take(40), amount(it.kcal, 10_000.0)) }
    // The total always matches the list the user sees.
    val kcal = parts.sumOf { it.kcal }.takeIf { it > 0 } ?: amount(dto.kcal, 10_000.0)
    if (dto.name.isBlank() && parts.isEmpty()) throw AiException("The AI could not tell what this is. Describe the meal instead.")
    return Food(
        name = dto.name.trim().take(80).ifBlank { parts.joinToString { it.name }.take(80) },
        nutrients = Nutrients(
            kcal = kcal,
            protein = amount(dto.protein, 1000.0), carbs = amount(dto.carbs, 2000.0), fat = amount(dto.fat, 1000.0),
            fiber = amount(dto.fiber, 300.0), sugar = amount(dto.sugar, 2000.0),
            saturatedFat = amount(dto.saturated_fat, 1000.0), sodiumMg = amount(dto.sodium_mg, 50_000.0),
        ),
        parts = parts,
        good = points(dto.good),
        bad = points(dto.bad),
        summary = dto.summary.trim().take(400),
        verdict = when (dto.verdict.trim().lowercase()) {
            "good" -> FoodVerdict.GOOD
            "limit", "bad" -> FoodVerdict.LIMIT
            else -> FoodVerdict.OKAY
        },
    )
}
