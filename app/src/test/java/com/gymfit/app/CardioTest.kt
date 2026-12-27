package com.gymfit.app

import com.gymfit.app.data.account.Backup
import com.gymfit.app.data.account.merge
import com.gymfit.app.data.food.BodyProfile
import com.gymfit.app.data.food.CardioEntry
import com.gymfit.app.data.food.CardioType
import com.gymfit.app.data.food.FoodState
import com.gymfit.app.data.food.StepHistory
import com.gymfit.app.data.food.energy
import com.gymfit.app.data.food.ropePace
import com.gymfit.app.data.log.LogState
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CardioTest {
    private val date = LocalDate.of(2026, 12, 24)
    private val profile = BodyProfile(true, 1996, 180, 80.0)
    private val rope = CardioEntry(date.toString(), CardioType.JUMP_ROPE, 10, jumps = 1100, id = "rope")
    private val diary = FoodState(profile)
    private val counter = StepHistory().changed(date, 10000)
    private fun FoodState.day() = energy(date, counter, LogState(), emptyList())!!

    @Test fun ropePaceUsesTheExactRate() {
        assertEquals(0, ropePace(850, 10))
        assertEquals(1, ropePace(1000, 10))
        assertEquals(1, ropePace(1200, 10))
        assertEquals(2, ropePace(1201, 10))
    }

    @Test fun ropeAddsOnlyActiveEnergyAndKeepsStepsSeparate() {
        val logged = diary.withCardio(rope)
        assertEquals(144, logged.day().cardio)
        assertEquals(diary.day().burned + 144, logged.day().burned)
        assertEquals(diary.day().target + 144, logged.day().target)
        assertEquals(diary.day().steps, logged.day().steps)
        assertEquals(0, logged.energy(date.minusDays(1), counter, LogState(), emptyList())!!.cardio)
        assertEquals(144, logged.withCardio(rope.copy(includedSteps = 10000)).day().cardio)
        assertEquals(0, logged.withCardio(rope.copy(includedSteps = 10000)).day().steps)
        assertEquals(10000, counter.on(date))
    }

    @Test fun sessionsCanBeEditedAndCaloriesCanBeEnteredWithoutAProfile() {
        val other = CardioEntry(date.toString(), CardioType.OTHER, 15, name = "Skating", activeKcal = 85)
        val logged = diary.withCardio(rope).withCardio(other).withCardio(rope.copy(minutes = 5))
        assertEquals(2, logged.cardioOn(date).size)
        assertEquals(157, logged.day().cardio)
        assertEquals(85, other.calories(null))
        assertNull(rope.calories(null))
        assertTrue(rope.copy(pace = 2).calories(profile)!! > rope.copy(pace = 0).calories(profile)!!)
        assertThrows(IllegalArgumentException::class.java) { logged.withCardio(rope.copy(minutes = 1440)) }
        assertThrows(IllegalArgumentException::class.java) { logged.withCardio(rope.copy(minutes = 0)) }
    }

    @Test fun oldBackupsOpenAndSessionsMergeById() {
        val old = Backup.decode("""{"format":1,"food":{"entries":[]}}""")
        assertEquals(10000, old.food.stepGoal)
        assertTrue(old.food.cardio.isEmpty())
        val a = Backup(food = diary.withCardio(rope).copy(stepGoal = 7500))
        val b = Backup(food = diary.withCardio(rope.copy(id = "second")))
        assertTrue(old.encode().contains("\"format\":1"))
        assertTrue(a.encode().contains("\"format\":2"))
        val merged = merge(old, a, b)
        assertEquals(7500, merged.food.stepGoal)
        assertEquals(2, merged.food.cardio.size)
        assertEquals(merged, Backup.decode(merged.encode()))
        assertTrue(merged.sameAs(merge(old, b, a)))
        assertEquals(listOf(rope), merge(merged, a, merged).food.cardio)
    }
}
