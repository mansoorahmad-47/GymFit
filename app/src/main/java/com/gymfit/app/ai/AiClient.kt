package com.gymfit.app.ai

import com.gymfit.app.data.settings.ModelInputs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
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

class AiException(
    message: String,
    cause: Throwable? = null,
    /** HTTP status of a rejected request, if any. */
    val code: Int? = null,
    /** The provider's own error text, if any. */
    val detail: String = "",
    val canTryAnotherFreeModel: Boolean = false,
) : Exception(message, cause)

data class ChatImageData(val mimeType: String, val base64: String)

data class ChatMessage(
    val role: Role,
    val content: String,
    val images: List<ChatImageData> = emptyList(),
    val audio: List<ChatImageData> = emptyList(),
) {
    enum class Role { USER, ASSISTANT }
}

/** Everything needed to call one provider. */
data class AiConfig(
    val provider: AiProvider,
    val apiKey: String,
    val model: String,
    val customBaseUrl: String = "",
    val freeModel: FreeModel? = null,
    val allowModelDataCollection: Boolean = false,
)

/**
 * Minimal HTTP client for OpenAI, Anthropic, Gemini and OpenAI-compatible APIs.
 * Requests go straight from the device to the provider with the user's own key.
 */
class AiClient(baseHttp: OkHttpClient, private val onFreeRequest: () -> Unit = {}) {

    private val http = baseHttp.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(240, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val freeHttp = http.newBuilder().followRedirects(false).retryOnConnectionFailure(false).build()
    private val catalogHttp = freeHttp.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()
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
        if (config.model.isBlank()) throw AiException("Choose a ${config.provider.shortLabel} model: tap the message field in AI Coach, then tap the model name.")
        when (config.provider) {
            AiProvider.OPENROUTER_FREE -> {
                val picked = config.freeModel
                if (messages.any { it.audio.isNotEmpty() } && picked?.audio != true) {
                    throw AiException("Choose a free model that accepts audio.")
                }
                if (config.model != FREE_ROUTER && (picked == null || picked.id != config.model ||
                    !picked.supportsChat || (!config.allowModelDataCollection && !picked.hasVerifiedPrivateEndpoint))
                ) {
                    throw AiException("Choose a model from the OpenRouter Free list.")
                }
                if (config.freeModel?.images == false && messages.lastOrNull()?.images?.isNotEmpty() == true) {
                    throw AiException("This model only accepts text. Choose a free model marked Photos to send this picture.")
                }
                try {
                    openAi(config, OpenRouterApi.BASE, system, messages, jsonOutput, maxTokens, official = false)
                } catch (e: AiException) {
                    if (e.code == 404 && e.canTryAnotherFreeModel && messages.any { it.images.isNotEmpty() }) {
                        throw AiException(
                            "No route supports this photo request. Choose another Photos model or try a text-only chat.",
                            code = 404, canTryAnotherFreeModel = true,
                        )
                    }
                    throw e
                } finally {
                    onFreeRequest()
                }
            }
            AiProvider.OPENAI -> openAi(config, OPENAI_BASE, system, messages, jsonOutput, maxTokens, official = true)
            AiProvider.CUSTOM -> openAi(config, customBase(config), system, messages, jsonOutput, maxTokens, official = false)
            AiProvider.ANTHROPIC -> anthropic(config, system, messages, maxTokens)
            AiProvider.GEMINI -> gemini(config, system, messages, jsonOutput, maxTokens)
        }
    }

    /** This is a public list. Never attach a user credential or send a billable probe. */
    internal suspend fun listFreeModels(): FreeCatalog = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("${OpenRouterApi.BASE}/models").build()
        try {
            val policies = async { privateOpenRouterModels() }
            val models = catalogHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw AiException("Couldn’t load free models. Try again later.", code = response.code)
                OpenRouterModels.read(response.body.byteStream())
            }
            FreeCatalog(models, policies.await())
        } catch (e: IOException) {
            throw AiException("Couldn’t load free models. Check your connection and try again.", e)
        } catch (e: SerializationException) {
            throw AiException("OpenRouter’s model list couldn’t be read. Try again later.", e)
        }
    }

    private fun privateOpenRouterModels(): Map<String, Set<String>>? {
        val request = Request.Builder().url("${OpenRouterApi.BASE}/endpoints/zdr").build()
        return try {
            catalogHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else OpenRouterModels.readPrivateProviders(response.body.byteStream())
            }
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        } catch (_: AiException) {
            null
        }
    }

    /** Model ids the key can use, for the model picker in Settings. */
    suspend fun listModels(
        provider: AiProvider, apiKey: String, customBaseUrl: String = "",
        onInputs: (String, ModelInputs) -> Unit = { _, _ -> },
    ): List<String> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) throw AiException("Enter an API key first.")
            when (provider) {
                AiProvider.OPENROUTER_FREE -> return@withContext listFreeModels().models.map { it.id } + FREE_ROUTER
                AiProvider.OPENAI, AiProvider.CUSTOM -> {
                    val base = if (provider == AiProvider.OPENAI) OPENAI_BASE else customBase(AiConfig(provider, apiKey, "", customBaseUrl))
                    if (provider == AiProvider.CUSTOM && isAzure(base)) return@withContext azureDeployments(base, apiKey)
                    val body = get(joinUrl(base, "models"), authHeaders(provider, base, apiKey))
                    val ids = body["data"]?.jsonArray.orEmpty().mapNotNull {
                        val id = it.jsonObject["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        ModelInputs.reported(it.jsonObject)?.let { caps -> onInputs(id, caps) }
                        id
                    }
                    if (provider == AiProvider.OPENAI) {
                        ids.filter { id ->
                            (id.startsWith("gpt-") || id.startsWith("o")) &&
                                listOf("realtime", "transcribe", "tts", "image", "search", "embedding", "moderation")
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

    /**
     * Azure's /models lists every model the region offers, and an API key can't list the
     * resource's deployments. So: take the chat-capable models from /models and ask the
     * resource about each one. An undeployed name answers 404 straight away (nothing is
     * billed); a deployed one answers anything else and costs a few tokens.
     */
    private suspend fun azureDeployments(base: String, apiKey: String): List<String> = coroutineScope {
        // Classic URL that already names one deployment: that's the only model.
        Regex("/deployments/([^/?]+)").find(base)?.let { return@coroutineScope listOf(it.groupValues[1]) }
        val headers = authHeaders(AiProvider.CUSTOM, base, apiKey)
        val catalog = get(joinUrl(base, "models"), headers)["data"]?.jsonArray.orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val chat = (o["capabilities"] as? JsonObject)?.get("chat_completion")?.jsonPrimitive?.booleanOrNull
            when {
                chat == false -> null
                chat == null && NON_CHAT.any { id.contains(it, ignoreCase = true) } -> null
                else -> id
            }
        }
        // Portal deployments are usually named after the model without its date suffix.
        val candidates = catalog.flatMap { listOf(it.replace(DATE_SUFFIX, ""), it) }.distinct()
        val limiter = Semaphore(6)
        candidates.map { name ->
            async(Dispatchers.IO) { limiter.withPermit { name.takeIf { isAzureDeployment(base, headers, it) } } }
        }.awaitAll().filterNotNull().sorted()
    }

    private val probeHttp by lazy { http.newBuilder().callTimeout(25, TimeUnit.SECONDS).build() }

    private fun isAzureDeployment(base: String, headers: Map<String, String>, name: String): Boolean {
        val body = buildJsonObject {
            put("model", name)
            putJsonArray("messages") { addJsonObject { put("role", "user"); put("content", "hi") } }
            put("max_completion_tokens", 1)
        }
        val req = Request.Builder().url(joinUrl(base, "chat/completions")).post(body.toString().toRequestBody(jsonType))
        headers.forEach { (k, v) -> req.header(k, v) }
        return try {
            probeHttp.newCall(req.build()).execute().use { res ->
                when (res.code) {
                    404 -> false
                    401, 403 -> throw AiException("The API key was rejected. Check it in Settings.", code = res.code)
                    // 2xx, or 400/429 about the request itself: the deployment exists.
                    else -> res.code < 500
                }
            }
        } catch (e: IOException) {
            false
        }
    }

    // ------------------------------------------------------------------ providers

    /**
     * Chat Completions call. Servers disagree on optional parameters: reasoning models
     * (GPT-5.x, also on Azure) reject `max_tokens` and need `max_completion_tokens`, while
     * some compatible servers only know `max_tokens` or don't support JSON mode. When the
     * server rejects one of these (HTTP 400 naming the parameter), retry without it.
     */
    private suspend fun openAi(
        c: AiConfig, base: String, system: String, messages: List<ChatMessage>,
        jsonOutput: Boolean, maxTokens: Int, official: Boolean,
    ): String {
        val url = joinUrl(base, "chat/completions")
        val headers = authHeaders(c.provider, base, c.apiKey)
        val free = c.provider == AiProvider.OPENROUTER_FREE
        var tokenParam: String? = if (free) "max_tokens" else "max_completion_tokens"
        var jsonMode = jsonOutput && (!free || c.freeModel?.supportsJson != false)
        var includeImages = !free || c.freeModel?.images != false
        var res: JsonObject? = null
        while (res == null) {
            try {
                val body = openAiBody(c, system, messages, maxTokens, tokenParam, jsonMode, includeImages)
                res = post(url, body, headers, if (free) freeHttp else http)
            } catch (e: AiException) {
                val detail = e.detail.lowercase()
                when {
                    e.code == 400 && includeImages && messages.any { it.images.isNotEmpty() } && isMultimodalUnsupportedError(detail) -> {
                        val latestHasImages = messages.lastOrNull()?.images?.isNotEmpty() == true
                        if (latestHasImages) {
                            if (free) throw AiException("Choose another free model marked Photos to send pictures.", cause = e, code = e.code)
                            throw AiException(
                                "${c.model} doesn't support images on this server. Switch to a vision model (like GPT-5, Claude, or Gemini) to send photos, or remove the photo to chat with text.",
                                cause = e,
                                code = e.code,
                                detail = e.detail,
                            )
                        }
                        includeImages = false
                    }
                    e.code != 400 || official -> throw e
                    !free && tokenParam != null && tokenParam in detail ->
                        tokenParam = if (tokenParam == "max_completion_tokens") "max_tokens" else null
                    jsonMode && "response_format" in detail -> jsonMode = false
                    else -> throw e
                }
            }
        }
        val choice = res["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw AiException("The AI returned no answer.")
        val text = choice["message"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
        if (text.isNullOrBlank()) {
            val reason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull
            throw AiException(if (reason == "length") "The answer was cut off. Try again or pick a larger model." else "The AI returned an empty answer.")
        }
        return text
    }

    private fun isMultimodalUnsupportedError(detail: String): Boolean =
        "multimodal" in detail ||
            "image_url" in detail ||
            "does not support image" in detail ||
            "not support image" in detail ||
            "images are not supported" in detail ||
            "cannot read image" in detail ||
            ("vision" in detail && ("not" in detail || "unsupported" in detail || "disable" in detail))

    private fun ChatMessage.mediaPrompt() = content.ifBlank {
        if (audio.isEmpty()) IMAGE_FALLBACK_PROMPT else "Please analyze the attached media."
    }

    private fun openAiBody(
        c: AiConfig, system: String, messages: List<ChatMessage>,
        maxTokens: Int, tokenParam: String?, jsonMode: Boolean, includeImages: Boolean = true,
    ): JsonObject =
        buildJsonObject {
            put("model", c.model)
            if (c.provider == AiProvider.OPENROUTER_FREE) {
                // These restrictions also apply on every compatibility retry.
                putJsonObject("provider") {
                    put("data_collection", if (c.allowModelDataCollection) "allow" else "deny")
                    if (!c.allowModelDataCollection) {
                        put("zdr", true)
                        val providers = c.freeModel?.privateProviders.orEmpty()
                        if (providers.isNotEmpty()) putJsonArray("only") {
                            providers.forEach { add(JsonPrimitive(it)) }
                        }
                    }
                    putJsonObject("max_price") {
                        put("prompt", 0)
                        put("completion", 0)
                        put("request", 0)
                        put("image", 0)
                    }
                }
            }
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                messages.forEach { m ->
                    addJsonObject {
                        put("role", if (m.role == ChatMessage.Role.USER) "user" else "assistant")
                        if (m.images.isEmpty() && m.audio.isEmpty()) {
                            put("content", m.content)
                        } else if (!includeImages && m.audio.isEmpty()) {
                            val note = if (m.images.size == 1) {
                                "[Attached image omitted — current model is text-only]"
                            } else {
                                "[${m.images.size} attached images omitted — current model is text-only]"
                            }
                            put("content", listOf(m.content.trim(), note).filter { it.isNotBlank() }.joinToString("\n"))
                        } else {
                            putJsonArray("content") {
                                addJsonObject {
                                    put("type", "text")
                                    put("text", m.mediaPrompt())
                                }
                                m.audio.forEach { clip ->
                                    addJsonObject {
                                        put("type", "input_audio")
                                        putJsonObject("input_audio") {
                                            put("format", if (clip.mimeType == "audio/wav") "wav" else "mp3")
                                            put("data", clip.base64)
                                        }
                                    }
                                }
                                if (includeImages) m.images.forEach { img ->
                                    addJsonObject {
                                        put("type", "image_url")
                                        putJsonObject("image_url") {
                                            put("url", "data:${img.mimeType};base64,${img.base64}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (tokenParam != null) put(tokenParam, maxTokens)
            if (jsonMode) putJsonObject("response_format") { put("type", "json_object") }
        }

    private fun anthropicHeaders(key: String) = mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")

    private suspend fun anthropic(c: AiConfig, system: String, messages: List<ChatMessage>, maxTokens: Int): String {
        val body = buildJsonObject {
            put("model", c.model)
            put("max_tokens", maxTokens)
            put("system", system)
            putJsonArray("messages") {
                mergeTurns(messages).forEach { m ->
                    addJsonObject {
                        put("role", if (m.role == ChatMessage.Role.USER) "user" else "assistant")
                        if (m.images.isEmpty() && m.audio.isEmpty()) {
                            put("content", m.content)
                        } else {
                            putJsonArray("content") {
                                m.images.forEach { img ->
                                    addJsonObject {
                                        put("type", "image")
                                        putJsonObject("source") {
                                            put("type", "base64")
                                            put("media_type", img.mimeType)
                                            put("data", img.base64)
                                        }
                                    }
                                }
                                addJsonObject {
                                    put("type", "text")
                                    put("text", m.mediaPrompt())
                                }
                            }
                        }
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

    private suspend fun gemini(c: AiConfig, system: String, messages: List<ChatMessage>, jsonOutput: Boolean, maxTokens: Int): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", system) } }
            }
            putJsonArray("contents") {
                mergeTurns(messages).forEach { m ->
                    addJsonObject {
                        put("role", if (m.role == ChatMessage.Role.USER) "user" else "model")
                        putJsonArray("parts") {
                            addJsonObject { put("text", m.mediaPrompt()) }
                            (m.images + m.audio).forEach { img ->
                                addJsonObject {
                                    putJsonObject("inlineData") {
                                        put("mimeType", img.mimeType)
                                        put("data", img.base64)
                                    }
                                }
                            }
                        }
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
            if (last != null && last.role == m.role) {
                val mergedText = listOf(last.content, m.content).filter { it.isNotBlank() }.joinToString("\n\n")
                out[out.lastIndex] = last.copy(content = mergedText, images = last.images + m.images, audio = last.audio + m.audio)
            } else out += m
        }
        return out
    }

    private fun customBase(c: AiConfig): String {
        val base = c.customBaseUrl.trim()
        if (base.isEmpty()) throw AiException("Set the base URL of your OpenAI-compatible API in Settings (for example https://openrouter.ai/api/v1).")
        if (!base.startsWith("https://") && !base.startsWith("http://")) throw AiException("The base URL must start with https://")
        return base
    }

    /** Azure OpenAI authenticates API keys with an `api-key` header; everyone else uses Bearer. */
    private fun authHeaders(provider: AiProvider, base: String, apiKey: String): Map<String, String> =
        if (provider == AiProvider.CUSTOM && isAzure(base)) mapOf("api-key" to apiKey)
        else mapOf("Authorization" to "Bearer $apiKey")

    // ------------------------------------------------------------------ http

    private suspend fun post(url: String, body: JsonObject, headers: Map<String, String>, client: OkHttpClient = http): JsonObject {
        val req = Request.Builder().url(url).post(body.toString().toRequestBody(jsonType))
        headers.forEach { (k, v) -> req.header(k, v) }
        val call = client.newCall(req.build())
        // complete() runs on IO. Cancel only this request when the user stops a reply.
        return kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(runCatching { execute(call, client) })
        }
    }

    private fun get(url: String, headers: Map<String, String>): JsonObject {
        val req = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> req.header(k, v) }
        return execute(http.newCall(req.build()))
    }

    private fun execute(call: okhttp3.Call, client: OkHttpClient = http): JsonObject {
        try {
            call.execute().use { res ->
                val text = res.body.string()
                val parsed = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                if (client === freeHttp) {
                    val error = parsed?.get("error") as? JsonObject
                    if (!res.isSuccessful || error != null) {
                        val code = if (res.isSuccessful) (error?.get("code") as? JsonPrimitive)?.intOrNull ?: 400 else res.code
                        val retry = res.header("Retry-After")
                        if (code == 429) throw openRouterRateLimit(parsed, retry)
                        throw freeRequestError(code, text, retry)
                    }
                }
                if (!res.isSuccessful) {
                    if (isDegradedFunction(res.code, text)) {
                        throw AiException(
                            "The provider has temporarily disabled this model. Choose another model in Settings or try again later.",
                            code = res.code,
                        )
                    }
                    val detail = errorDetail(parsed, text)
                    throw AiException(errorMessage(res.code, detail), code = res.code, detail = detail)
                }
                return parsed ?: throw AiException("Unexpected response from the AI provider.")
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException("Network error: ${e.message ?: "check your connection"}", e)
        }
    }

    private fun isDegradedFunction(code: Int, body: String) =
        code == 400 && body.contains("degraded function cannot be invoked", ignoreCase = true)

    /** Only explicit availability failures can trigger a second model. Never show provider payloads. */
    private fun freeRequestError(code: Int, body: String, retry: String?): AiException {
        val reason = body.lowercase()
        fun failed(message: String, unavailable: Boolean = false, parameter: String = "") =
            AiException(message, code = code, detail = parameter, canTryAnotherFreeModel = unavailable)
        val blocked = "content_policy_violation" in reason || "guardrail" in reason || "moderation" in reason ||
            "content filter" in reason || "refusal" in reason
        val privacy = "privacy" in reason || "data policy" in reason || "data collection" in reason ||
            "zero data retention" in reason
        return when {
            code == 401 -> failed("Your OpenRouter connection expired. Reconnect Free AI in Settings.")
            code == 402 -> failed("OpenRouter blocked this request. Check your account limits.")
            blocked -> failed("OpenRouter or the provider declined this request under its policies.")
            code == 403 -> failed("OpenRouter denied access. Check your account permissions or choose a different model.")
            code in listOf(404, 503) && privacy ->
                failed("No provider matches your data policy. Choose another model or review your OpenRouter privacy settings.")
            isDegradedFunction(code, body) ->
                failed("The model provider’s server is temporarily unavailable. Choose another free model or try later.", true)
            code == 400 && "response_format" in reason ->
                failed("This model doesn’t support JSON mode.", parameter = "response_format")
            code == 400 && isMultimodalUnsupportedError(reason) ->
                failed("This model doesn’t support photos.", parameter = "image_url")
            code == 400 && ("context_length" in reason || "context length" in reason) ->
                failed("This conversation is too long for the selected model. Start a new chat.")
            code == 400 -> failed("The model couldn’t process this request. Try a shorter message or a different model.")
            code == 404 -> failed("No provider currently serves this model for this request. Choose another free model.", true)
            code in 502..504 && !retry.isNullOrBlank() ->
                failed("The provider is busy. Wait before trying again.")
            code in 502..504 ->
                failed("The provider is temporarily unavailable. Try another free model or wait a moment.", true)
            else -> failed("OpenRouter couldn’t complete this request ($code). Try again later.")
        }
    }

    private fun openRouterRateLimit(body: JsonObject?, retryHeader: String?): AiException {
        val metadata = ((body?.get("error") as? JsonObject)?.get("metadata") as? JsonObject)
        fun field(name: String) = (metadata?.get(name) as? JsonPrimitive)?.contentOrNull
        val message = when (field("limit_source")) {
            "upstream_provider_shared_pool" ->
                "The OpenRouter model provider is temporarily rate-limited. Your daily allowance may still be available."
            "openrouter_free_tier_per_minute" ->
                "OpenRouter's per-minute limit was reached. This is separate from your daily allowance."
            "openrouter_free_tier_per_day", "openrouter_free_tier_daily" ->
                "OpenRouter's daily limit for free models was reached."
            else -> "OpenRouter returned a rate-limit error (429) without identifying the limit."
        }
        val delay = sequenceOf(retryHeader, field("retry_after_seconds"))
            .mapNotNull { it?.trim()?.toLongOrNull() }
            .firstOrNull { it in 1..172800 }
        val wait = when {
            delay == null -> "Wait a bit before trying again."
            delay <= 60 -> "Wait at least ${delay}s before trying again."
            else -> "Wait at least ${(delay + 59) / 60} min before trying again."
        }
        // Don't expose the raw upstream error or retry automatically on 429.
        return AiException("$message $wait", code = 429)
    }

    private fun errorDetail(body: JsonObject?, raw: String): String {
        val err = body?.get("error")
        return when (err) {
            is JsonObject -> err["message"]?.jsonPrimitive?.contentOrNull
            is JsonArray -> err.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            null -> null
            else -> err.jsonPrimitive.contentOrNull
        } ?: body?.get("message")?.jsonPrimitive?.contentOrNull ?: raw.take(200)
    }

    private fun errorMessage(code: Int, detail: String): String {
        val hint = when (code) {
            401, 403 -> "The API key was rejected. Check it in Settings."
            404 -> "Model or endpoint not found. Check the model name (on Azure: your deployment name) and base URL in Settings."
            429 -> "Rate limit or quota reached. Check your plan/billing with the provider, or wait a moment."
            in 500..599 -> "The provider had a server problem. Try again shortly."
            else -> "Request failed ($code)."
        }
        return if (detail.isBlank()) hint else "$hint\n\n$detail"
    }

    private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()

    companion object {
        /** Model-name fragments of non-chat models (embeddings, speech, images…). */
        val NON_CHAT = listOf(
            "audio", "realtime", "tts", "transcribe", "image", "embed", "moderation",
            "search", "whisper", "dall", "sora", "davinci", "babbage", "ada-",
        )
        private val DATE_SUFFIX = Regex("-\\d{4}-\\d{2}-\\d{2}$")

        private val AZURE_HOSTS = listOf(".openai.azure.com", ".cognitiveservices.azure.com", ".services.ai.azure.com")

        fun isAzure(url: String): Boolean {
            val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':').lowercase()
            return AZURE_HOSTS.any { host.endsWith(it) }
        }

        /**
         * Appends [path] to a base URL, keeping any query string (Azure's `?api-version=…`)
         * and tolerating a base that already ends in /chat/completions.
         */
        fun joinUrl(base: String, path: String): String {
            val query = base.substringAfter('?', "")
            val root = base.substringBefore('?').trimEnd('/').removeSuffix("/chat/completions").trimEnd('/')
            return "$root/$path" + if (query.isNotEmpty()) "?$query" else ""
        }

        const val OPENAI_BASE = "https://api.openai.com/v1"
        const val ANTHROPIC_BASE = "https://api.anthropic.com/v1"
        const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
        private const val IMAGE_FALLBACK_PROMPT = "Please analyze the attached image(s)."
    }
}
