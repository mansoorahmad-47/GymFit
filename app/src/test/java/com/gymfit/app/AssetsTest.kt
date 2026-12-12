package com.gymfit.app

import com.gymfit.app.anim.AnimationParser
import com.gymfit.app.anim.PoseSolver
import com.gymfit.app.anim.Side
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.ExerciseFile
import com.gymfit.app.data.model.Muscle
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Consistency checks for the bundled data: exercises, animations, body map and method templates. */
class AssetsTest {

    private fun asset(name: String) = File("src/main/assets/$name").readText()

    private val exercises by lazy { AppJson.decodeFromString(ExerciseFile.serializer(), asset("exercises.json")).exercises }
    private val animations by lazy { AnimationParser.parse(asset("animations.json")) }

    @Test
    fun exerciseIdsAreUnique() {
        val dupes = exercises.groupBy { it.id }.filterValues { it.size > 1 }.keys
        assertTrue("Duplicate ids: $dupes", dupes.isEmpty())
    }

    @Test
    fun everyExerciseIsComplete() {
        for (e in exercises) {
            assertTrue("${e.id}: no primary muscle", e.primary.isNotEmpty())
            val unknown = (e.primary + e.secondary).filter { Muscle.fromId(it) == null }
            assertTrue("${e.id}: unknown muscles $unknown", unknown.isEmpty())
            assertTrue("${e.id}: needs instructions", e.instructions.size >= 3)
            assertTrue("${e.id}: animation '${e.animation}' missing", e.animation in animations)
        }
    }

    @Test
    fun substitutesPointToRealExercises() {
        val ids = exercises.map { it.id }.toSet()
        for (e in exercises) {
            val missing = e.substitutes.filter { it !in ids }
            assertTrue("${e.id}: unknown substitutes $missing", missing.isEmpty())
            assertTrue("${e.id}: substitutes itself", e.id !in e.substitutes)
        }
    }

    @Test
    fun allAnimationsParse() {
        val declared = AppJson.parseToJsonElement(asset("animations.json")).jsonObject["animations"]!!.jsonObject.keys
        assertEquals("Animations that failed to parse", declared - animations.keys, emptySet<String>())
    }

    @Test
    fun animationPosesAreFinite() {
        for ((id, anim) in animations) {
            for (i in 0..20) {
                val j = PoseSolver.solve(anim.poseAtProgress(i / 20f), anim.view)
                for (s in Side.entries) {
                    for (p in listOf(j.shoulder(s), j.elbow(s), j.hand(s), j.hipJoint(s), j.knee(s), j.ankle(s), j.head)) {
                        assertTrue("$id: non-finite joint at step $i", p.x.isFinite() && p.y.isFinite())
                    }
                }
            }
            // The time-based loop must also be well defined.
            val pose = anim.poseAt(12_345f)
            assertTrue("$id: bad pose", pose.hip.x.isFinite())
        }
    }

    @Test
    fun methodDefaultsUseRealExercises() {
        val ids = exercises.map { it.id }.toSet()
        for (m in WorkoutMethods.all) {
            for (d in m.days) {
                val missing = d.defaults.map { it.exerciseId }.filter { it !in ids }
                assertTrue("${m.id}/${d.name}: unknown exercises $missing", missing.isEmpty())
            }
        }
    }

    @Test
    fun bodyMapUsesKnownMuscles() {
        val root = AppJson.parseToJsonElement(asset("bodymap.json")).jsonObject
        val covered = mutableSetOf<Muscle>()
        for (side in listOf("front", "back")) {
            val regions = root[side]!!.jsonObject["regions"]!!.jsonArray
            assertTrue("$side has no regions", regions.isNotEmpty())
            for (r in regions) {
                val id = r.jsonObject["muscle"]!!.jsonPrimitive.content
                val m = Muscle.fromId(id)
                assertTrue("Unknown muscle '$id' in body map", m != null)
                covered += m!!
            }
        }
        // Every muscle an exercise can target must be visible somewhere on the map.
        val targeted = exercises.flatMap { it.primary + it.secondary }.mapNotNull { Muscle.fromId(it) }.toSet()
        assertTrue("Muscles missing from body map: ${targeted - covered}", covered.containsAll(targeted))
    }
}
