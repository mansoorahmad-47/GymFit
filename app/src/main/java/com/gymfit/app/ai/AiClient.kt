package com.gymfit.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class ChatMessage(val role: Role, val content: String) {
    enum class Role { USER, ASSISTANT }
}

/** Everything needed to call one provider. */
data class AiConfig(
    val provider: AiProvider,
    val apiKey: String,
    val model: String,
    val customBaseUrl: String = "",
)

/**
 * Minimal HTTP client for OpenAI, Anthropic, Gemini and OpenAI-compatible APIs.
 * Requests go straight from the device to the provider with the user's own key.
 */
class AiClient(baseHttp: OkHttpClient) {

    private val http = baseHttp.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(240, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    /** Sends [messages] after [system] and returns the model's text reply. */
    suspend fun complete(
        config: AiConfig,
        system: String,
        messages: List<ChatMessage>,
        jsonOutput: Boolean = false,
        maxTokens: Int = 16000,
    ): String = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw AiException("Add your ${config.provider.shortLabel} API key in Settings first.")
        if (config.model.isBlank()) throw AiException("Choose a model for ${config.provider.shortLabel} in Settings.")
        when (config.provider) {
            AiProvider.OPENAI -> openAi(config, OPENAI_BASE, system, messages, jsonOutput, maxTokens, official = true)
            AiProvider.CUSTOM -> openAi(config, customBase(config), system, messages, jsonOutput, maxTokens, official = false)
            AiProvider.ANTHROPIC -> anthropic(config, system, messages, maxTokens)
            AiProvider.GEMINI -> gemini(config, system, messages, jsonOutput, maxTokens)
        }
    }

    /** Model ids the key can use, for the model picker in Settings. */
    suspend fun listModels(provider: AiProvider, apiKey: String, customBaseUrl: String = ""): List<String> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) throw AiException("Enter an API key first.")
            when (provider) {
                AiProvider.OPENAI, AiProvider.CUSTOM -> {
                    val base = if (provider == AiProvider.OPENAI) OPENAI_BASE else customBase(AiConfig(provider, apiKey, "", customBaseUrl))
                    val body = get("$base/models", mapOf("Authorization" to "Bearer $apiKey"))
                    val ids = body["data"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                    if (provider == AiProvider.OPENAI) {
                        ids.filter { id ->
                            (id.startsWith("gpt-") || id.startsWith("o")) &&
                                listOf("audio", "realtime", "transcribe", "tts", "image", "search", "embedding", "moderation")
                                    .none { id.contains(it) }
                        }
                    } else ids
                }
                AiProvider.ANTHROPIC -> {
                    val body = get("$ANTHROPIC_BASE/models?limit=100", anthropicHeaders(apiKey))
                    body["data"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                }
                AiProvider.GEMINI -> {
                    val body = get("$GEMINI_BASE/models?pageSize=200", mapOf("x-goog-api-key" to apiKey))
                    body["models"]?.jsonArray.orEmpty().mapNotNull { m ->
                        val o = m.jsonObject
                        val methods = o["supportedGenerationMethods"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
                        if ("generateContent" !in methods) return@mapNotNull null
                        o["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/")
                    }.filter { it.startsWith("gemini") }
                }
            }.distinct().sortedDescending()
        }

    // ------------------------------------------------------------------ providers

    private fun openAi(
        c: AiConfig, base: String, system: String, messages: List<ChatMessage>,
        jsonOutput: Boolean, maxTokens: Int, official: Boolean,
    ): String {
        val body = buildJsonObject {
            put("model", c.model)
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                messages.forEach { m ->
                    addJsonObject {
                        put("role", if (m.role == ChatMessage.Role.USER) "user" else "assistant")
                        put("content", m.content)
                    }
                }
            }
            if (official) {
                // Reasoning models only accept max_completion_tokens.
                put("max_completion_tokens", maxTokens)
                if (jsonOutput) putJsonObject("response_format") { put("type", "json_object") }
            } else {
                put("max_tokens", maxTokens)
            }
        }
        val res = post("$base/chat/completions", body, mapOf("Authorization" to "Bearer ${c.apiKey}"))
        val choice = res["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw AiException("The AI returned no answer.")
        val text = choice["message"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
        if (text.isNullOrBlank()) {
            val reason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull
            throw AiException(if (reason == "length") "The answer was cut off. Try again or pick a larger model." else "The AI returned an empty answer.")
        }
        return text
    }

    private fun anthropicHeaders(key: String) = mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")

    private fun anthropic(c: AiConfig, system: String, messages: List<ChatMessage>, maxTokens: Int): String {
        val body = buildJsonObject {
            put("model", c.model)
            put("max_tokens", maxTokens)
            put("system", system)
            putJsonArray("messages") {
                mergeTurns(messages).forEach { m ->
                    addJsonObject {
                        put("role", if (m.role == ChatMessage.Role.USER) "user" else "assistant")
                        put("content", m.content)
                    }
                }
            }
        }
        val res = post("$ANTHROPIC_BASE/messages", body, anthropicHeaders(c.apiKey))
        val text = res["content"]?.jsonArray.orEmpty()
            .filter { it.jsonObject["type"]?.jsonPrimitive?.contentOrNull == "text" }
            .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
        if (text.isBlank()) {
            val stop = res["stop_reason"]?.jsonPrimitive?.contentOrNull
            throw AiException(if (stop == "max_tokens") "The answer was cut off. Try again." else "The AI returned an empty answer.")
        }
        return text
    }

    private fun gemini(c: AiConfig, system: String, messages: List<ChatMessage>, jsonOutput: Boolean, maxTokens: Int): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", system) } }
            }
            putJsonArray("contents") {
                mergeTurns(messages).forEach { m ->
                    addJsonObject {
                        put("role", if (m.role == ChatMessage.Role.USER) "user" else "model")
                        putJsonArray("parts") { addJsonObject { put("text", m.content) } }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("maxOutputTokens", maxTokens)
                if (jsonOutput) put("responseMimeType", "application/json")
            }
        }
        val model = c.model.removePrefix("models/")
        val res = post("$GEMINI_BASE/models/$model:generateContent", body, mapOf("x-goog-api-key" to c.apiKey))
        val candidate = res["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
        if (candidate == null) {
            val blocked = res["promptFeedback"]?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
            throw AiException(if (blocked != null) "Gemini blocked the request ($blocked)." else "Gemini returned no answer.")
        }
        val text = candidate["content"]?.jsonObject?.get("parts")?.jsonArray.orEmpty()
            .filter { it.jsonObject["thought"]?.jsonPrimitive?.contentOrNull != "true" }
            .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
        if (text.isBlank()) throw AiException("Gemini returned an empty answer (${candidate["finishReason"]?.jsonPrimitive?.contentOrNull ?: "unknown"}).")
        return text
    }

    /** Anthropic and Gemini need alternating turns starting with the user. */
    private fun mergeTurns(messages: List<ChatMessage>): List<ChatMessage> {
        val out = ArrayList<ChatMessage>()
        for (m in messages) {
            if (out.isEmpty() && m.role != ChatMessage.Role.USER) continue
            val last = out.lastOrNull()
            if (last != null && last.role == m.role) out[out.lastIndex] = last.copy(content = last.content + "\n\n" + m.content)
            else out += m
        }
        return out
    }

    private fun customBase(c: AiConfig): String {
        val base = c.customBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) throw AiException("Set the base URL of your OpenAI-compatible API in Settings (for example https://openrouter.ai/api/v1).")
        if (!base.startsWith("https://") && !base.startsWith("http://")) throw AiException("The base URL must start with https://")
        return base.removeSuffix("/chat/completions")
    }

    // ------------------------------------------------------------------ http

    private fun post(url: String, body: JsonObject, headers: Map<String, String>): JsonObject {
        val req = Request.Builder().url(url).post(body.toString().toRequestBody(jsonType))
        headers.forEach { (k, v) -> req.header(k, v) }
        return execute(req.build())
    }

    private fun get(url: String, headers: Map<String, String>): JsonObject {
        val req = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> req.header(k, v) }
        return execute(req.build())
    }

    private fun execute(request: Request): JsonObject {
        try {
            http.newCall(request).execute().use { res ->
                val text = res.body.string()
                val parsed = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                if (!res.isSuccessful) throw AiException(errorMessage(res.code, parsed, text))
                return parsed ?: throw AiException("Unexpected response from the AI provider.")
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException("Network error: ${e.message ?: "check your connection"}", e)
        }
    }

    private fun errorMessage(code: Int, body: JsonObject?, raw: String): String {
        val err = body?.get("error")
        val detail = when (err) {
            is JsonObject -> err["message"]?.jsonPrimitive?.contentOrNull
            is JsonArray -> err.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            null -> null
            else -> err.jsonPrimitive.contentOrNull
        } ?: body?.get("message")?.jsonPrimitive?.contentOrNull ?: raw.take(200)
        val hint = when (code) {
            401, 403 -> "The API key was rejected. Check it in Settings."
            404 -> "Model or endpoint not found. Pick another model in Settings (tap \"Load models\")."
            429 -> "Rate limit or quota reached. Check your plan/billing with the provider, or wait a moment."
            in 500..599 -> "The provider had a server problem. Try again shortly."
            else -> "Request failed ($code)."
        }
        return if (detail.isBlank()) hint else "$hint\n\n$detail"
    }

    private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()

    companion object {
        const val OPENAI_BASE = "https://api.openai.com/v1"
        const val ANTHROPIC_BASE = "https://api.anthropic.com/v1"
        const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
    }
}
