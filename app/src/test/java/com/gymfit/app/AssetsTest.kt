package com.gymfit.app

import androidx.compose.ui.geometry.Offset
import com.gymfit.app.bodymap.BodySide
import com.gymfit.app.bodymap.BodyView
import com.gymfit.app.bodymap.parseBodyMap
import com.gymfit.app.anim.AnimationParser
import com.gymfit.app.anim.PoseSolver
import com.gymfit.app.anim.Side
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.ExerciseFile
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MuscleGroup
import com.gymfit.app.data.model.MusclePart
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
    fun everyDividedMuscleOfAnExerciseNamesItsParts() {
        val divided = MusclePart.entries.map { it.muscle }.toSet()
        for (dto in exercises) {
            val e = dto.toModel()
            assertEquals("${e.id}: unknown or repeated parts", dto.parts.size + dto.helping.size, (e.parts + e.helpingParts).toSet().size)
            assertEquals("${e.id}: unknown or repeated muscles", dto.primary.size + dto.secondary.size, e.allMuscles.toSet().size)
            // Without a part, the body map would colour the whole muscle.
            assertEquals("${e.id}: main parts", e.primary.filter { it in divided }.toSet(), e.parts.map { it.muscle }.toSet())
            val helped = e.helpingParts.map { it.muscle }.toSet()
            assertTrue("${e.id}: secondary muscles without a part", helped.containsAll(e.secondary.filter { it in divided }))
            assertTrue("${e.id}: helping parts of muscles it does not train", e.allMuscles.containsAll(helped))
            // Holding still is all of the abs, so it leaves no other part to colour.
            val abs = (e.parts + e.helpingParts).filter { it.muscle == Muscle.ABS }
            assertTrue("${e.id}: $abs", MusclePart.ABS_STABILITY !in abs || abs.size == 1)
        }
        for (p in MusclePart.entries) assertTrue("${p.id} has no exercise", exercises.any { p.id in it.parts })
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
    fun everyExerciseHasItsVideoAndStepPictures() {
        val videos = File("src/main/res/raw").list()!!.toSet()
        val pictures = File("src/main/res/drawable-nodpi").list()!!.filter { it.startsWith("step_") }.toSet()
        val wanted = exercises.flatMap { e -> e.instructions.indices.map { "step_${e.id}_${it + 1}.webp" } }.toSet()
        assertEquals("Missing step pictures", emptySet<String>(), wanted - pictures)
        assertEquals("Step pictures without a step", emptySet<String>(), pictures - wanted)
        assertEquals("Missing videos", emptyList<String>(), exercises.map { "clip_${it.id}.mp4" } - videos)
    }

    @Test
    fun everyExerciseHasAnActionThumbnail() {
        val stills = File("src/main/res/drawable-nodpi").list()!!.filter { it.startsWith("thumb_") }.toSet()
        val dedicated = mutableSetOf<String>()
        for (dto in exercises) {
            val exercise = dto.toModel()
            val step = exercise.thumbnailStep
            if (step == null) dedicated.add("thumb_${exercise.id}.webp")
            else assertTrue("${exercise.id} needs a valid movement step", step in 2..exercise.instructions.size)
        }
        assertEquals("Dedicated video frames should match the catalog", dedicated, stills)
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
    fun anatomyTapsTrackBothSidesOfEachFigure() {
        val map = parseBodyMap(asset("bodymap.json"))
        fun checkPair(side: BodySide, x: Int, y: Int, otherX: Int, muscle: Muscle) {
            for (px in listOf(x, otherX)) {
                assertEquals(muscle, map.hitTest(side, Offset(px.toFloat(), y.toFloat())))
            }
        }
        checkPair(BodySide.FRONT, 204, 368, 340, Muscle.CHEST)
        checkPair(BodySide.FRONT, 96, 490, 448, Muscle.BICEPS)
        checkPair(BodySide.FRONT, 176, 910, 368, Muscle.QUADS)
        checkPair(BodySide.BACK, 70, 453, 426, Muscle.TRICEPS)
        checkPair(BodySide.BACK, 174, 475, 322, Muscle.LATS)
        checkPair(BodySide.BACK, 119, 1156, 377, Muscle.CALVES)
        // The lower calf and the shin lie beside the outline of the calves.
        checkPair(BodySide.BACK, 148, 1270, 348, Muscle.CALVES)
        checkPair(BodySide.FRONT, 145, 1200, 399, Muscle.CALVES)
        assertEquals(null, map.hitTest(BodySide.FRONT, Offset.Zero))
    }

    /** Every part can be shown, and the parts of a muscle share its outline without gaps or overlaps. */
    @Test
    fun musclePartsDivideTheirMuscleOnTheBodyMap() {
        val map = parseBodyMap(asset("bodymap.json"))
        val seen = mutableMapOf<MusclePart, Int>()
        for (side in BodySide.entries) for (muscle in Muscle.entries.filter { MusclePart.of(it).isNotEmpty() }) {
            // Stability is the whole of the abs, not a piece beside the others.
            val parts = MusclePart.of(muscle) - MusclePart.ABS_STABILITY
            var inside = 0
            var missing = 0
            for (x in 0 until map.width.toInt() step 2) for (y in 0 until map.height.toInt() step 2) {
                val p = Offset(x + .5f, y + .5f)
                val on = parts.filter { map.isOn(side, it, p) }
                on.forEach { seen.merge(it, 1, Int::plus) }
                if (map.isOn(side, MusclePart.ABS_STABILITY, p)) seen.merge(MusclePart.ABS_STABILITY, 1, Int::plus)
                // The brachialis lies under the edge of the outlines around it.
                assertTrue("$on overlap at $p", (on - MusclePart.BRACHIALIS).size <= 1)
                if (map.regions(side).any { it.muscle == muscle && it.halves.any { half -> map.contains(half, p) } }) {
                    inside++
                    if (on.isEmpty()) missing++
                }
            }
            assertTrue("$muscle has $missing of $inside points in no part on $side", missing * 100 <= inside)
        }
        for (part in MusclePart.entries) assertTrue("$part is hardly visible: ${seen[part]}", (seen[part] ?: 0) > 150)
    }

    @Test
    fun chosenPartsLieWhereTheirNamesSay() {
        val map = parseBodyMap(asset("bodymap.json"))
        fun check(side: BodySide, x: Int, y: Int, part: MusclePart) {
            val p = Offset(x.toFloat(), y.toFloat())
            assertEquals(listOf(part), MusclePart.of(part.muscle).filter { it != MusclePart.ABS_STABILITY && map.isOn(side, it, p) })
        }
        check(BodySide.FRONT, 204, 325, MusclePart.CHEST_UPPER)
        check(BodySide.FRONT, 340, 325, MusclePart.CHEST_UPPER)
        check(BodySide.FRONT, 204, 368, MusclePart.CHEST_MIDDLE)
        check(BodySide.FRONT, 204, 415, MusclePart.CHEST_LOWER)
        check(BodySide.FRONT, 85, 470, MusclePart.BICEPS_LONG)
        check(BodySide.FRONT, 60, 505, MusclePart.BRACHIALIS)
        check(BodySide.FRONT, 112, 490, MusclePart.BICEPS_SHORT)
        check(BodySide.FRONT, 240, 500, MusclePart.ABS_UPPER)
        check(BodySide.FRONT, 240, 620, MusclePart.ABS_LOWER)
        check(BodySide.FRONT, 145, 1200, MusclePart.SHINS)
        check(BodySide.FRONT, 55, 460, MusclePart.TRICEPS_OUTER)
        check(BodySide.FRONT, 200, 270, MusclePart.TRAPS_UPPER)
        check(BodySide.FRONT, 197, 1180, MusclePart.CALVES_UPPER)
        check(BodySide.BACK, 85, 535, MusclePart.TRICEPS_OUTER)
        check(BodySide.BACK, 190, 265, MusclePart.TRAPS_UPPER)
        check(BodySide.BACK, 215, 320, MusclePart.TRAPS_MIDDLE)
        check(BodySide.BACK, 220, 400, MusclePart.TRAPS_LOWER)
        check(BodySide.BACK, 90, 450, MusclePart.TRICEPS_LONG)
        check(BodySide.BACK, 50, 430, MusclePart.TRICEPS_OUTER)
        check(BodySide.BACK, 115, 1150, MusclePart.CALVES_UPPER)
        check(BodySide.BACK, 148, 1270, MusclePart.CALVES_LOWER)
    }

    @Test
    fun eachMuscleOpensInTheMatchingCloseUp() {
        val map = parseBodyMap(asset("bodymap.json"))
        for (muscle in Muscle.entries) {
            val view = BodyView.forTargets(setOf(muscle))
            assertEquals(if (muscle.group == MuscleGroup.LEGS) BodyView.LOWER else BodyView.UPPER, view)
            val regions = (map.front + map.back).filter { it.muscle == muscle }
            assertTrue("Missing highlight for $muscle", regions.isNotEmpty())
            assertTrue("Clipped $muscle in $view", regions.all { region ->
                region.halves.all { points -> points.all { it.y >= view.top && it.y <= view.bottom } }
            })
        }
    }

    @Test
    fun closeUpsKeepEveryHighlightedRegionInFrame() {
        val map = parseBodyMap(asset("bodymap.json"))
        for (exercise in exercises) {
            val targets = (exercise.primary + exercise.secondary).mapNotNull(Muscle::fromId)
            val view = BodyView.forTargets(targets)
            for (region in (map.front + map.back).filter { it.muscle in targets }) {
                assertTrue("Clipped ${region.muscle} in ${exercise.id}", region.halves.flatten().all {
                    it.x in 0f..map.width && it.y >= view.top && it.y <= view.bottom && it.y <= map.height
                })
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
