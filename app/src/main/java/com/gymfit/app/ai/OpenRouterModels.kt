package com.gymfit.app.ai

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream

/** Only retain the fields the picker and the chat composer need. */
@Serializable
data class FreeModel(val id: String, val name: String, val images: Boolean) {
    companion object {
        val automatic = FreeModel(FREE_ROUTER, "Automatic", images = true)
    }
}

/** The public catalog includes paid models and models that cannot return a chat reply. */
internal object OpenRouterModels {
    private val json = Json { ignoreUnknownKeys = true }
    private val preferred = listOf("google/gemma-4-31b-it:free", "google/gemma-4-26b-a4b-it:free")

    @Serializable
    private data class Page(val data: List<Entry>)

    @Serializable
    private data class Entry(
        val id: String = "",
        val name: String? = null,
        val architecture: Architecture? = null,
        val pricing: Map<String, JsonElement>? = null,
        val endpoints: List<String>? = null,
    ) {
        fun freeChat(): FreeModel? {
            if (id == FREE_ROUTER || '/' !in id || id.any { it.isWhitespace() }) return null
            if (endpoints != null && "/api/v1/chat/completions" !in endpoints) return null
            val inputs = architecture?.input_modalities ?: return null
            if ("text" !in inputs || "text" !in architecture.output_modalities.orEmpty()) return null
            val prices = pricing ?: return null
            // A model can have zero token prices yet bill per request or per image.
            if ("prompt" !in prices || "completion" !in prices || prices.values.any {
                (it as? JsonPrimitive)?.contentOrNull?.toBigDecimalOrNull()?.signum() != 0
            }) return null
            val label = name.orEmpty().removeSuffix("(free)").trim().ifBlank { id.removeSuffix(":free") }
            return FreeModel(id, label, images = "image" in inputs)
        }
    }

    @Serializable
    private data class Architecture(
        val input_modalities: List<String>? = null,
        val output_modalities: List<String>? = null,
    )

    // Skip the large descriptions and benchmark tables while decoding the response.
    @OptIn(ExperimentalSerializationApi::class)
    fun read(input: InputStream): List<FreeModel> {
        val models = json.decodeFromStream<Page>(input).data.mapNotNull { it.freeChat() }.distinctBy { it.id }
        if (models.isEmpty()) throw AiException("No free chat models found. Try refreshing the list later.")
        return models.sortedWith(
            compareByDescending<FreeModel> { it.images }
                .thenBy { preferred.indexOf(it.id).takeIf { index -> index >= 0 } ?: preferred.size }
                .thenBy { it.name.lowercase() },
        )
    }
}
