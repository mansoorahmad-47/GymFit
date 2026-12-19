package com.gymfit.app.ai

import com.gymfit.app.data.settings.AppSettings
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** At most one alternate per turn. No changes to the user's selected model or privacy setting. */
internal class FreeModelRouter(
    private val current: suspend () -> AppSettings,
    private val clock: () -> Long = System::nanoTime,
) {
    private val provider = AiProvider.OPENROUTER_FREE
    private val unavailableUntil = ConcurrentHashMap<String, Long>()
    private val lastNotice = MutableStateFlow<String?>(null)
    val notice = lastNotice.asStateFlow()

    suspend fun complete(
        before: AppSettings,
        apiKey: String,
        messages: List<ChatMessage>,
        send: suspend (AiConfig, List<ChatMessage>) -> String,
    ): String {
        lastNotice.value = null
        val settings = checkedSettings(before)
        val candidates = settings.visibleFreeModels()
        val selected = settings.modelFor(provider)
        val currentAudio = messages.any { it.audio.isNotEmpty() }
        val currentPhoto = messages.lastOrNull()?.images?.isNotEmpty() == true
        val primary = if (selected == FREE_ROUTER) {
            candidates.firstOrNull { (!currentPhoto || it.images) && (!currentAudio || it.audio) }
        } else candidates.firstOrNull { it.id == selected }
        if (currentAudio && primary?.audio != true) throw AiException("Choose a model that accepts these attachments.")
        if (currentPhoto && primary?.images != true) {
            throw AiException("No photo model is selected for this request. Review photo options or remove the attachment.")
        }
        if (primary == null) {
            throw AiException("No eligible free chat model is available. Refresh the model list or try again later.")
        }

        // A fallback must never upload older photos that a text-only selection would have omitted.
        val hasPhotos = messages.any { it.images.isNotEmpty() }
        val content = if (hasPhotos && !primary.images) messages.map {
            if (it.images.isEmpty()) it
            else it.copy(content = it.content.ifBlank { "[Earlier photo omitted]" }, images = emptyList())
        } else messages
        val now = clock()
        val backup = candidates.firstOrNull {
            it.id != primary.id && (!currentAudio || it.audio) && (!hasPhotos || !primary.images || it.images) &&
                !it.id.startsWith("~") && !coolingDown(it.id, now)
        }
        val attempts = if (backup != null && coolingDown(primary.id, now)) listOf(backup)
            else listOfNotNull(primary, backup)
        for ((index, model) in attempts.withIndex()) {
            currentCoroutineContext().ensureActive()
            val latest = if (index == 0) settings else checkedSettings(settings)
            val route = latest.freeModel(model.id)
                ?: throw AiException("The available models changed. Please try again.")
            if (currentAudio && !route.audio) throw AiException("Audio support changed. Please select another model.")
            val config = AiConfig(
                provider, apiKey, route.id, freeModel = route,
                allowModelDataCollection = latest.allowFreeModelDataCollection,
            )
            try {
                val result = send(config, content)
                unavailableUntil.remove(route.id)
                if (route.id != primary.id) {
                    lastNotice.value = "${primary.name} was unavailable. ${route.name} answered instead."
                }
                return result
            } catch (error: AiException) {
                if (!error.canTryAnotherFreeModel) throw error
                unavailableUntil[route.id] = clock() + TimeUnit.MINUTES.toNanos(2)
                if (index == attempts.lastIndex) throw error
            }
        }
        error("Missing primary free model")
    }

    private fun coolingDown(id: String, now: Long) = unavailableUntil[id]?.let { it > now } == true

    private suspend fun checkedSettings(before: AppSettings): AppSettings {
        val latest = current()
        if (latest.activeEndpoint()?.id != provider.id ||
            latest.aiKeys[provider.id] != before.aiKeys[provider.id] ||
            latest.allowFreeModelDataCollection != before.allowFreeModelDataCollection ||
            latest.aiModels[provider.id] != before.aiModels[provider.id]
        ) throw AiException("Your AI settings changed. Please try again.")
        return latest
    }
}
