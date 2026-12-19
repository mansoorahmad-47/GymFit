package com.gymfit.app.ai

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.gymfit.app.data.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime

sealed interface SignInState {
    data object Idle : SignInState
    data object Waiting : SignInState
    class EnterCode(val submit: (String) -> Unit) : SignInState
    data object Connecting : SignInState
    data class Failed(val message: String) : SignInState
}

sealed interface QuotaState {
    data object Loading : QuotaState
    data object Unavailable : QuotaState
    data object Reconnect : QuotaState
    data class Ready(val quota: FreeQuota) : QuotaState
}

/** The application owns the browser session, so switching tabs or rotating does not cancel it. */
class OpenRouterConnection(
    private val api: OpenRouterApi,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val provider = AiProvider.OPENROUTER_FREE
    private val state = MutableStateFlow<SignInState>(SignInState.Idle)
    val signIn = state.asStateFlow()
    private var attempt: Job? = null

    fun connect(context: Context, useCode: Boolean = false) {
        if (useCode && state.value == SignInState.Waiting) cancel()
        if (attempt?.isActive == true) return
        val app = context.applicationContext
        fun openBrowser(url: String) {
            app.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        state.value = SignInState.Waiting
        attempt = scope.launch(Dispatchers.Main.immediate) {
            try {
                val grant = withTimeoutOrNull(10 * 60_000L) {
                    if (useCode) {
                        val verifier = OpenRouterGrant.nonce()
                        val pending = CompletableDeferred<String>()
                        state.value = SignInState.EnterCode { pending.complete(it) }
                        openBrowser(OpenRouterGrant.authorize(verifier).build().toString())
                        pending.await() to verifier
                    } else withContext(Dispatchers.IO) {
                        OpenRouterGrant().use { session ->
                            withContext(Dispatchers.Main) {
                                openBrowser(session.authorizationUrl.toString())
                            }
                            session.awaitCode(app.packageName) to session.verifier
                        }
                    }
                }
                if (grant == null) {
                    state.value = SignInState.Failed("Sign-in timed out. Try again when you’re ready.")
                    return@launch
                }
                state.value = SignInState.Connecting
                val key = api.exchange(grant.first, grant.second)
                withContext(Dispatchers.IO) { settings.connectFreeCoach(key) }
                state.value = SignInState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (_: android.content.ActivityNotFoundException) {
                state.value = SignInState.Failed("Install or enable a browser to sign in to OpenRouter.")
            } catch (e: AiException) {
                val message = when (e.code) {
                    400, 401, 403 -> "The sign-in code was invalid or expired. Please sign in again."
                    429 -> "Too many sign-in attempts. Try again later."
                    else -> e.message ?: "Couldn’t connect to OpenRouter."
                }
                state.value = SignInState.Failed(message)
            } catch (_: Exception) {
                state.value = SignInState.Failed("Couldn’t connect to OpenRouter. Check your connection and try again.")
            }
        }
    }

    fun cancel() {
        attempt?.cancel()
        state.value = SignInState.Idle
    }

    fun disconnect() {
        cancel()
        scope.launch {
            try {
                settings.update { it.withoutFreeCoach() }
            } catch (_: java.io.IOException) {
                state.value = SignInState.Failed("Couldn’t remove the connection. Please try again.")
            }
        }
    }

    private val refresh = MutableStateFlow(0)
    fun refreshQuota() = refresh.update { it + 1 }

    // Only collect on a visible coach/settings screen. Recheck on account changes,
    // successful or failed inference, explicit refresh and the daily UTC rollover.
    @OptIn(ExperimentalCoroutinesApi::class)
    val quota = combine(
        settings.settings.map { it.aiKeys[provider.id] }.distinctUntilChanged(),
        refresh,
    ) { key, _ -> key }.transformLatest { encrypted ->
        if (encrypted == null) return@transformLatest
        while (true) {
            emit(QuotaState.Loading)
            val result = try {
                val key = settings.apiKey(provider)
                if (key == null) QuotaState.Reconnect
                else api.quota(key)?.let { QuotaState.Ready(it) } ?: QuotaState.Unavailable
            } catch (e: AiException) {
                if (e.code == 401) QuotaState.Reconnect else QuotaState.Unavailable
            }
            emit(result)
            val now = ZonedDateTime.now(ZoneOffset.UTC)
            delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(ZoneOffset.UTC)).toMillis() + 1000L)
        }
    }.flowOn(Dispatchers.IO)
}
