package com.gymfit.app.ai

/**
 * Supported AI backends. The user brings their own API key; requests go
 * directly from the phone to the chosen provider.
 */
enum class AiProvider(
    val id: String,
    val label: String,
    val shortLabel: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val keyUrl: String?,
    val keyHint: String,
) {
    OPENAI(
        id = "openai",
        label = "ChatGPT (OpenAI)",
        shortLabel = "ChatGPT",
        defaultModel = "gpt-6.1-terra",
        suggestedModels = listOf("gpt-6.1-terra", "gpt-6-luna", "gpt-6.2-sol", "gpt-6.3-astra"),
        keyUrl = "https://platform.openai.com/api-keys",
        keyHint = "sk-…",
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Claude (Anthropic)",
        shortLabel = "Claude",
        defaultModel = "claude-sonnet-5-5",
        suggestedModels = listOf("claude-sonnet-5-5", "claude-haiku-5-5", "claude-opus-5-5", "claude-fable-5-2"),
        keyUrl = "https://console.anthropic.com/settings/keys",
        keyHint = "sk-ant-…",
    ),
    GEMINI(
        id = "gemini",
        label = "Gemini (Google)",
        shortLabel = "Gemini",
        defaultModel = "gemini-3.8-flash",
        suggestedModels = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-4-carbon"),
        keyUrl = "https://aistudio.google.com/apikey",
        keyHint = "AIza…",
    ),
    CUSTOM(
        id = "custom",
        label = "OpenAI-compatible (Azure OpenAI, OpenRouter, Groq…)",
        shortLabel = "Custom",
        defaultModel = "",
        suggestedModels = emptyList(),
        keyUrl = null,
        keyHint = "API key",
    );

    companion object {
        fun fromId(id: String?): AiProvider? = entries.firstOrNull { it.id == id }
    }
}
