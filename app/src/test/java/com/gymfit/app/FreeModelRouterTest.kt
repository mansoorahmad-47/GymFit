package com.gymfit.app

import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.ChatImageData
import com.gymfit.app.ai.ChatMessage
import com.gymfit.app.ai.FREE_ROUTER
import com.gymfit.app.ai.FreeModel
import com.gymfit.app.ai.FreeModelRouter
import com.gymfit.app.data.settings.AppSettings
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Exercise routing through the real request builder with simulated OpenRouter replies. */
class FreeModelRouterTest {
    private val slot = AiProvider.OPENROUTER_FREE.id
    private val first = FreeModel("example/nemotron:free", "Nemotron", false, setOf("first/gpu"), supportsJson = false)
    private val second = FreeModel("other/glm:free", "GLM", false, setOf("second/us"))
    private val collector = FreeModel("test/collector:free", "Collector", true)
    private var settings = AppSettings(
        aiProvider = slot, aiKeys = mapOf(slot to "encrypted", "openai" to "other"),
        aiModels = mapOf(slot to first.id), freeModels = listOf(first, collector, second),
    )
    private var now = 0L
    private val router = FreeModelRouter({ settings }) { now }
    private val question = ChatMessage(ChatMessage.Role.USER, "Build a workout.")
    private val photo = question.copy(images = listOf(ChatImageData("image/jpeg", "PRIVATE_PHOTO")))
    private val requests = mutableListOf<JsonObject>()
    private val down = 400 to """{"detail":"Function id 'private-id': DEGRADED function cannot be invoked"}"""
    private val ok = 200 to """{"choices":[{"message":{"content":"OK"}}]}"""
    private var respond: (Int) -> Pair<Int, String> = { if (it == 1) down else ok }
    private val client = AiClient(OkHttpClient.Builder().addInterceptor { chain ->
        val req = chain.request()
        assertEquals("https://openrouter.ai/api/v1/chat/completions", req.url.toString())
        assertEquals("Bearer key", req.header("Authorization"))
        val buf = Buffer().also { req.body!!.writeTo(it) }
        val body = Json.parseToJsonElement(buf.readUtf8()).jsonObject
        assertFalse("models" in body)
        val policy = body.getValue("provider").jsonObject
        assertEquals(Json.parseToJsonElement("""{"prompt":0,"completion":0,"request":0,"image":0}"""), policy["max_price"])
        requests += body
        val (status, response) = respond(requests.size)
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(status)
            .message("Reply").body(response.toResponseBody()).build()
    }.build())

    private fun ask(vararg content: ChatMessage = arrayOf(question)) = runBlocking {
        router.complete(settings, "key", content.toList()) { config, messages ->
            client.complete(config, "coach", messages, jsonOutput = true)
        }
    }

    private fun failure(): AiException {
        try {
            ask()
        } catch (e: AiException) {
            return e
        }
        error("Expected failure")
    }

    private fun modelIds() = requests.map { it.getValue("model").jsonPrimitive.content }

    @Test
    fun automaticMixedMediaSkipsIneligibleProvidersAndTextOnlyBackups() {
        val omni = second.copy(images = true, audio = true)
        settings = settings.copy(aiModels = mapOf(slot to FREE_ROUTER),
            freeModels = listOf(first, collector.copy(audio = true), omni))
        respond = { ok }
        ask(photo.copy(audio = listOf(ChatImageData("audio/wav", "SOUND"))))
        assertEquals(listOf(omni.id), modelIds())
        assertTrue("SOUND" in requests.single().toString())
    }

    @Test
    fun degradedModelUsesOnePrivateBackupAndTemporarilySkipsTheOutage() {
        assertEquals("OK", ask())
        assertEquals(listOf(first.id, second.id), modelIds())
        assertFalse("response_format" in requests.first())
        assertTrue("response_format" in requests.last())
        assertTrue(router.notice.value!!.contains("GLM"))
        requests.forEachIndexed { i, request ->
            val policy = request.getValue("provider").jsonObject
            assertEquals("deny", policy.getValue("data_collection").jsonPrimitive.content)
            assertEquals("true", policy["zdr"].toString())
            assertEquals(if (i == 0) "[\"first/gpu\"]" else "[\"second/us\"]", policy["only"].toString())
        }
        assertEquals("OK", ask())
        assertEquals(second.id, modelIds().last())
        assertEquals(first.id, settings.aiModels[slot])
        now += TimeUnit.MINUTES.toNanos(3)
        assertEquals("OK", ask())
        assertEquals(first.id, modelIds().last())
        assertEquals(null, router.notice.value)
    }

    @Test
    fun automaticWithPhotosUsesOnlyEligiblePhotoModels() {
        val vision = first.copy(images = true)
        val alternative = FreeModel("other/vision:free", "Photos", true, setOf("third"))
        settings = settings.copy(aiModels = mapOf(slot to FREE_ROUTER), freeModels = listOf(collector, vision, second, alternative))
        assertEquals("OK", ask(photo))
        assertEquals(listOf(vision.id, alternative.id), modelIds())
        assertTrue(requests.all { it.toString().contains("PRIVATE_PHOTO") })
    }

    @Test
    fun choosingTextOnlyNeverForwardsPreviousPhotosEvenWhenBackupSupportsThem() {
        settings = settings.copy(freeModels = listOf(first, second.copy(images = true)))
        assertEquals("OK", ask(photo, question))
        assertFalse(requests.any { it.toString().contains("PRIVATE_PHOTO") })
    }

    @Test
    fun optInIsRequiredBeforeAutomaticCanUseCollectorForPhotos() {
        settings = settings.copy(aiModels = mapOf(slot to FREE_ROUTER))
        try {
            ask(photo)
            fail("Photo should remain on device")
        } catch (e: AiException) {
            assertTrue(e.message.orEmpty().contains("photo"))
        }
        assertTrue(requests.isEmpty())
        settings = settings.copy(allowFreeModelDataCollection = true)
        respond = { ok }
        assertEquals("OK", ask(photo))
        assertEquals(listOf(collector.id), modelIds())
        assertEquals("allow", requests.single().getValue("provider").jsonObject.getValue("data_collection").jsonPrimitive.content)
    }

    @Test
    fun changingPrivacyDuringARequestPreventsBackup() {
        settings = settings.copy(allowFreeModelDataCollection = true)
        respond = {
            settings = settings.copy(allowFreeModelDataCollection = false)
            down
        }
        assertTrue(failure().message.orEmpty().contains("settings changed"))
        assertEquals(1, requests.size)
    }

    @Test
    fun disconnectDuringARequestPreventsBackup() {
        respond = { settings = settings.withoutFreeCoach(); down }
        assertTrue(failure().message.orEmpty().contains("settings changed"))
        assertEquals(1, requests.size)
    }

    @Test
    fun photoOutageNeverFallsBackToTextOrAnUnverifiedProvider() {
        settings = settings.copy(freeModels = listOf(first.copy(images = true), collector, second))
        try {
            ask(photo)
            fail("An unavailable vision endpoint should leave the photo request unanswered")
        } catch (error: AiException) {
            assertEquals(400, error.code)
        }
        assertEquals(listOf(first.id), modelIds())
    }

    @Test
    fun automaticCannotBypassAnEmptyPrivateCatalog() {
        settings = settings.copy(aiModels = mapOf(slot to FREE_ROUTER), freeModels = listOf(collector))
        assertTrue(failure().message.orEmpty().contains("No eligible"))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun replacingTheAccountWhileWaitingDoesNotSendThePromptAgain() {
        respond = {
            settings = settings.copy(aiKeys = mapOf(slot to "replacement"))
            down
        }
        assertTrue(failure().message.orEmpty().contains("settings changed"))
        assertEquals(1, requests.size)
    }

    @Test
    fun noRepeatedFailoverWhenMultipleModelsAreDown() {
        settings = settings.copy(allowFreeModelDataCollection = true)
        respond = { 503 to """{"error":{"message":"Unavailable"}}""" }
        assertEquals(503, failure().code)
        assertEquals(2, requests.size)
    }

    @Test
    fun noRetryOnInvalidRequestsAccountBlocksPoliciesOrThrottles() {
        for ((status, reason) in listOf(
            400 to "Invalid request", 401 to "Expired", 402 to "Limit", 403 to "Unauthorized",
            404 to "No endpoints match your data policy", 429 to "Limit", 503 to "Guardrail block",
        )) {
            requests.clear()
            respond = { status to """{"error":{"message":"$reason","metadata":{"raw":"secret-payload"}}}""" }
            val error = failure()
            assertEquals(status, error.code)
            assertFalse(error.message.orEmpty().contains("secret-payload"))
            assertFalse(error.canTryAnotherFreeModel)
            assertEquals(1, requests.size)
        }
    }
}
