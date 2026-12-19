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
data class FreeModel(
    val id: String,
    val name: String,
    val images: Boolean,
    val privateProviders: Set<String> = emptySet(),
    val supportsJson: Boolean = true,
    val audio: Boolean = false,
    val features: List<String> = emptyList(),
) {
    val hasVerifiedPrivateEndpoint get() = privateProviders.isNotEmpty()
    // Older cached catalogs included these two tool selectors as chat models.
    val supportsChat get() = id.substringBefore(':') !in toolOnlyModels

    companion object {
        private val toolOnlyModels = setOf("scaledown/toolcall", "scaledown/toolcall-fast")
        val automatic = FreeModel(FREE_ROUTER, "Automatic", images = true)
    }
}

/** A failed policy lookup differs from a successful lookup with no eligible routes. */
internal data class FreeCatalog(
    val models: List<FreeModel>,
    val privateProviders: Map<String, Set<String>>?,
) {
    fun resolve(previous: List<FreeModel>): List<FreeModel> {
        val known = privateProviders ?: previous.associate { it.id to it.privateProviders }
        return models.map { it.copy(privateProviders = known[it.id].orEmpty()) }
    }
}

/** The public catalog includes paid models and models that cannot return a chat reply. */
internal object OpenRouterModels {
    private val json = Json { ignoreUnknownKeys = true }
    private val preferred = listOf("google/gemma-4-31b-it:free", "google/gemma-4-26b-a4b-it:free", "z-ai/glm-5.3:free")
    private val toolParameters = setOf("tools", "tool_choice", "parallel_tool_calls")

    // A model can have zero token prices yet bill per request or per image.
    private fun isFree(prices: Map<String, JsonElement>?): Boolean =
        prices != null && "prompt" in prices && "completion" in prices && prices.values.all {
            (it as? JsonPrimitive)?.contentOrNull?.toBigDecimalOrNull()?.signum() == 0
        }

    @Serializable
    private data class Page(val data: List<Entry>)

    @Serializable
    private data class Entry(
        val id: String = "",
        val name: String? = null,
        val architecture: Architecture? = null,
        val pricing: Map<String, JsonElement>? = null,
        val endpoints: List<String>? = null,
        val supported_parameters: List<String>? = null,
    ) {
        fun freeChat(): FreeModel? {
            if (id == FREE_ROUTER || '/' !in id || id.any { it.isWhitespace() }) return null
            if (endpoints != null && "/api/v1/chat/completions" !in endpoints) return null
            val inputs = architecture?.input_modalities ?: return null
            if ("text" !in inputs || "text" !in architecture.output_modalities.orEmpty()) return null
            if (!isFree(pricing)) return null
            // A chat endpoint may only implement tool selection, with no assistant text.
            if (!supported_parameters.isNullOrEmpty() && supported_parameters.all { it in toolParameters }) return null
            val label = name.orEmpty().removeSuffix("(free)").trim().ifBlank { id.removeSuffix(":free") }
            return FreeModel(
                id, label, images = "image" in inputs, audio = "audio" in inputs,
                features = buildList {
                    if ("video" in inputs) add("Video model")
                    if ("reasoning" in supported_parameters.orEmpty()) add("Reasoning")
                    if ("tools" in supported_parameters.orEmpty()) add("Tool calling")
                },
                supportsJson = supported_parameters == null || "response_format" in supported_parameters,
            ).takeIf { it.supportsChat }
        }
    }

    @Serializable
    private data class Architecture(
        val input_modalities: List<String>? = null,
        val output_modalities: List<String>? = null,
    )

    @Serializable
    private data class PrivateEndpointPage(val data: List<PrivateEndpoint>)

    @Serializable
    private data class PrivateEndpoint(
        val model_id: String? = null,
        val tag: String? = null,
        val pricing: Map<String, JsonElement>? = null,
        val safety_retention: Boolean? = null,
    )

    /** The ZDR feed also lists paid endpoints and providers with safety retention. */
    @OptIn(ExperimentalSerializationApi::class)
    fun readPrivateProviders(input: InputStream): Map<String, Set<String>> {
        val entries = json.decodeFromStream<PrivateEndpointPage>(input).data
        if (entries.none { it.model_id != null && it.tag != null && it.pricing != null && it.safety_retention != null }) {
            throw AiException("OpenRouter’s provider list couldn’t be verified.")
        }
        return entries.mapNotNull { endpoint ->
            val id = endpoint.model_id ?: return@mapNotNull null
            val tag = endpoint.tag?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (endpoint.safety_retention != false || !isFree(endpoint.pricing)) return@mapNotNull null
            id to tag
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
    }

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
