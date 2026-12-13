package com.gymfit.app

import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiConfig
import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.ChatMessage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Request format for OpenAI-compatible servers, checked against fake servers (no network). */
class AiClientTest {

    private class FakeServer(private val handler: (JsonObject) -> Pair<Int, String>) : Interceptor {
        val requests = mutableListOf<Pair<Request, JsonObject>>()

        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val buf = Buffer().also { req.body?.writeTo(it) }
            val body = Json.parseToJsonElement(buf.readUtf8()).jsonObject
            requests += req to body
            val (code, text) = handler(body)
            return Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code == 200) "OK" else "Bad Request")
                .body(text.toResponseBody("application/json".toMediaType()))
                .build()
        }
    }

    private val ok = 200 to """{"choices":[{"message":{"role":"assistant","content":"OK"},"finish_reason":"stop"}]}"""
    private fun rejected(param: String) =
        400 to """{"error":{"message":"Unsupported parameter: '$param' is not supported with this model.","type":"invalid_request_error","param":"$param"}}"""

    private fun call(server: FakeServer, provider: AiProvider, baseUrl: String = "", json: Boolean = false): String {
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val config = AiConfig(provider, apiKey = "test-key", model = "gpt-5.1-mini", customBaseUrl = baseUrl)
        return runBlocking { client.complete(config, "system", listOf(ChatMessage(ChatMessage.Role.USER, "hi")), jsonOutput = json) }
    }

    @Test
    fun azureReasoningModelGetsMaxCompletionTokensAndApiKeyHeader() {
        // Azure + GPT-5.x rejects max_tokens.
        val server = FakeServer { body -> if ("max_tokens" in body) rejected("max_tokens") else ok }
        val reply = call(server, AiProvider.CUSTOM, "https://my-res.openai.azure.com/openai/v1/", json = true)

        assertEquals("OK", reply)
        assertEquals(1, server.requests.size)
        val (req, body) = server.requests.single()
        assertEquals("https://my-res.openai.azure.com/openai/v1/chat/completions", req.url.toString())
        assertEquals("test-key", req.header("api-key"))
        assertNull(req.header("Authorization"))
        assertTrue("max_completion_tokens" in body)
        assertTrue("response_format" in body)
    }

    @Test
    fun olderServerFallsBackToMaxTokens() {
        val server = FakeServer { body -> if ("max_completion_tokens" in body) rejected("max_completion_tokens") else ok }
        assertEquals("OK", call(server, AiProvider.CUSTOM, "https://openrouter.ai/api/v1"))

        assertEquals(2, server.requests.size)
        val retry = server.requests.last()
        assertTrue("max_tokens" in retry.second)
        assertFalse("max_completion_tokens" in retry.second)
        assertEquals("Bearer test-key", retry.first.header("Authorization"))
    }

    @Test
    fun serverWithoutJsonModeRetriesWithoutIt() {
        val server = FakeServer { body -> if ("response_format" in body) rejected("response_format") else ok }
        assertEquals("OK", call(server, AiProvider.CUSTOM, "https://api.groq.com/openai/v1", json = true))
        assertEquals(2, server.requests.size)
        assertFalse("response_format" in server.requests.last().second)
    }

    @Test
    fun unrelatedErrorsAreNotRetried() {
        val server = FakeServer { 400 to """{"error":{"message":"Invalid value for 'messages'."}}""" }
        try {
            call(server, AiProvider.CUSTOM, "https://example.com/v1")
            fail("expected an error")
        } catch (e: AiException) {
            assertEquals(400, e.code)
            assertTrue(e.message!!.contains("Invalid value"))
        }
        assertEquals(1, server.requests.size)
    }

    @Test
    fun officialOpenAiUsesMaxCompletionTokens() {
        val server = FakeServer { ok }
        call(server, AiProvider.OPENAI, json = true)
        val (req, body) = server.requests.single()
        assertEquals("https://api.openai.com/v1/chat/completions", req.url.toString())
        assertTrue("max_completion_tokens" in body)
        assertFalse("max_tokens" in body)
    }

    @Test
    fun joinUrlKeepsAzureQueryAndStripsEndpoint() {
        assertEquals(
            "https://r.openai.azure.com/openai/deployments/mini/chat/completions?api-version=2025-04-01-preview",
            AiClient.joinUrl("https://r.openai.azure.com/openai/deployments/mini/chat/completions?api-version=2025-04-01-preview", "chat/completions"),
        )
        assertEquals("https://openrouter.ai/api/v1/models", AiClient.joinUrl("https://openrouter.ai/api/v1/", "models"))
        assertTrue(AiClient.isAzure("https://r.cognitiveservices.azure.com/openai/v1"))
        assertFalse(AiClient.isAzure("https://openrouter.ai/api/v1"))
    }
}
