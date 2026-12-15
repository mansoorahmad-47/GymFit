package com.gymfit.app

import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.CustomApiEndpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Picking a model automatically so users don't have to type model ids. */
class ModelChoiceTest {

    @Test
    fun prefersTheProvidersRecommendedModel() {
        val available = listOf("gpt-6.3-astra", "gpt-6.1-terra", "gpt-6-luna")
        assertEquals(AiProvider.OPENAI.defaultModel, AiCoach.defaultModel(AiProvider.OPENAI, available))
    }

    @Test
    fun fallsBackToASuggestedModel() {
        assertEquals("gpt-6.2-sol", AiCoach.defaultModel(AiProvider.OPENAI, listOf("o9-preview", "gpt-6.2-sol")))
    }

    @Test
    fun skipsSpecialPurposeModelsForCompatibleServers() {
        // An Azure / OpenRouter list: no recommended ids, so take the first general chat model.
        val available = listOf("text-embedding-4", "gpt-realtime-2", "gpt-5.1-mini", "gpt-5.1")
        assertEquals("gpt-5.1-mini", AiCoach.defaultModel(AiProvider.CUSTOM, available))
    }

    @Test
    fun choicesKeepATypedModelThatIsNotListed() {
        val s = AppSettings(
            aiModels = mapOf("custom" to "my-azure-deployment"),
            aiModelOptions = mapOf("custom" to listOf("gpt-5.1-mini")),
        )
        assertEquals(listOf("my-azure-deployment", "gpt-5.1-mini"), s.modelChoices(AiProvider.CUSTOM))
        // Nothing fetched yet: offer the built-in suggestions.
        assertEquals(AiProvider.GEMINI.suggestedModels, AppSettings().modelChoices(AiProvider.GEMINI))
    }

    @Test
    fun legacyAzureMigratesAndMultipleCustomEndpointsCoexist() {
        val migrated = AppSettings(
            aiProvider = "custom",
            aiKeys = mapOf("custom" to "enc-azure", "api_or" to "enc-or"),
            aiModels = mapOf("custom" to "gpt-5-mini", "api_or" to "anthropic/claude-sonnet-4"),
            customBaseUrl = "https://my-res.openai.azure.com/openai/v1",
            customApis = listOf(
                CustomApiEndpoint(
                    id = "api_or",
                    name = "OpenRouter",
                    providerType = AiProvider.CUSTOM.id,
                    baseUrl = "https://openrouter.ai/api/v1",
                ),
            ),
        )
        val eps = migrated.configuredEndpoints()
        assertEquals(listOf("custom", "api_or"), eps.map { it.id })
        assertEquals("Azure OpenAI", eps[0].label)
        assertEquals("OpenRouter", eps[1].label)
        assertEquals("gpt-5-mini", migrated.modelFor(eps[0]))
        assertEquals("anthropic/claude-sonnet-4", migrated.modelFor(eps[1]))
        assertEquals("custom", migrated.activeEndpoint()?.id)

        val switched = migrated.copy(aiProvider = "api_or")
        assertEquals("api_or", switched.activeEndpoint()?.id)
        assertTrue(switched.endpointById("api_or")?.baseUrl == "https://openrouter.ai/api/v1")
    }
}
