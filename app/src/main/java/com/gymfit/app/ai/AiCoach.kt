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
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.SettingsRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.util.concurrent.TimeUnit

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

    private val freeCatalogLock = Mutex()
    private var nextCatalogCheck = 0L

    /** Refresh automatically on first use and hourly. Manual refresh can always retry. */
    suspend fun refreshFreeModels(force: Boolean = false): List<String> = freeCatalogLock.withLock {
        val now = System.currentTimeMillis()
        if (force || now >= nextCatalogCheck) {
            try {
                val models = client.listFreeModels()
                settings.update { it.withFreeModels(models) }
                nextCatalogCheck = now + TimeUnit.HOURS.toMillis(1)
            } catch (e: AiException) {
                // Keep the last verified list, or use OpenRouter's free router on a first launch.
                nextCatalogCheck = now + TimeUnit.SECONDS.toMillis(30)
                if (force) throw e
            }
        }
        settings.current().modelChoices(AiProvider.OPENROUTER_FREE)
    }

    suspend fun config(endpoint: AiEndpoint? = null): AiConfig {
        val s = settings.current()
        val ep = endpoint ?: s.activeEndpoint()
            ?: throw AiException("Connect Free AI or choose a provider in Settings first.")
        val key = settings.apiKey(ep.id) ?: throw AiException(
            if (ep.provider == AiProvider.OPENROUTER_FREE) "Reconnect Free AI in Settings."
            else "Add your ${ep.shortLabel} API key in Settings first.",
        )
        if (ep.provider == AiProvider.OPENROUTER_FREE) {
            refreshFreeModels()
            val latest = settings.current()
            if (s.aiKeys[ep.id] != latest.aiKeys[ep.id]) throw AiException("Your connection changed. Please try again.")
            val model = latest.modelFor(ep)
            return AiConfig(
                ep.provider, key, model, freeModel = latest.freeModel(model),
                allowModelDataCollection = model == latest.freeModelWithCollection && model == s.freeModelWithCollection,
            )
        }
        return AiConfig(ep.provider, key, s.modelFor(ep), ep.baseUrl)
    }

    suspend fun config(provider: AiProvider): AiConfig {
        val s = settings.current()
        val ep = s.endpointById(provider.id) ?: AiEndpoint(
            id = provider.id,
            provider = provider,
            label = provider.label,
            shortLabel = provider.shortLabel,
            baseUrl = if (provider == AiProvider.CUSTOM) s.customBaseUrl else "",
        )
        return config(ep)
    }

    /**
     * Fetches the models [endpoint]'s key can use and remembers them. If no model was
     * chosen yet, picks a sensible default so the user never has to type a model id.
     */
    suspend fun refreshModels(endpoint: AiEndpoint): List<String> {
        if (endpoint.provider == AiProvider.OPENROUTER_FREE) return refreshFreeModels(force = true)
        val key = settings.apiKey(endpoint.id) ?: throw AiException("Save your ${endpoint.shortLabel} API key first.")
        val list = client.listModels(endpoint.provider, key, endpoint.baseUrl)
        settings.update { s ->
            val chosen = s.aiModels[endpoint.id].orEmpty()
            val models = if (chosen.isBlank() && list.isNotEmpty()) s.aiModels + (endpoint.id to defaultModel(endpoint.provider, list)) else s.aiModels
            s.copy(aiModelOptions = s.aiModelOptions + (endpoint.id to list), aiModels = models)
        }
        return list
    }

    suspend fun refreshModels(provider: AiProvider): List<String> {
        val s = settings.current()
        val ep = s.endpointById(provider.id) ?: AiEndpoint(
            id = provider.id,
            provider = provider,
            label = provider.label,
            shortLabel = provider.shortLabel,
            baseUrl = if (provider == AiProvider.CUSTOM) s.customBaseUrl else "",
        )
        return refreshModels(ep)
    }

    /** Sends a tiny request to check that the key and model work. */
    suspend fun test(endpoint: AiEndpoint): String =
        client.complete(config(endpoint), "You are a connectivity check.", listOf(ChatMessage(ChatMessage.Role.USER, "Reply with the single word OK.")), maxTokens = 2000)
            .trim().take(60)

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

    /**
     * One chat turn. The coach sees [plan] (the user's current plan) and may return edits to it,
     * which the caller applies with [PlanEditor].
     */
    suspend fun chat(history: List<ChatMessage>, plan: Plan?): CoachReply {
        val cfg = config()
        // Non-Azure OpenAI-compatible servers (vLLM/NIM/SGLang) often use constrained JSON decoding
        // that corrupts free-form chat into `{": reply": "reply"}`; let them follow the prompt cleanly.
        val useJsonMode = cfg.provider != AiProvider.CUSTOM || AiClient.isAzure(cfg.customBaseUrl)
        val text = client.complete(cfg, chatPrompt(plan), history.takeLast(30), jsonOutput = useJsonMode, maxTokens = 8000)
        return parseCoachReply(text)
    }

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

    private fun describePlan(plan: Plan): String = buildString {
        appendLine("The user's current plan is \"${plan.name}\". Days in order:")
        plan.days.forEachIndexed { i, d ->
            append("${i + 1}. \"${d.name}\"")
            if (d.focus.isNotEmpty()) append(" (focus: ${d.focus.joinToString(", ")})")
            appendLine(if (d.exercises.isEmpty()) ": no exercises yet" else ":")
            d.exercises.forEachIndexed { j, e ->
                val name = catalog.get(e.exerciseId)?.name ?: e.exerciseId
                append("   ${j + 1}) ${e.exerciseId} ($name) ${e.sets} x ${e.reps}, rest ${e.restSec}s")
                appendLine(if (e.note.isNotBlank()) ", note: ${e.note}" else "")
            }
        }
    }

    private fun chatPrompt(plan: Plan?) = buildString {
        appendLine(
            """
            You are a friendly, knowledgeable strength coach inside the GymFit Android app.
            Answer questions about training, exercise technique, programming, recovery and nutrition basics,
            and change the user's workout plan when they ask you to.
            When the user shares photos or screenshots (gym equipment, form checks, workout routines, meal or nutrition info), examine them carefully and give specific, practical advice.
            You are not a doctor: for pain or medical conditions advise seeing a professional.
            """.trimIndent(),
        )
        appendLine()
        if (plan != null) appendLine(describePlan(plan))
        else appendLine("The user has no saved plan yet. If they want one, outline it and tell them to tap \"Create plan from this chat\".")
        appendLine()
        appendLine("Exercise library (id | name | equipment | muscles). Only these exist in the app:")
        appendLine(catalogLines())
        appendLine()
        append(CHAT_SCHEMA)
    }

    // ------------------------------------------------------------------ parsing

    private fun parsePlan(text: String, methodId: String?, fallbackName: String): GeneratedPlan {
        val dto = runCatching { AppJson.decodeFromString(AiPlanDto.serializer(), extractJsonObject(text)) }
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

    companion object {
        private val SPECIAL_PURPOSE = AiClient.NON_CHAT + listOf("vision", "instruct", "preview", "exp", "guard")

        /** The provider's recommended model if available, else the first general-purpose one. */
        fun defaultModel(provider: AiProvider, available: List<String>): String =
            (listOf(provider.defaultModel) + provider.suggestedModels).firstOrNull { it.isNotBlank() && it in available }
                ?: available.firstOrNull { id -> SPECIAL_PURPOSE.none { id.contains(it, ignoreCase = true) } }
                ?: available.first()

        private val CHAT_SCHEMA = """
            Always respond with ONLY a JSON object, no other text: {"reply": "...", "edits": [...]}
            Example: {"reply": "Sounds good! Try 3 sets of 10.", "edits": []}
            - "reply": your message to the user. Plain text that reads well on a phone: short paragraphs or "-" lists,
              no tables, no markdown headings. When you changed the plan, say briefly what you changed.
            - "edits": changes to the user's current plan. Leave it empty ([]) unless the user clearly asks you to
              change their plan (add, remove, replace or swap exercises, change sets/reps/rest, reorder, add, rename or
              remove a day, rename the plan). If it is unclear which day or exercise they mean, ask in "reply" and leave
              "edits" empty. Never describe a change in "reply" that is not in "edits". Use exercise ids from the library
              and day names exactly as in the plan. Respect their equipment and injuries.
            Edit objects ("position" is 1-based; "day": "" in replace/remove/update means every day that has it):
            {"op":"add","day":"Pull A","exercise":"face_pull","sets":3,"reps":"12-15","rest":60,"position":3}
            {"op":"remove","day":"Push A","exercise":"skull_crusher"}
            {"op":"replace","day":"Push A","exercise":"barbell_bench_press","with":"dumbbell_bench_press"}
            {"op":"update","day":"Legs A","exercise":"barbell_back_squat","sets":5,"reps":"5","rest":180}
            {"op":"move","day":"Push A","exercise":"cable_crossover","position":1}
            {"op":"add_day","name":"Arms"}
            {"op":"rename_day","day":"Day 1","name":"Upper A"}
            {"op":"remove_day","day":"Arms"}
            {"op":"rename_plan","name":"My PPL"}
        """.trimIndent()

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
