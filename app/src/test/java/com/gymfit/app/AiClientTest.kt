package com.gymfit.app

import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiConfig
import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.ChatImageData
import com.gymfit.app.ai.ChatMessage
import com.gymfit.app.ai.FREE_ROUTER
import com.gymfit.app.ai.FreeModel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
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
import java.util.concurrent.CopyOnWriteArrayList

/** Request format for OpenAI-compatible servers, checked against fake servers (no network). */
class AiClientTest {

    private class FakeServer(private val handler: (JsonObject) -> Pair<Int, String>) : Interceptor {
        val requests = CopyOnWriteArrayList<Pair<Request, JsonObject>>()

        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val buf = Buffer().also { req.body?.writeTo(it) }
            val body = Json.parseToJsonElement(buf.readUtf8().ifEmpty { "{}" }).jsonObject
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
    fun freeCoachEnforcesZeroPricesAndPrivacyEvenWhenRetrying() {
        val server = FakeServer { body -> if ("response_format" in body) rejected("response_format") else ok }
        var refreshes = 0
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build()) { refreshes++ }
        val config = AiConfig(AiProvider.OPENROUTER_FREE, "test", FREE_ROUTER, "https://other.example")
        val messages = listOf(ChatMessage(ChatMessage.Role.USER, "Help me plan a workout"))
        val text = runBlocking { client.complete(config, "coach", messages, jsonOutput = true) }
        assertEquals("OK", text)
        assertEquals(1, refreshes)
        assertEquals(2, server.requests.size)
        for ((request, body) in server.requests) {
            assertEquals("https://openrouter.ai/api/v1/chat/completions", request.url.toString())
            assertEquals("Bearer test", request.header("Authorization"))
            assertEquals("\"openrouter/free\"", body["model"].toString())
            assertFalse("models" in body)
            assertEquals("\"deny\"", body["provider"]!!.jsonObject["data_collection"].toString())
            assertEquals(Json.parseToJsonElement("""{"prompt":0,"completion":0,"request":0,"image":0}"""),
                body["provider"]!!.jsonObject["max_price"])
        }
    }

    @Test
    fun freeCoachExplainsPhotoProviderThrottleWithoutExposingUpstreamPayload() {
        val server = FakeServer {
            429 to """{"error":{"message":"Private text","metadata":{"limit_source":"upstream_provider_shared_pool","retry_after_seconds":45,"raw":"Private payload"}}}"""
        }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val photo = ChatMessage(ChatMessage.Role.USER, "Describe this", listOf(ChatImageData("image/jpeg", "YWJj")))
        try {
            runBlocking {
                client.complete(AiConfig(AiProvider.OPENROUTER_FREE, "test", FREE_ROUTER), "coach", listOf(photo))
            }
            fail("expected a provider throttle")
        } catch (e: AiException) {
            assertEquals(429, e.code)
            assertTrue(e.message.orEmpty().contains("model provider"))
            assertTrue(e.message.orEmpty().contains("45s"))
            assertFalse(e.message.orEmpty().contains("Private"))
        }
        val request = server.requests.single().second
        assertTrue(request["messages"].toString().contains("image_url"))
        assertEquals("0", request["provider"]!!.jsonObject["max_price"]!!.jsonObject["image"].toString())
    }

    @Test
    fun freeCoachDistinguishesThePerMinuteLimitFromDailyQuota() {
        val server = FakeServer {
            429 to """{"error":{"metadata":{"limit_source":"openrouter_free_tier_per_minute"}}}"""
        }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        try {
            runBlocking {
                client.complete(AiConfig(AiProvider.OPENROUTER_FREE, "test", FREE_ROUTER), "coach", emptyList())
            }
            fail("expected a per-minute throttle")
        } catch (e: AiException) {
            assertEquals(429, e.code)
            assertTrue(e.message.orEmpty().contains("per-minute"))
        }
        assertEquals(1, server.requests.size)
    }

    @Test
    fun freeCoachRejectsPaidModelsAndNeverFallsBackWhenRateLimited() {
        val server = FakeServer { 429 to """{"error":{"message":"Please upgrade"}}""" }
        var refreshes = 0
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build()) { refreshes++ }
        val provider = AiProvider.OPENROUTER_FREE
        for (model in listOf("paid/model", "unlisted/model:free", FREE_ROUTER)) {
            try {
                runBlocking { client.complete(AiConfig(provider, "test", model), "coach", emptyList()) }
                fail("expected failure")
            } catch (e: AiException) {
                if (model == FREE_ROUTER) assertEquals(429, e.code)
            }
        }
        assertEquals(1, server.requests.size)
        assertEquals(1, refreshes)
    }

    @Test
    fun freeDiscoveryUsesPublicCatalogWithoutSendingCredentials() {
        val server = FakeServer {
            200 to """{"data":[{"id":"test/photo:free","name":"Test","pricing":{"prompt":"0","completion":"0"},
                "architecture":{"input_modalities":["text","image"],"output_modalities":["text"]}}]}"""
        }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        assertEquals(listOf("test/photo:free", FREE_ROUTER), runBlocking {
            client.listModels(AiProvider.OPENROUTER_FREE, "secret", "https://other.example")
        })
        val requests = server.requests.map { it.first }
        // The two independent lookups run concurrently. Require each URL exactly once in either order.
        assertEquals(
            listOf("https://openrouter.ai/api/v1/endpoints/zdr", "https://openrouter.ai/api/v1/models"),
            requests.map { it.url.toString() }.sorted(),
        )
        requests.forEach { request ->
            assertEquals("GET", request.method)
            assertNull(request.header("Authorization"))
        }
    }

    @Test
    fun selectedFreeModelGetsPhotosOnlyIfItCanReadThem() {
        val server = FakeServer { ok }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val photo = ChatMessage(ChatMessage.Role.USER, "What machine is this?", listOf(ChatImageData("image/jpeg", "TEST")))
        val text = ChatMessage(ChatMessage.Role.USER, "Give me a warmup.")
        val model = FreeModel("example/chat:free", "Test", images = false, privateProviders = setOf("test/private"))
        val config = AiConfig(AiProvider.OPENROUTER_FREE, "key", model.id, freeModel = model)
        try {
            runBlocking { client.complete(config, "coach", listOf(photo)) }
            fail("Text-only model should reject an attached photo locally")
        } catch (e: AiException) {
            assertTrue(e.message!!.contains("Photos"))
        }
        assertTrue(server.requests.isEmpty())
        runBlocking {
            client.complete(config, "coach", listOf(photo, text))
            client.complete(config.copy(freeModel = model.copy(images = true)), "coach", listOf(photo))
        }
        assertEquals(2, server.requests.size)
        assertFalse(server.requests.first().second.toString().contains("image_url"))
        assertTrue(server.requests.last().second.toString().contains("image_url"))
        server.requests.forEach { (_, body) ->
            assertEquals("\"example/chat:free\"", body["model"].toString())
            assertEquals("0", body["provider"]!!.jsonObject["max_price"]!!.jsonObject["image"].toString())
            assertEquals("\"deny\"", body["provider"]!!.jsonObject["data_collection"].toString())
        }
    }

    @Test
    fun explicitDataOptInAppliesToNamedAndAutomaticButNeverAllowsCharges() {
        val server = FakeServer { ok }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val named = FreeModel("example/named:free", "Named", images = true, privateProviders = setOf("test/private"))
        for (model in listOf(named, FreeModel.automatic)) {
            for (enabled in listOf(false, true)) {
                val config = AiConfig(AiProvider.OPENROUTER_FREE, "key", model.id, freeModel = model, allowModelDataCollection = enabled)
                runBlocking { client.complete(config, "coach", listOf(ChatMessage(ChatMessage.Role.USER, "hi"))) }
                val provider = server.requests.last().second["provider"]!!.jsonObject
                assertEquals(if (enabled) "\"allow\"" else "\"deny\"", provider["data_collection"].toString())
                assertEquals(if (enabled) null else "true", provider["zdr"]?.toString())
                if (!enabled && model == named) assertEquals("[\"test/private\"]", provider["only"].toString())
                else assertNull(provider["only"])
                val prices = provider["max_price"]!!.jsonObject
                for (field in listOf("prompt", "completion", "request", "image")) assertEquals("0", prices[field].toString())
            }
        }
    }

    @Test
    fun degradedProvider400ExplainsOutageWithoutLeakingProviderDetails() {
        val server = FakeServer {
            400 to """{"status":400,"title":"Bad Request","detail":"Function id 'private-id': DEGRADED function cannot be invoked"}"""
        }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        try {
            runBlocking {
                client.complete(AiConfig(AiProvider.OPENROUTER_FREE, "key", FREE_ROUTER), "coach", emptyList())
            }
            fail("Expected provider outage")
        } catch (e: AiException) {
            assertEquals(400, e.code)
            assertTrue(e.message.orEmpty().contains("server is temporarily unavailable"))
            assertFalse(e.message.orEmpty().contains("private-id"))
        }
        assertEquals(1, server.requests.size)
    }

    @Test
    fun stoppingAReplyCancelsTheNetworkCall() = runBlocking {
        val started = CompletableDeferred<okhttp3.Call>()
        val client = AiClient(OkHttpClient.Builder().addInterceptor { chain ->
            val call = chain.call()
            started.complete(call)
            val deadline = System.nanoTime() + 5_000_000_000L
            while (!call.isCanceled() && System.nanoTime() < deadline) Thread.sleep(10)
            throw java.io.IOException("stopped")
        }.build())
        val request = launch {
            client.complete(AiConfig(AiProvider.OPENAI, "key", "model"), "coach", emptyList())
        }
        val call = withTimeout(5000) { started.await() }
        request.cancelAndJoin()
        assertTrue(call.isCanceled())
    }

    @Test
    fun mixedMediaUsesCompatibleContentPartsAndGeminiInlineData() {
        val message = ChatMessage(ChatMessage.Role.USER, "",
            images = listOf(ChatImageData("image/jpeg", "PHOTO")),
            audio = listOf(ChatImageData("audio/mpeg", "CLIP")))
        val server = FakeServer { ok }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        runBlocking {
            client.complete(AiConfig(AiProvider.CUSTOM, "key", "nano-omni", "https://example.com/v1"), "coach", listOf(message))
        }
        val body = server.requests.single().second.toString()
        assertTrue("image_url" in body && "PHOTO" in body)
        assertTrue("input_audio" in body && "mp3" in body && "CLIP" in body)
        val gemini = FakeServer { 200 to """{"candidates":[{"content":{"parts":[{"text":"OK"}]}}]}""" }
        runBlocking {
            AiClient(OkHttpClient.Builder().addInterceptor(gemini).build())
                .complete(AiConfig(AiProvider.GEMINI, "key", "gemini-test"), "coach", listOf(message))
        }
        val parts = gemini.requests.single().second.toString()
        assertTrue("inlineData" in parts && "audio/mpeg" in parts && "CLIP" in parts && "PHOTO" in parts)
    }

    @Test
    fun customNemotronOutageHidesFunctionIdAndDoesNotRetry() {
        val server = FakeServer {
            400 to """{"status":400,"title":"Bad Request","detail":"Function id 'private-id': DEGRADED function cannot be invoked"}"""
        }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val config = AiConfig(AiProvider.CUSTOM, apiKey = "k", model = "nemotron-3-ultra", customBaseUrl = "https://example.com/v1")
        try {
            runBlocking { client.complete(config, "coach", emptyList()) }
            fail("Expected provider outage")
        } catch (e: AiException) {
            assertEquals(400, e.code)
            assertTrue(e.message.orEmpty().contains("Choose another model"))
            assertFalse(e.message.orEmpty().contains("private-id"))
            assertTrue(e.detail.isEmpty())
            assertFalse(e.canTryAnotherFreeModel)
        }
        assertEquals(1, server.requests.size)
    }

    @Test
    fun freePhotoRequestDoesNotRelaxPrivacyOrChangeProvidersWhenNoRouteExists() {
        val server = FakeServer { 404 to """{"error":{"message":"No matching providers"}}""" }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val photo = ChatImageData("image/jpeg", "test-data")
        val message = ChatMessage(ChatMessage.Role.USER, "Identify this machine", listOf(photo))
        try {
            runBlocking {
                client.complete(AiConfig(AiProvider.OPENROUTER_FREE, "test", FREE_ROUTER), "coach", listOf(message))
            }
            fail("Expected a free-model availability error")
        } catch (e: AiException) {
            assertEquals(404, e.code)
            assertTrue(e.message!!.contains("text-only"))
        }
        val request = server.requests.single().second
        assertTrue(request["messages"].toString().contains("image_url"))
        assertEquals("\"deny\"", request["provider"]!!.jsonObject["data_collection"].toString())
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

    @Test
    fun openAiAndCustomSendMultimodalImageParts() {
        val server = FakeServer { ok }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val img = ChatImageData("image/jpeg", "YWJj")
        val reply = runBlocking {
            client.complete(
                AiConfig(AiProvider.CUSTOM, apiKey = "k", model = "gpt-4o", customBaseUrl = "https://openrouter.ai/api/v1"),
                "sys",
                listOf(ChatMessage(ChatMessage.Role.USER, "Check my squat depth", images = listOf(img))),
            )
        }
        assertEquals("OK", reply)
        val userMsg = server.requests.single().second["messages"]!!.let {
            kotlinx.serialization.json.Json.parseToJsonElement(it.toString())
        }
        val arr = (server.requests.single().second["messages"] as kotlinx.serialization.json.JsonArray)[1].jsonObject["content"] as kotlinx.serialization.json.JsonArray
        assertEquals("text", arr[0].jsonObject["type"]!!.toString().trim('"'))
        assertEquals("image_url", arr[1].jsonObject["type"]!!.toString().trim('"'))
        assertTrue(arr[1].jsonObject["image_url"]!!.jsonObject["url"]!!.toString().contains("data:image/jpeg;base64,YWJj"))
        assertTrue(userMsg.toString().contains("Check my squat depth"))
    }

    @Test
    fun anthropicAndGeminiSendBase64ImagesAndMergeTurns() {
        val anthropicServer = FakeServer {
            200 to """{"content":[{"type":"text","text":"Good depth"}],"stop_reason":"end_turn"}"""
        }
        val aClient = AiClient(OkHttpClient.Builder().addInterceptor(anthropicServer).build())
        val img = ChatImageData("image/jpeg", "eHl6")
        val aReply = runBlocking {
            aClient.complete(
                AiConfig(AiProvider.ANTHROPIC, apiKey = "ak", model = "claude-sonnet-5-5"),
                "sys",
                listOf(
                    ChatMessage(ChatMessage.Role.USER, "Photo:", images = listOf(img)),
                    ChatMessage(ChatMessage.Role.USER, "Keep knees tracking"),
                ),
            )
        }
        assertEquals("Good depth", aReply)
        val aContent = (anthropicServer.requests.single().second["messages"] as kotlinx.serialization.json.JsonArray)[0].jsonObject["content"] as kotlinx.serialization.json.JsonArray
        assertEquals("image", aContent[0].jsonObject["type"]!!.toString().trim('"'))
        assertEquals("base64", aContent[0].jsonObject["source"]!!.jsonObject["type"]!!.toString().trim('"'))
        assertTrue(aContent[1].jsonObject["text"]!!.toString().contains("Keep knees tracking"))

        val geminiServer = FakeServer {
            200 to """{"candidates":[{"content":{"parts":[{"text":"Looks solid"}]},"finishReason":"STOP"}]}"""
        }
        val gClient = AiClient(OkHttpClient.Builder().addInterceptor(geminiServer).build())
        val gReply = runBlocking {
            gClient.complete(
                AiConfig(AiProvider.GEMINI, apiKey = "gk", model = "gemini-3.8-flash"),
                "sys",
                listOf(ChatMessage(ChatMessage.Role.USER, "", images = listOf(img))),
            )
        }
        assertEquals("Looks solid", gReply)
        val gParts = (geminiServer.requests.single().second["contents"] as kotlinx.serialization.json.JsonArray)[0].jsonObject["parts"] as kotlinx.serialization.json.JsonArray
        assertEquals("image/jpeg", gParts[1].jsonObject["inlineData"]!!.jsonObject["mimeType"]!!.toString().trim('"'))
        assertEquals("eHl6", gParts[1].jsonObject["inlineData"]!!.jsonObject["data"]!!.toString().trim('"'))
    }

    @Test
    fun textOnlyServerRetriesWithoutHistoricalImagesWhenLatestMessageIsText() {
        val server = FakeServer { body ->
            val raw = body["messages"].toString()
            if ("image_url" in raw) {
                400 to """{"error":{"message":"Received multimodal data but multimodal processing is not enabled. use --enable-multimodal flag to enable multimodal processing"}}"""
            } else {
                ok
            }
        }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val img = ChatImageData("image/jpeg", "YWJj")
        val reply = runBlocking {
            client.complete(
                AiConfig(AiProvider.CUSTOM, apiKey = "k", model = "nemotron-3-ultra", customBaseUrl = "https://example.com/v1"),
                "sys",
                listOf(
                    ChatMessage(ChatMessage.Role.USER, "Check my physique", images = listOf(img)),
                    ChatMessage(ChatMessage.Role.ASSISTANT, "Solid upper chest!"),
                    ChatMessage(ChatMessage.Role.USER, "Now give me a 3-day split"),
                ),
            )
        }
        assertEquals("OK", reply)
        assertEquals(2, server.requests.size)
        val retryMessages = server.requests.last().second["messages"].toString()
        assertFalse("image_url" in retryMessages)
        assertTrue("Attached image omitted" in retryMessages)
        assertTrue("Now give me a 3-day split" in retryMessages)
    }

    @Test
    fun textOnlyServerGivesHelpfulErrorWhenLatestMessageHasImage() {
        val server = FakeServer {
            400 to """{"error":{"message":"Received multimodal data but multimodal processing is not enabled. use --enable-multimodal flag to enable multimodal processing"}}"""
        }
        val client = AiClient(OkHttpClient.Builder().addInterceptor(server).build())
        val img = ChatImageData("image/jpeg", "YWJj")
        try {
            runBlocking {
                client.complete(
                    AiConfig(AiProvider.CUSTOM, apiKey = "k", model = "nemotron-3-ultra", customBaseUrl = "https://example.com/v1"),
                    "sys",
                    listOf(ChatMessage(ChatMessage.Role.USER, "What muscle is sore?", images = listOf(img))),
                )
            }
            fail("expected an error")
        } catch (e: AiException) {
            assertEquals(400, e.code)
            assertTrue(e.message!!.contains("nemotron-3-ultra"))
            assertTrue(e.message!!.contains("vision model"))
        }
        assertEquals(1, server.requests.size)
    }
}
