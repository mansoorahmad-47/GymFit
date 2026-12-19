package com.gymfit.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Account-wide free-model requests, independent of the key's dollar credit limit. */
data class FreeQuota(val remaining: Int, val limit: Int)

/** Only the browser grant and account quota use this API. Coach prompts go through AiClient. */
class OpenRouterApi(http: OkHttpClient) {
    private val client = http.newBuilder()
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun exchange(code: String, verifier: String): String {
        val body = buildJsonObject {
            put("code", code)
            put("code_verifier", verifier)
            put("code_challenge_method", "S256")
        }
        val result = execute(
            Request.Builder().url("$BASE/auth/keys")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build(),
        )
        val key = result["key"] as? JsonPrimitive
        return key?.takeIf { it.isString }?.contentOrNull?.takeIf { value ->
            value.isNotEmpty() && value.all { it.code in 33..126 }
        } ?: throw AiException("OpenRouter did not finish connecting. Please sign in again.")
    }

    suspend fun quota(key: String): FreeQuota? {
        val result = execute(Request.Builder().url("$BASE/key").header("Authorization", "Bearer $key").build())
        val data = result["data"] as? JsonObject ?: return null
        val daily = data["free_model_daily_requests"] as? JsonObject ?: return null
        fun count(field: String) = (daily[field] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 }
        val limit = count("limit") ?: return null
        val remaining = count("remaining") ?: count("used")?.let { limit - it } ?: return null
        return FreeQuota(remaining.coerceIn(0, limit), limit)
    }

    private suspend fun execute(request: Request): JsonObject = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                // The response may contain credentials. Never include its body in an exception.
                if (!response.isSuccessful) throw AiException("OpenRouter request failed.", code = response.code)
                val text = response.body.string()
                runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                    ?: throw AiException("Unexpected OpenRouter response.")
            }
        } catch (_: IOException) {
            throw AiException("Couldn’t reach OpenRouter. Check your internet connection and try again.")
        }
    }

    companion object {
        const val BASE = "https://openrouter.ai/api/v1"
    }
}
