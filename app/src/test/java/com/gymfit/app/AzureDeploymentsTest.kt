package com.gymfit.app

import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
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
import java.util.Collections

/** Azure lists every regional model; only the resource's deployments should be offered. */
class AzureDeploymentsTest {

    private val base = "https://my-res.openai.azure.com/openai/v1"

    /** A resource with 3 deployments, named after their models (the portal default). */
    private class FakeAzure(private val deployed: Map<String, Int>, private val keyValid: Boolean = true) : Interceptor {
        val probed: MutableList<String> = Collections.synchronizedList(mutableListOf())

        private val catalog = """{"object":"list","data":[
            {"id":"gpt-4.1-mini-2025-04-14","capabilities":{"chat_completion":true,"embeddings":false}},
            {"id":"gpt-5-mini","capabilities":{"chat_completion":true}},
            {"id":"gpt-oss-120b"},
            {"id":"gpt-4o","capabilities":{"chat_completion":true}},
            {"id":"text-embedding-3-large","capabilities":{"chat_completion":false,"embeddings":true}},
            {"id":"dall-e-3"}
        ]}"""

        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val (code, body) = when {
                !keyValid -> 401 to """{"error":{"code":"401","message":"Access denied due to invalid subscription key."}}"""
                req.method == "GET" && req.url.encodedPath.endsWith("/models") -> 200 to catalog
                req.method == "POST" && req.url.encodedPath.endsWith("/chat/completions") -> {
                    val sent = Buffer().also { req.body!!.writeTo(it) }.readUtf8()
                    val model = Json.parseToJsonElement(sent).jsonObject["model"]!!.jsonPrimitive.content
                    probed += model
                    val status = deployed[model] ?: 404
                    status to if (status == 404) {
                        """{"error":{"code":"DeploymentNotFound","message":"The API deployment for this resource does not exist."}}"""
                    } else {
                        """{"error":{"message":"some request problem"}}"""
                    }
                }
                else -> 500 to "{}"
            }
            return Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }
    }

    private fun list(server: FakeAzure, url: String = base) =
        runBlocking { AiClient(OkHttpClient.Builder().addInterceptor(server).build()).listModels(AiProvider.CUSTOM, "key", url) }

    @Test
    fun onlyDeployedModelsAreListed() {
        // A deployed model answers anything but 404: success, a parameter complaint or a rate limit.
        val server = FakeAzure(mapOf("gpt-4.1-mini" to 429, "gpt-5-mini" to 200, "gpt-oss-120b" to 400))
        assertEquals(listOf("gpt-4.1-mini", "gpt-5-mini", "gpt-oss-120b"), list(server))
        // Embedding and image models are never tried.
        assertFalse(server.probed.any { "embedding" in it || "dall" in it })
        assertTrue("gpt-4o" in server.probed)
    }

    @Test
    fun noDeploymentsGivesAnEmptyList() {
        assertEquals(emptyList<String>(), list(FakeAzure(emptyMap())))
    }

    @Test
    fun rejectedKeyIsReported() {
        try {
            list(FakeAzure(emptyMap(), keyValid = false))
            fail("expected an error")
        } catch (e: AiException) {
            assertEquals(401, e.code)
        }
    }

    @Test
    fun classicDeploymentUrlNamesItsOnlyModel() {
        val server = FakeAzure(emptyMap())
        val url = "https://my-res.openai.azure.com/openai/deployments/my-gpt5/chat/completions?api-version=2025-04-01-preview"
        assertEquals(listOf("my-gpt5"), list(server, url))
        assertTrue(server.probed.isEmpty())
    }
}
