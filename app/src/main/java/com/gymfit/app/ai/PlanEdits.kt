package com.gymfit.app.ai

import com.gymfit.app.core.AppJson
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * One change the AI coach wants to make to the user's plan.
 * [exercise] and [with] are catalog ids (names also work), [day] is a day name, [position] is 1-based.
 */
@Serializable
data class PlanEdit(
    val op: String = "",
    val day: String = "",
    val exercise: String = "",
    val with: String = "",
    val sets: Int? = null,
    val reps: String? = null,
    val rest: Int? = null,
    val note: String? = null,
    val position: Int? = null,
    val name: String = "",
)

@Serializable
private data class CoachReplyDto(val reply: String = "", val edits: List<PlanEdit> = emptyList())

/** The coach's answer: text for the user plus any plan changes. */
data class CoachReply(val text: String, val edits: List<PlanEdit> = emptyList())

private val THINK_BLOCK = Regex("(?is)<think>.*?</think>")
private val TEXT_KEYS = listOf("reply", "response", "message", "answer", "content", "text", "output", "advice")

private fun stripThinking(text: String): String =
    text.replace(THINK_BLOCK, "").trim().let { t ->
        if (t.startsWith("<think>", ignoreCase = true) && !t.contains("</think>", ignoreCase = true)) "" else t
    }

/** Reads the coach's JSON answer; unwraps alternate/mangled JSON shapes and treats non-JSON as plain text. */
fun parseCoachReply(text: String): CoachReply {
    val cleaned = stripThinking(text)
    val extracted = extractJsonObject(cleaned)
    val dto = runCatching { AppJson.decodeFromString(CoachReplyDto.serializer(), extracted) }.getOrNull()
    if (dto != null && dto.reply.isNotBlank()) {
        return CoachReply(dto.reply.trim(), dto.edits)
    }

    val obj = runCatching { AppJson.parseToJsonElement(extracted) as? JsonObject }.getOrNull()
    if (obj != null) {
        val edits = dto?.edits?.takeIf { it.isNotEmpty() } ?: obj["edits"]?.let { el ->
            runCatching { AppJson.decodeFromJsonElement(ListSerializer(PlanEdit.serializer()), el) }.getOrDefault(emptyList())
        }.orEmpty()
        val namedReply = TEXT_KEYS.firstNotNullOfOrNull { key ->
            val match = obj.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value as? JsonPrimitive
            match?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }
        if (namedReply != null) return CoachReply(namedReply, edits)

        val stringValues = obj.entries
            .filterNot { it.key.equals("edits", ignoreCase = true) }
            .mapNotNull { (_, v) -> (v as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } }
            .distinct()
        if (stringValues.isNotEmpty()) {
            return CoachReply(stringValues.joinToString("\n\n"), edits)
        }
        if (edits.isNotEmpty()) return CoachReply("", edits)
    }

    return CoachReply(cleaned)
}

/** The outermost {...} in [text], without markdown code fences. */
fun extractJsonObject(text: String): String {
    val t = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    val start = t.indexOf('{')
    val end = t.lastIndexOf('}')
    return if (start >= 0 && end > start) t.substring(start, end + 1) else t
}

data class EditResult(val plan: Plan, val applied: List<String>, val skipped: List<String>)

/** Applies [PlanEdit]s to a plan, describing every change in plain words. Edits it cannot match safely are skipped. */
object PlanEditor {

    private const val MAX_EDITS = 40

    fun apply(plan: Plan, edits: List<PlanEdit>, resolve: (String) -> Exercise?): EditResult {
        var current = plan
        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        for (edit in edits.take(MAX_EDITS)) {
            val out = Step(current, resolve).run(edit)
            current = out.plan
            applied += out.applied
            skipped += out.skipped
        }
        return EditResult(current, applied, skipped)
    }

    private class Step(var plan: Plan, val resolve: (String) -> Exercise?) {
        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        fun run(e: PlanEdit): Step {
            when (e.op.trim().lowercase()) {
                "add" -> add(e)
                "remove" -> remove(e)
                "replace", "swap" -> replace(e)
                "update", "change", "edit" -> update(e)
                "move" -> move(e)
                "add_day" -> addDay(e)
                "rename_day" -> renameDay(e)
                "remove_day" -> removeDay(e)
                "rename_plan" -> renamePlan(e)
                else -> skipped += "unknown change \"${e.op}\""
            }
            return this
        }

        // ------------------------------------------------------------ exercises

        private fun add(e: PlanEdit) {
            val day = findDay(e.day) ?: return skipDay(e.day)
            val ex = exercise(e.exercise) ?: return
            if (day.exercises.any { it.exerciseId == ex.id }) {
                skipped += "${ex.name} is already on ${day.name}"
                return
            }
            val entry = PlanExercise(
                exerciseId = ex.id,
                sets = sets(e.sets) ?: ex.sets,
                reps = reps(e.reps) ?: ex.reps,
                restSec = rest(e.rest) ?: ex.restSec,
                note = e.note?.trim()?.take(200).orEmpty(),
            )
            val list = day.exercises.toMutableList()
            list.add(index(e.position, list.size + 1) ?: list.size, entry)
            setDay(day.copy(exercises = list))
            applied += "Added ${ex.name} to ${day.name} (${entry.sets} × ${pretty(entry.reps)})"
        }

        private fun remove(e: PlanEdit) {
            val ex = exercise(e.exercise) ?: return
            val days = daysWith(e.day, ex) ?: return
            for (d in days) {
                setDay(d.copy(exercises = d.exercises.filterNot { it.exerciseId == ex.id }))
                applied += "Removed ${ex.name} from ${d.name}"
            }
        }

        private fun replace(e: PlanEdit) {
            val old = exercise(e.exercise) ?: return
            val new = exercise(e.with) ?: return
            if (old.id == new.id) return
            val days = daysWith(e.day, old) ?: return
            for (d in days) {
                if (d.exercises.any { it.exerciseId == new.id }) {
                    skipped += "${new.name} is already on ${d.name}"
                    continue
                }
                setDay(d.copy(exercises = d.exercises.map { pe ->
                    if (pe.exerciseId != old.id) pe else pe.copy(
                        exerciseId = new.id,
                        sets = sets(e.sets) ?: pe.sets,
                        reps = reps(e.reps) ?: pe.reps,
                        restSec = rest(e.rest) ?: pe.restSec,
                        note = e.note?.trim()?.take(200) ?: "",
                    )
                }))
                applied += "Replaced ${old.name} with ${new.name} on ${d.name}"
            }
        }

        private fun update(e: PlanEdit) {
            val ex = exercise(e.exercise) ?: return
            val days = daysWith(e.day, ex) ?: return
            val s = sets(e.sets)
            val r = reps(e.reps)
            val rs = rest(e.rest)
            val note = e.note?.trim()?.take(200)
            if (s == null && r == null && rs == null && note == null) {
                skipped += "no new sets, reps or rest for ${ex.name}"
                return
            }
            for (d in days) {
                var after: PlanExercise? = null
                setDay(d.copy(exercises = d.exercises.map { pe ->
                    if (pe.exerciseId != ex.id) pe
                    else pe.copy(sets = s ?: pe.sets, reps = r ?: pe.reps, restSec = rs ?: pe.restSec, note = note ?: pe.note).also { after = it }
                }))
                after?.let { applied += "Changed ${ex.name} on ${d.name}: ${it.sets} × ${pretty(it.reps)}, rest ${clock(it.restSec)}" }
            }
        }

        private fun move(e: PlanEdit) {
            val ex = exercise(e.exercise) ?: return
            val days = daysWith(e.day, ex) ?: return
            if (days.size != 1) {
                skipped += "say which day to reorder ${ex.name} on"
                return
            }
            val d = days.single()
            val list = d.exercises.toMutableList()
            val from = list.indexOfFirst { it.exerciseId == ex.id }
            val to = index(e.position, list.size) ?: return run { skipped += "no position for ${ex.name}" }
            if (from == to) return
            list.add(to, list.removeAt(from))
            setDay(d.copy(exercises = list))
            applied += "Moved ${ex.name} to number ${to + 1} on ${d.name}"
        }

        // ------------------------------------------------------------ days and plan

        private fun addDay(e: PlanEdit) {
            val name = e.name.ifBlank { e.day }.trim().take(40)
            if (name.isBlank()) return run { skipped += "a new day needs a name" }
            if (findDay(name) != null) return run { skipped += "there is already a day called $name" }
            plan = plan.copy(days = plan.days + PlanDay(name = name))
            applied += "Added day $name"
        }

        private fun renameDay(e: PlanEdit) {
            val d = findDay(e.day) ?: return skipDay(e.day)
            val name = e.name.trim().take(40)
            if (name.isBlank() || name == d.name) return
            setDay(d.copy(name = name))
            applied += "Renamed ${d.name} to $name"
        }

        private fun removeDay(e: PlanEdit) {
            val d = findDay(e.day) ?: return skipDay(e.day)
            if (plan.days.size <= 1) return run { skipped += "a plan needs at least one day" }
            plan = plan.copy(days = plan.days.filterNot { it.id == d.id })
            applied += "Removed day ${d.name}"
        }

        private fun renamePlan(e: PlanEdit) {
            val name = e.name.trim().take(60)
            if (name.isBlank() || name == plan.name) return
            plan = plan.copy(name = name)
            applied += "Renamed the plan to $name"
        }

        // ------------------------------------------------------------ helpers

        private fun exercise(ref: String): Exercise? {
            if (ref.isBlank()) return null.also { skipped += "an exercise was not named" }
            return resolve(ref.trim()) ?: null.also { skipped += "\"$ref\" is not in the exercise library" }
        }

        /** The days to change: the named day (which must contain [ex]), or every day that has [ex]. */
        private fun daysWith(dayRef: String, ex: Exercise): List<PlanDay>? {
            if (dayRef.isNotBlank()) {
                val d = findDay(dayRef) ?: return null.also { skipDay(dayRef) }
                if (d.exercises.none { it.exerciseId == ex.id }) return null.also { skipped += "${ex.name} is not on ${d.name}" }
                return listOf(d)
            }
            val days = plan.days.filter { d -> d.exercises.any { it.exerciseId == ex.id } }
            return days.ifEmpty { null.also { skipped += "${ex.name} is not in the plan" } }
        }

        private fun findDay(ref: String): PlanDay? {
            val r = ref.trim()
            if (r.isBlank()) return null
            plan.days.firstOrNull { it.id == r || it.name.equals(r, ignoreCase = true) }?.let { return it }
            val key = norm(r)
            plan.days.firstOrNull { norm(it.name) == key }?.let { return it }
            Regex("^day(\\d+)$").find(key)?.let { m -> plan.days.getOrNull(m.groupValues[1].toInt() - 1)?.let { return it } }
            return plan.days.filter { norm(it.name).contains(key) || key.contains(norm(it.name)) }.singleOrNull()
        }

        private fun setDay(day: PlanDay) {
            plan = plan.copy(days = plan.days.map { if (it.id == day.id) day else it })
        }

        private fun skipDay(ref: String) {
            skipped += if (ref.isBlank()) "no day was named" else "there is no day called $ref"
        }
    }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun sets(v: Int?) = v?.coerceIn(1, 10)

    private fun rest(v: Int?) = v?.coerceIn(0, 600)

    private fun reps(v: String?) = v?.trim()?.replace('–', '-')?.replace('—', '-')?.take(16)?.ifBlank { null }

    /** 1-based [position] to a list index in 0 until [size], or null. */
    private fun index(position: Int?, size: Int) = position?.let { (it - 1).coerceIn(0, (size - 1).coerceAtLeast(0)) }

    private fun pretty(reps: String) = reps.replace('-', '–')

    private fun clock(sec: Int) = "${sec / 60}:${"%02d".format(sec % 60)}"
}
