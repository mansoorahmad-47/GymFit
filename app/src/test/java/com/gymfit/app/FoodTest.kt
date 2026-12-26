package com.gymfit.app

import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.parseFood
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.food.BodyProfile
import com.gymfit.app.data.food.CalorieGoal
import com.gymfit.app.data.food.Energy
import com.gymfit.app.data.food.Food
import com.gymfit.app.data.food.FoodEntry
import com.gymfit.app.data.food.FoodPart
import com.gymfit.app.data.food.FoodState
import com.gymfit.app.data.food.FoodVerdict
import com.gymfit.app.data.food.Nutrients
import com.gymfit.app.data.food.StepHistory
import com.gymfit.app.data.food.energy
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.data.plans.PlansState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

/** Calorie estimates, the food diary and the AI's food answers. */
class FoodTest {

    private val today = LocalDate.of(2026, 12, 24)
    private val man = BodyProfile(male = true, birthYear = 1996, heightCm = 180, weightKg = 80.0, goal = CalorieGoal.LOSE)

    private fun day(p: BodyProfile = man, eaten: Double = 0.0, steps: Int = 0, minutes: Int = 0) = Energy.day(p, today, eaten, steps, minutes)

    @Test
    fun targetIsTheBurnMinusTheDeficit() {
        // Mifflin-St Jeor: 800 + 1125 - 150 + 5 = 1780 at rest, times 1.2 for daily life.
        assertEquals(1780.0, Energy.resting(man, today), 0.01)
        val d = day(eaten = 1000.0)
        assertEquals(2136, d.everyday)
        assertEquals(1636, d.target)
        assertEquals(636, d.left)
        assertEquals(1136, d.deficit)
        assertEquals("Eat 636 kcal more to end the day 500 kcal under what you burn.", Energy.advice(d))
    }

    @Test
    fun stepsAndWorkoutsRaiseTheBurn() {
        assertEquals(0, day(steps = 3000).steps)
        // 7,000 extra steps of 74.5 cm are 5.2 km, at 40 kcal per km.
        assertEquals(209, day(steps = 10_000).steps)
        assertEquals(240, day(minutes = 60).workout)
        assertEquals(day().target + 209 + 240, day(steps = 10_000, minutes = 60).target)
    }

    @Test
    fun targetNeverGoesTooLow() {
        val small = BodyProfile(male = false, birthYear = 1976, heightCm = 155, weightKg = 55.0, goal = CalorieGoal.LOSE_FAST)
        assertEquals(1200, day(small).target)
        // Teenagers and underweight people get no deficit.
        val teen = man.copy(birthYear = 2010)
        assertEquals(day(teen).burned, day(teen).target)
        val thin = man.copy(weightKg = 55.0)
        assertEquals(day(thin).burned, day(thin).target)
        assertEquals(CalorieGoal.GAIN, teen.copy(goal = CalorieGoal.GAIN).goalOn(today))
    }

    @Test
    fun adviceFollowsTheNumbers() {
        assertEquals("100 kcal over your target, but still 400 under what you burn.", Energy.advice(day(eaten = 1736.0)))
        assertEquals("664 kcal over your target. A walk or a lighter next meal evens it out.", Energy.advice(day(eaten = 2300.0)))
        assertEquals("You are right on your target.", Energy.advice(day(eaten = 1636.0)))
        assertEquals("Eat 2,386 kcal more to end the day 250 kcal over what you burn.", Energy.advice(day(man.copy(goal = CalorieGoal.GAIN))))
        assertEquals("Eat 2,136 kcal more to match what you burn.", Energy.advice(day(man.copy(goal = CalorieGoal.MAINTAIN))))
    }

    @Test
    fun workoutTimeCountsOnlyWhatWasDoneThatDay() {
        val push = PlanDay(id = "push", name = "Push", exercises = List(3) { PlanExercise(id = "e$it", exerciseId = "x$it", sets = 3, restSec = 80) })
        val plans = listOf(Plan(id = "p", name = "P", methodId = "m", days = listOf(push)))
        val log = LogState().withToggled("p", push, "e0", today.minusDays(1)).withToggled("p", push, "e1", today).withToggled("p", push, "e2", today)
        assertEquals(6, Energy.workoutMinutes(log, plans, today.minusDays(1)))
        assertEquals(12, Energy.workoutMinutes(log, plans, today))
        assertEquals(45, Energy.workoutMinutes(LogState().withManual(today, true), plans, today))
        val state = FoodState(man, listOf(FoodEntry(today.toString(), Food("Rice", Nutrients(kcal = 300.0)), portion = 1.5)))
        val energy = state.energy(today, StepHistory(mapOf(today.toString() to 10_000)), log, plans)!!
        assertEquals(450, energy.eaten)
        assertEquals(48, energy.workout)
        assertEquals(209, energy.steps)
        assertEquals(null, FoodState().energy(today, StepHistory(), log, plans))
    }

    @Test
    fun stepsReadBeforeAreKept() {
        val history = StepHistory(mapOf("2026-12-10" to 4000, "2026-12-24" to 900)).merge(mapOf(today to 1500, today.minusDays(1) to 8000))
        assertEquals(StepHistory(mapOf("2026-12-10" to 4000, "2026-12-24" to 1500, "2026-12-23" to 8000)), history)
        assertEquals(1500, history.merge(mapOf(today to 20)).on(today))
    }

    @Test
    fun typedStepsStayAndNewOnesComeOnTop() {
        val yesterday = today.minusDays(1)
        val history = StepHistory(mapOf(today.toString() to 900, yesterday.toString() to 8000)).changed(today, 5000).changed(yesterday, 6500)
        assertEquals(5000, history.on(today))
        val later = history.merge(mapOf(today to 1100, yesterday to 8000))
        assertEquals(5200, later.on(today))
        assertEquals(6500, later.on(yesterday))
        // A day the phone did not count, and a number changed twice.
        assertEquals(3000, later.changed(today.minusDays(40), 3000).on(today.minusDays(40)))
        assertEquals(70, later.changed(today, 60).changed(today, 70).on(today))
        assertEquals(1100, later.unchanged(today).on(today))
        assertEquals(6500, later.unchanged(today).on(yesterday))
    }

    @Test
    fun resetStartsAgainFromZero() {
        val history = StepHistory(mapOf(today.toString() to 900)).changed(today, 0)
        assertEquals(0, history.on(today))
        assertEquals(50, history.merge(mapOf(today to 950)).on(today))
        assertEquals(900, history.counted(today))
    }

    @Test
    fun stepsWhileStoppedAreLeftOut() {
        val yesterday = today.minusDays(1)
        val stopped = StepHistory(mapOf(yesterday.toString() to 4000)).copy(stopped = true)
            // Still stopped after midnight.
            .merge(mapOf(yesterday to 4600, today to 700))
        assertEquals(4000, stopped.on(yesterday))
        assertEquals(0, stopped.on(today))
        // Reading the same steps again takes nothing off.
        assertEquals(stopped, stopped.merge(mapOf(yesterday to 4600, today to 700)))
        val started = stopped.copy(stopped = false).merge(mapOf(yesterday to 4600, today to 1000))
        assertEquals(4000, started.on(yesterday))
        assertEquals(300, started.on(today))
        // Typed while stopped: the number stays as it is.
        assertEquals(2000, stopped.changed(today, 2000).merge(mapOf(today to 900)).on(today))
    }

    @Test
    fun stepsTypedWhileThePhoneCannotCountAreNotAddedTwice() {
        val typed = StepHistory().changed(today, 6000).copy(unread = setOf(today.toString()))
        val read = typed.merge(mapOf(today to 5800))
        assertEquals(6000, read.on(today))
        assertEquals(6100, read.merge(mapOf(today to 5900)).on(today))
    }

    @Test
    fun stepsSavedByOlderVersionsStillOpen() {
        val history = AppJson.decodeFromString(StepHistory.serializer(), """{"days":{"2026-12-24":900}}""")
        assertEquals(StepHistory(mapOf(today.toString() to 900)), history)
        val changed = history.changed(today, 20).copy(stopped = true)
        assertEquals(changed, AppJson.decodeFromString(StepHistory.serializer(), AppJson.encodeToString(StepHistory.serializer(), changed)))
    }

    @Test
    fun diaryAddsUpAndRemembersFoods() {
        val roti = Food("Roti", Nutrients(kcal = 120.0, protein = 4.0))
        val state = FoodState(entries = listOf(
            FoodEntry(today.toString(), roti, 2.0),
            FoodEntry(today.toString(), Food("Egg", Nutrients(kcal = 78.0, protein = 6.0))),
            FoodEntry(today.minusDays(1).toString(), roti.copy(name = "roti")),
        ))
        assertEquals(Nutrients(kcal = 318.0, protein = 14.0), state.eaten(today))
        assertEquals(listOf("roti", "Egg"), state.recent(5).map { it.name })
        assertEquals(state, AppJson.decodeFromString(FoodState.serializer(), AppJson.encodeToString(FoodState.serializer(), state)))
    }

    @Test
    fun foodAnswerIsRead() {
        val food = parseFood("""```json
            {"food": true, "name": "Karahi and roti", "items": [{"name": "Karahi", "amount": "1 bowl", "kcal": 450}, {"name": "Roti", "amount": "2", "kcal": "240"}],
             "kcal": 700, "protein": 42.4, "carbs": 58, "fat": 34, "fiber": null, "sugar": -3, "saturated_fat": 9, "sodium_mg": 980,
             "verdict": "Okay", "good": ["Protein", " "], "bad": ["Oil"], "summary": "Nice.", "extra": 1}
            ```""")
        assertEquals(Food(
            name = "Karahi and roti",
            // The total is the sum of the listed parts.
            nutrients = Nutrients(kcal = 690.0, protein = 42.4, carbs = 58.0, fat = 34.0, saturatedFat = 9.0, sodiumMg = 980.0),
            parts = listOf(FoodPart("Karahi", "1 bowl", 450.0), FoodPart("Roti", "2", 240.0)),
            good = listOf("Protein"), bad = listOf("Oil"), summary = "Nice.", verdict = FoodVerdict.OKAY,
        ), food)
        assertEquals(FoodVerdict.LIMIT, parseFood("""{"name":"Cola","kcal":140,"verdict":"limit"}""").verdict)
    }

    @Test
    fun answersWithoutFoodAreRejected() {
        for (text in listOf("""{"food": false}""", "I can't see that", "{}")) {
            assertThrows(AiException::class.java) { parseFood(text) }
        }
    }

    @Test
    fun plansSavedByOlderVersionsStillOpen() {
        val old = """{"plans":[],"activePlanId":"a","lastOpenedDays":{"a":"b"}}"""
        assertEquals(PlansState(activePlanId = "a"), AppJson.decodeFromString(PlansState.serializer(), old))
    }
}
