package com.gymfit.app

import com.gymfit.app.ai.PlanEdit
import com.gymfit.app.ai.PlanEditor
import com.gymfit.app.ai.parseCoachReply
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.model.ExerciseFile
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The AI coach's plan edits: matching days and exercises, applying changes safely, describing them. */
class PlanEditorTest {

    private val catalog by lazy {
        AppJson.decodeFromString(ExerciseFile.serializer(), File("src/main/assets/exercises.json").readText())
            .exercises.map { it.toModel() }.associateBy { it.id }
    }

    private fun resolve(ref: String) = catalog[ref]

    private val plan = Plan(
        name = "PPL",
        methodId = "ppl6",
        days = listOf(
            PlanDay(name = "Push A", exercises = listOf(
                PlanExercise(exerciseId = "barbell_bench_press", sets = 4, reps = "6-8", restSec = 150),
                PlanExercise(exerciseId = "dumbbell_fly", sets = 3, reps = "10-12", restSec = 60),
            )),
            PlanDay(name = "Pull A", exercises = listOf(
                PlanExercise(exerciseId = "pull_up", sets = 4, reps = "6-10", restSec = 120),
                PlanExercise(exerciseId = "barbell_row", sets = 3, reps = "8-10", restSec = 120),
            )),
            PlanDay(name = "Push B", exercises = listOf(
                PlanExercise(exerciseId = "barbell_bench_press", sets = 3, reps = "8-10", restSec = 120),
            )),
        ),
    )

    private fun ids(p: Plan, day: String) = p.days.first { it.name == day }.exercises.map { it.exerciseId }

    @Test
    fun addsToTheNamedDayAtThePosition() {
        val r = PlanEditor.apply(plan, listOf(PlanEdit(op = "add", day = "pull a", exercise = "face_pull", sets = 3, reps = "12–15", position = 2)), ::resolve)
        assertEquals(listOf("pull_up", "face_pull", "barbell_row"), ids(r.plan, "Pull A"))
        val added = r.plan.days[1].exercises[1]
        assertEquals("12-15", added.reps)
        assertEquals(1, r.applied.size)
        assertTrue(r.applied.single().startsWith("Added Cable Face Pull to Pull A"))
    }

    @Test
    fun addUsesTheExerciseDefaultsAndSkipsDuplicates() {
        val r = PlanEditor.apply(plan, listOf(
            PlanEdit(op = "add", day = "Push A", exercise = "tricep_pushdown"),
            PlanEdit(op = "add", day = "Push A", exercise = "dumbbell_fly"),
        ), ::resolve)
        val pushdown = r.plan.days[0].exercises.last()
        assertEquals("tricep_pushdown", pushdown.exerciseId)
        assertEquals(catalog.getValue("tricep_pushdown").sets, pushdown.sets)
        assertEquals(1, r.applied.size)
        assertEquals(1, r.skipped.size)
    }

    @Test
    fun replaceWithoutADayChangesEveryDayAndKeepsTheSets() {
        val r = PlanEditor.apply(plan, listOf(PlanEdit(op = "replace", exercise = "barbell_bench_press", with = "dumbbell_bench_press")), ::resolve)
        assertEquals("dumbbell_bench_press", r.plan.days[0].exercises[0].exerciseId)
        assertEquals(4, r.plan.days[0].exercises[0].sets)
        assertEquals("dumbbell_bench_press", r.plan.days[2].exercises[0].exerciseId)
        assertEquals(2, r.applied.size)
    }

    @Test
    fun removeAndUpdate() {
        val r = PlanEditor.apply(plan, listOf(
            PlanEdit(op = "remove", day = "Push A", exercise = "dumbbell_fly"),
            PlanEdit(op = "update", day = "Pull A", exercise = "barbell_row", sets = 5, reps = "5", rest = 180),
        ), ::resolve)
        assertEquals(listOf("barbell_bench_press"), ids(r.plan, "Push A"))
        val row = r.plan.days[1].exercises[1]
        assertEquals(5, row.sets)
        assertEquals("5", row.reps)
        assertEquals(180, row.restSec)
        assertTrue(r.applied[1].contains("rest 3:00"))
    }

    @Test
    fun moveAndDayChanges() {
        val r = PlanEditor.apply(plan, listOf(
            PlanEdit(op = "move", day = "Pull A", exercise = "barbell_row", position = 1),
            PlanEdit(op = "rename_day", day = "Day 3", name = "Chest B"),
            PlanEdit(op = "add_day", name = "Arms"),
            PlanEdit(op = "add", day = "Arms", exercise = "barbell_curl"),
            PlanEdit(op = "rename_plan", name = "My PPL"),
        ), ::resolve)
        assertEquals(listOf("barbell_row", "pull_up"), ids(r.plan, "Pull A"))
        assertEquals(listOf("Push A", "Pull A", "Chest B", "Arms"), r.plan.days.map { it.name })
        assertEquals(listOf("barbell_curl"), ids(r.plan, "Arms"))
        assertEquals("My PPL", r.plan.name)
        assertTrue(r.skipped.isEmpty())
    }

    @Test
    fun unknownThingsAreSkippedAndTheRestStillApplies() {
        val r = PlanEditor.apply(plan, listOf(
            PlanEdit(op = "add", day = "Legs Z", exercise = "barbell_back_squat"),
            PlanEdit(op = "add", day = "Push A", exercise = "laser_press"),
            PlanEdit(op = "remove", day = "Push A", exercise = "pull_up"),
            PlanEdit(op = "explode"),
            PlanEdit(op = "add", day = "Push A", exercise = "chest_dip"),
        ), ::resolve)
        assertEquals(4, r.skipped.size)
        assertEquals(listOf("barbell_bench_press", "dumbbell_fly", "chest_dip"), ids(r.plan, "Push A"))
    }

    @Test
    fun aPlanKeepsAtLeastOneDay() {
        val one = plan.copy(days = plan.days.take(1))
        val r = PlanEditor.apply(one, listOf(PlanEdit(op = "remove_day", day = "Push A")), ::resolve)
        assertEquals(1, r.plan.days.size)
        assertEquals(1, r.skipped.size)
    }

    @Test
    fun readsTheCoachJsonOrFallsBackToText() {
        val json = "```json\n{\"reply\": \"Added face pulls.\", \"edits\": [{\"op\": \"add\", \"day\": \"Pull A\", \"exercise\": \"face_pull\"}]}\n```"
        val r = parseCoachReply(json)
        assertEquals("Added face pulls.", r.text)
        assertEquals("face_pull", r.edits.single().exercise)

        val plain = parseCoachReply("Rest 2-3 minutes between heavy sets.")
        assertEquals("Rest 2-3 minutes between heavy sets.", plain.text)
        assertTrue(plain.edits.isEmpty())
    }

    @Test
    fun unwrapsMangledJsonAndStripsThinkingBlocks() {
        val mangled = """{": Sounds good - lorem ipsum etc":"Sounds good - lorem ipsum etc"}"""
        val r1 = parseCoachReply(mangled)
        assertEquals("Sounds good - lorem ipsum etc", r1.text)
        assertTrue(r1.edits.isEmpty())

        val altKey = """{"response": "Try incline press", "edits": [{"op": "add", "day": "Push A", "exercise": "incline_dumbbell_press"}]}"""
        val r2 = parseCoachReply(altKey)
        assertEquals("Try incline press", r2.text)
        assertEquals("incline_dumbbell_press", r2.edits.single().exercise)

        val withThink = "<think>internal reasoning about sets</think>\n{\"reply\": \"Great session!\", \"edits\": []}"
        val r3 = parseCoachReply(withThink)
        assertEquals("Great session!", r3.text)
        assertTrue(r3.edits.isEmpty())
    }
}
