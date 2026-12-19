package com.gymfit.app

import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.OpenRouterGrant
import com.gymfit.app.ai.SignInState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.Proxy
import java.util.concurrent.TimeUnit

/** Exercise the actual local browser redirect. No OpenRouter account or external network. */
class OpenRouterGrantTest {
    private val browser = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private fun fetch(url: HttpUrl, status: Int): String =
        browser.newCall(Request.Builder().url(url).build()).execute().use { response ->
            assertEquals(status, response.code)
            assertEquals("no-store", response.header("Cache-Control"))
            assertEquals("no-referrer", response.header("Referrer-Policy"))
            response.body.string()
        }

    @Test
    fun browserLaunchCanOnlyBeConsumedOnceAcrossActivityRecreation() {
        val url = "https://openrouter.ai/auth?state=example"
        for (state in listOf(SignInState.Waiting(url), SignInState.EnterCode(url) {})) {
            assertEquals(url, state.takeUrl())
            assertNull(state.takeUrl())
            assertFalse(state.toString().contains("state=example"))
        }
    }

    @Test
    fun manualCodeSignInUsesANewProofAndNoCallback() {
        val verifier = OpenRouterGrant.nonce()
        val url = OpenRouterGrant.authorize(verifier).build()
        assertNull(url.queryParameter("callback_url"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertEquals(OpenRouterGrant.challenge(verifier), url.queryParameter("code_challenge"))
        assertFalse(url.toString().contains(verifier))
    }

    @Test
    fun usesS256WithOneTimeStateAndVerifier() {
        // RFC 7636 Appendix B interoperability vector.
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            OpenRouterGrant.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
        OpenRouterGrant().use { first ->
            val url = first.authorizationUrl
            assertEquals("https://openrouter.ai/auth", url.toString().substringBefore('?'))
            assertEquals("GymFit", url.queryParameter("key_label"))
            assertEquals("S256", url.queryParameter("code_challenge_method"))
            assertEquals(OpenRouterGrant.challenge(first.verifier), url.queryParameter("code_challenge"))
            assertFalse(url.toString().contains(first.verifier))
            assertEquals(43, first.verifier.length)
            OpenRouterGrant().use { second ->
                assertNotEquals(first.verifier, second.verifier)
                assertNotEquals(url.queryParameter("state"), second.authorizationUrl.queryParameter("state"))
            }
        }
    }

    @Test(timeout = 12_000)
    fun acceptsOnlyTheMatchingRedirectAndReturnsNoSecretsToThePage() {
        runBlocking {
            OpenRouterGrant().use { grant ->
                val redirect = grant.authorizationUrl.queryParameter("callback_url")!!.toHttpUrl()
                val state = grant.authorizationUrl.queryParameter("state")!!
                assertEquals("127.0.0.1", redirect.host)
                val session = async(Dispatchers.IO) { grant.awaitCode("com.gymfit.app.debug") }
                val good = redirect.newBuilder().addQueryParameter("code", "test+code/one")
                    .addQueryParameter("state", state).build()
                fetch(good.newBuilder().encodedPath("/other").build(), 404)
                fetch(good.newBuilder().removeAllQueryParameters("state").build(), 404)
                fetch(good.newBuilder().setQueryParameter("state", "other").build(), 404)
                fetch(good.newBuilder().addQueryParameter("code", "second").build(), 404)
                val page = fetch(good, 200)
                assertTrue(page.contains("com.gymfit.app.debug://openrouter/return"))
                assertFalse(page.contains(state))
                assertFalse(page.contains("test+code"))
                assertFalse(page.contains(grant.verifier))
                assertEquals("test+code/one", session.await())
            }
        }
    }

    @Test(timeout = 10_000)
    fun denialAndTimeoutDoNotProduceACode() {
        runBlocking {
            OpenRouterGrant().use { grant ->
                val redirect = grant.authorizationUrl.queryParameter("callback_url")!!.toHttpUrl()
                val browserResult = async(Dispatchers.IO) {
                    fetch(redirect.newBuilder().addQueryParameter("error", "access_denied").build(), 200)
                }
                try {
                    grant.awaitCode("com.gymfit.app")
                    fail("denied sign-in should fail")
                } catch (e: AiException) {
                    assertTrue(e.message!!.contains("cancelled"))
                }
                browserResult.await()
            }
            val timedOut = withTimeoutOrNull(100) {
                OpenRouterGrant().use { it.awaitCode("com.gymfit.app") }
            }
            assertNull(timedOut)
        }
    }
}
