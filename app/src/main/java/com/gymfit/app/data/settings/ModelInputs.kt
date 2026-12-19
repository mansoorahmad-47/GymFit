package com.gymfit.app.data.settings

import com.gymfit.app.ai.AiProvider
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class ModelInputs(
    val photos: Boolean = false,
    val audio: Boolean = false,
    val features: List<String> = emptyList(),
) {
    fun matchesInputs(filter: ModelInputs) = photos == filter.photos && audio == filter.audio

    val description get() = (listOf(label) + features).joinToString(" · ")
    val label get() = when {
        photos && audio -> "Photos + audio + text"
        photos -> "Photos + text"
        audio -> "Audio + text"
        else -> "Text only"
    }

    companion object {
        fun reported(model: JsonObject): ModelInputs? {
            val inputs = (model["input_modalities"] ?: (model["architecture"] as? JsonObject)?.get("input_modalities"))
                as? JsonArray ?: return null
            val types = inputs.mapNotNull { (it as? JsonPrimitive)?.content?.lowercase() }
            if (types.isEmpty()) return null
            val parameters = (model["supported_parameters"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
            return ModelInputs("image" in types, "audio" in types, buildList {
                if ("video" in types) add("Video model")
                if ("reasoning" in parameters) add("Reasoning")
                if ("tools" in parameters) add("Tool calling")
            })
        }
    }
}

fun AppSettings.inputsFor(ep: AiEndpoint, id: String = modelFor(ep)): ModelInputs {
    if (ep.provider == AiProvider.OPENROUTER_FREE) {
        val model = freeModel(id)
        return ModelInputs(model?.images == true, model?.audio == true, model?.features.orEmpty())
    }
    if (ep.provider == AiProvider.CUSTOM) inputOverrides[modelKey(ep.id, id)]?.let { return it }
    modelInputs[ep.id]?.get(id)?.let { return it }
    if (ep.provider == AiProvider.ANTHROPIC) return ModelInputs(photos = !id.startsWith("claude-2"))
    // Compatible servers often return IDs alone. Keep unrecognized deployments text-only.
    val name = id.lowercase().substringAfterLast('/')
    if (name.startsWith("gemini-") && !name.contains("gemini-1.0")) return ModelInputs(true, true)
    if ("nemotron-3-nano-omni" in name) return ModelInputs(true, true, listOf("Video model", "Tool calling"))
    if ("omni" in name && "qwen" in name) return ModelInputs(true, true)
    if ("gemma-3-1b" in name || "o1-mini" in name || "o1-preview" in name) return ModelInputs()
    if ("audio" in name) return ModelInputs(audio = true)
    val vision = listOf("vision", "-vl", "llava", "pixtral", "llama-4", "gemma-3-", "gemma-4-",
        "internvl", "mistral-small-3.1", "mistral-small-3.2", "kimi-k2.5", "gemma-3n", "gpt-4o", "gpt-4.1", "gpt-5", "gpt-6", "claude-3",
        "claude-sonnet", "claude-opus", "claude-haiku", "qwen3.5", "qwen3.6")
    return ModelInputs(photos = vision.any { it in name } || name.substringBefore('-') in setOf("o1", "o3", "o4"))
}
