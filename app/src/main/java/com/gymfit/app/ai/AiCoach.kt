package com.gymfit.app.ai

import com.gymfit.app.core.AppJson
import com.gymfit.app.data.catalog.ExerciseCatalog
import com.gymfit.app.data.methods.WorkoutMethod
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.data.settings.SettingsRepository
import kotlinx.serialization.Serializable

/** What the user asked the AI to build. */
data class PlanRequest(
    val method: WorkoutMethod,
    val goal: String,
    val level: String,
    val equipment: Set<Equipment>,
    val sessionMinutes: Int,
    val exercisesPerDay: Int,
    val priorities: Set<Muscle>,
    val customDays: Int,
    val notes: String,
)

data class GeneratedPlan(val plan: Plan, val skipped: List<String>)

@Serializable
private data class AiPlanDto(
    val name: String = "",
    val method: String = "",
    val notes: String = "",
    val days: List<AiDayDto> = emptyList(),
)

@Serializable
private data class AiDayDto(
    val name: String = "",
    val focus: List<String> = emptyList(),
    val exercises: List<AiExerciseDto> = emptyList(),
)

@Serializable
private data class AiExerciseDto(
    val id: String = "",
    val name: String = "",
    val sets: Int = 3,
    val reps: String = "8-12",
    val rest: Int = 90,
    val note: String = "",
)

/**
 * Turns the user's chosen AI provider into a personal trainer that knows the
 * app's exercise catalog, so every plan it writes maps onto real exercises.
 */
class AiCoach(
    private val client: AiClient,
    private val settings: SettingsRepository,
    private val catalog: ExerciseCatalog,
) {

    suspend fun config(provider: AiProvider? = null): AiConfig {
        val s = settings.current()
        val p = provider ?: s.provider ?: AiProvider.entries.firstOrNull { s.hasKey(it) }
            ?: throw AiException("Connect an AI provider (ChatGPT, Claude or Gemini) in Settings first.")
        val key = settings.apiKey(p) ?: throw AiException("Add your ${p.shortLabel} API key in Settings first.")
        return AiConfig(p, key, s.modelFor(p), s.customBaseUrl)
    }

    /**
     * Fetches the models [provider]'s key can use and remembers them. If no model was
     * chosen yet, picks a sensible default so the user never has to type a model id.
     */
    suspend fun refreshModels(provider: AiProvider): List<String> {
        val key = settings.apiKey(provider) ?: throw AiException("Save your ${provider.shortLabel} API key first.")
        val list = client.listModels(provider, key, settings.current().customBaseUrl)
        settings.update { s ->
            val chosen = s.aiModels[provider.id].orEmpty()
            val models = if (chosen.isBlank() && list.isNotEmpty()) s.aiModels + (provider.id to defaultModel(provider, list)) else s.aiModels
            s.copy(aiModelLists = s.aiModelLists + (provider.id to list), aiModels = models)
        }
        return list
    }

    /** Sends a tiny request to check that the key and model work. */
    suspend fun test(provider: AiProvider): String =
        client.complete(config(provider), "You are a connectivity check.", listOf(ChatMessage(ChatMessage.Role.USER, "Reply with the single word OK.")), maxTokens = 2000)
            .trim().take(60)

    suspend fun generatePlan(req: PlanRequest): GeneratedPlan {
        val days = if (req.method.id == WorkoutMethods.CUSTOM.id) {
            "Design ${req.customDays} training days yourself and name them clearly."
        } else {
            "Use exactly these days, in this order, with these names:\n" + req.method.days.joinToString("\n") { d ->
                "- ${d.name}" + if (d.focus.isNotEmpty()) " (focus: ${d.focus.joinToString { it.id }})" else ""
            }
        }
        val equipment = if (req.equipment.isEmpty() || req.equipment.size == Equipment.entries.size) "Full gym: any equipment."
        else "Only use exercises with this equipment: ${req.equipment.joinToString { it.id }}."
        val user = buildString {
            appendLine("Create a ${req.method.name} workout plan.")
            appendLine("Goal: ${req.goal}. Experience: ${req.level}. About ${req.sessionMinutes} minutes per session, around ${req.exercisesPerDay} exercises per day.")
            appendLine(equipment)
            if (req.priorities.isNotEmpty()) appendLine("Give extra volume to: ${req.priorities.joinToString { it.id }}.")
            if (req.notes.isNotBlank()) appendLine("Notes from the user (injuries, preferences): ${req.notes.trim()}")
            appendLine(days)
            appendLine()
            append(PLAN_SCHEMA)
        }
        val text = client.complete(config(), systemPrompt(), listOf(ChatMessage(ChatMessage.Role.USER, user)), jsonOutput = true)
        return parsePlan(text, req.method.id, "${req.method.name} · AI")
    }

    suspend fun chat(history: List<ChatMessage>): String =
        client.complete(config(), chatPrompt(), history.takeLast(30), maxTokens = 8000)

    /** Asks the AI to turn the conversation so far into a plan. */
    suspend fun planFromChat(history: List<ChatMessage>): GeneratedPlan {
        val ask = ChatMessage(
            ChatMessage.Role.USER,
            "Now create the workout plan we discussed (or the best plan for me if we did not settle on one).\n\n" +
                "Also set \"method\" to one of: ${WorkoutMethods.all.joinToString { it.id }}.\n\n$PLAN_SCHEMA",
        )
        val text = client.complete(config(), systemPrompt(), history.takeLast(30) + ask, jsonOutput = true)
        return parsePlan(text, null, "AI plan")
    }

    // ------------------------------------------------------------------ prompts

    private fun catalogLines(): String = catalog.all.joinToString("\n") { ex ->
        "${ex.id} | ${ex.name} | ${ex.equipment.id} | primary: ${ex.primary.joinToString(",") { it.id }}" +
            if (ex.secondary.isNotEmpty()) " | secondary: ${ex.secondary.joinToString(",") { it.id }}" else ""
    }

    private fun systemPrompt() = """
        You are an experienced strength coach inside the GymFit app. You write safe, effective,
        evidence-based gym programs. You may ONLY use exercises from this catalog, referenced by id:

        id | name | equipment | muscles
        ${catalogLines()}

        Muscle ids: ${Muscle.entries.joinToString { it.id }}.
        Rules: balance pushing and pulling, start each day with compound lifts, then isolation work.
        Pick sets 2-5, reps as a range like "6-8" or "10-15" (or seconds like "30-45s" for holds),
        rest in seconds (60-180). Respect the user's equipment, injuries and time.
    """.trimIndent()

    private fun chatPrompt() = """
        You are a friendly, knowledgeable strength coach inside the GymFit Android app.
        Answer questions about training, exercise technique, programming, recovery and nutrition basics.
        Keep answers short and easy to read on a phone: plain text, short paragraphs or "-" lists, no tables, no markdown headings.
        When you recommend exercises, prefer these (the app has animations and muscle maps for them):
        ${catalog.all.joinToString("; ") { it.name }}.
        When the user wants a plan, ask at most 2-3 quick questions if needed (days per week, goal, equipment,
        injuries), outline it briefly, then tell them to tap "Create plan" to save it into the app.
        You are not a doctor: for pain or medical conditions advise seeing a professional.
    """.trimIndent()

    // ------------------------------------------------------------------ parsing

    private fun parsePlan(text: String, methodId: String?, fallbackName: String): GeneratedPlan {
        val dto = runCatching { AppJson.decodeFromString(AiPlanDto.serializer(), extractJson(text)) }
            .getOrElse { throw AiException("The AI answer was not a valid plan. Try again.", it) }
        val skipped = mutableListOf<String>()
        val days = dto.days.mapIndexedNotNull { i, d ->
            val exercises = d.exercises.mapNotNull { e ->
                val ex = catalog.resolve(e.id.ifBlank { e.name }) ?: catalog.resolve(e.name)
                if (ex == null) {
                    skipped += e.name.ifBlank { e.id }
                    null
                } else PlanExercise(
                    exerciseId = ex.id,
                    sets = e.sets.coerceIn(1, 10),
                    reps = e.reps.ifBlank { ex.reps }.take(16),
                    restSec = e.rest.coerceIn(15, 600),
                    note = e.note.take(200),
                )
            }.distinctBy { it.exerciseId }
            if (exercises.isEmpty() && d.name.isBlank()) null
            else PlanDay(
                name = d.name.ifBlank { "Day ${i + 1}" }.take(40),
                focus = d.focus.mapNotNull { Muscle.fromId(it)?.id }.distinct(),
                exercises = exercises,
            )
        }
        if (days.isEmpty() || days.all { it.exercises.isEmpty() }) throw AiException("The AI did not return any usable exercises. Try again.")
        val method = methodId ?: WorkoutMethods.byId(dto.method)?.id ?: WorkoutMethods.CUSTOM.id
        return GeneratedPlan(
            Plan(
                name = dto.name.ifBlank { fallbackName }.take(60),
                methodId = method,
                days = days,
                source = "ai",
                notes = dto.notes.take(2000),
            ),
            skipped.distinct(),
        )
    }

    private fun extractJson(text: String): String {
        val t = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = t.indexOf('{')
        val end = t.lastIndexOf('}')
        return if (start >= 0 && end > start) t.substring(start, end + 1) else t
    }

    companion object {
        private val SPECIAL_PURPOSE = listOf(
            "audio", "realtime", "tts", "transcribe", "image", "vision", "embed", "moderation",
            "search", "instruct", "preview", "exp", "guard", "whisper", "dall",
        )

        /** The provider's recommended model if available, else the first general-purpose one. */
        fun defaultModel(provider: AiProvider, available: List<String>): String =
            (listOf(provider.defaultModel) + provider.suggestedModels).firstOrNull { it.isNotBlank() && it in available }
                ?: available.firstOrNull { id -> SPECIAL_PURPOSE.none { id.contains(it, ignoreCase = true) } }
                ?: available.first()

        val GOALS = listOf("Build muscle", "Get stronger", "Lose fat", "General fitness")
        val LEVELS = listOf("Beginner", "Intermediate", "Advanced")

        private val PLAN_SCHEMA = """
            Respond with ONLY a JSON object, no other text, in this shape:
            {
              "name": "short plan name",
              "method": "method id",
              "notes": "2-4 sentences: weekly schedule, warm-up, how to progress",
              "days": [
                {
                  "name": "Push A",
                  "focus": ["chest", "front_delts", "triceps"],
                  "exercises": [
                    {"id": "catalog id", "sets": 4, "reps": "6-8", "rest": 120, "note": "optional short cue"}
                  ]
                }
              ]
            }
        """.trimIndent()
    }
}
