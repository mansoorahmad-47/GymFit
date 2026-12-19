package com.gymfit.app

import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.FreeQuota
import com.gymfit.app.ai.OpenRouterApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class OpenRouterApiTest {
    private fun api(status: Int = 200, reply: (Request) -> String): OpenRouterApi {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("Test").body(reply(request).toResponseBody()).build()
        }.build()
        return OpenRouterApi(http)
    }

    @Test
    fun exchangesCodeAndReadsTheAccountsFreeCounter() {
        val router = api { request ->
            when (request.url.toString()) {
                "https://openrouter.ai/api/v1/auth/keys" -> {
                    assertEquals("POST", request.method)
                    assertNull(request.header("Authorization"))
                    val raw = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
                    val body = Json.parseToJsonElement(raw).jsonObject
                    assertEquals("grant", body["code"]!!.jsonPrimitive.content)
                    assertEquals("proof", body["code_verifier"]!!.jsonPrimitive.content)
                    assertEquals("S256", body["code_challenge_method"]!!.jsonPrimitive.content)
                    """{"key":"user-key"}"""
                }
                "https://openrouter.ai/api/v1/key" -> {
                    assertEquals("GET", request.method)
                    assertEquals("Bearer user-key", request.header("Authorization"))
                    """{"data":{"limit_remaining":0.0,"free_model_daily_requests":{"limit":1000,"used":50,"remaining":950}}}"""
                }
                else -> error("Unexpected endpoint")
            }
        }
        runBlocking {
            val key = router.exchange("grant", "proof")
            assertEquals(FreeQuota(950, 1000), router.quota(key))
        }
    }

    @Test
    fun missingQuotaIsUnknownAndOveruseIsClampedToZero() {
        runBlocking {
            assertNull(api { """{"data":{"is_free_tier":true,"limit_remaining":20}}""" }.quota("test"))
            assertNull(api { """{"data":{"free_model_daily_requests":{"remaining":8}}}""" }.quota("test"))
            assertEquals(FreeQuota(0, 50), api {
                """{"data":{"free_model_daily_requests":{"used":51,"limit":50}}}"""
            }.quota("test"))
        }
    }

    @Test
    fun failsClosedOnInvalidCredentialsAndNeverEchoesSensitiveResponses() {
        for (status in listOf(200, 302, 401, 429)) {
            try {
                runBlocking {
                    api(status) { """{"key":null,"error":"sensitive response"}""" }.exchange("grant", "proof")
                }
                fail("Should not accept a missing or rejected key")
            } catch (e: AiException) {
                assertFalse(e.message.orEmpty().contains("sensitive"))
                if (status != 200) assertEquals(status, e.code)
            }
        }
    }
}
