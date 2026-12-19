package com.gymfit.app

import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.CustomApiEndpoint
import com.gymfit.app.data.settings.FavoriteModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Picking a model automatically so users don't have to type model ids. */
class ModelChoiceTest {

    @Test
    fun freeSlotIgnoresTypedModelsAndDisconnectDoesNotSelectAPaidProvider() {
        val free = AiProvider.OPENROUTER_FREE
        val s = AppSettings(
            aiProvider = free.id,
            aiKeys = mapOf(free.id to "encrypted", "openai" to "other"),
            aiModels = mapOf(free.id to "paid/model"),
            aiUserModels = mapOf(free.id to listOf("other/model")),
            aiModelOptions = mapOf(free.id to listOf("expensive/model")),
        )
        assertEquals(free, s.activeEndpoint()?.provider)
        assertEquals("openrouter/free", s.modelFor(free))
        assertEquals(listOf("openrouter/free"), s.modelChoices(free))
        assertFalse(s.settingsEndpoints().any { it.provider == free })
        assertEquals("openai", s.copy(aiProvider = "openai").activeEndpoint()?.id)
        val disconnected = s.withoutFreeCoach()
        assertNull(disconnected.activeEndpoint())
        assertEquals("openai", disconnected.configuredEndpoints().single().id)
        assertNull(s.copy(aiProvider = null).withoutFreeCoach().activeEndpoint())
        assertEquals("openai", s.copy(aiProvider = "openai").withoutFreeCoach().activeEndpoint()?.id)
    }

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

    @Test
    fun favoriteModelsAndCustomAliasesResolveAndRoundTrip() {
        val settings = AppSettings(
            aiKeys = mapOf("openai" to "k1", "custom" to "k2"),
            customBaseUrl = "https://my-res.openai.azure.com/openai/v1",
            favoriteModels = listOf(
                FavoriteModel("custom", "gpt-5-mini"),
                FavoriteModel("openai", "gpt-5.4"),
                FavoriteModel("anthropic", "claude-sonnet-4-5"), // unconfigured: excluded from activeFavorites
            ),
            aiModelAliases = mapOf(
                "custom/gpt-5-mini" to "Fast Azure",
                "openai/gpt-5.4" to "   ",
            ),
        )
        assertEquals("Fast Azure", settings.modelDisplayName("custom", "gpt-5-mini"))
        assertEquals("gpt-5.4", settings.modelDisplayName("openai", "gpt-5.4"))
        assertTrue(settings.isFavorite("custom", "gpt-5-mini"))
        assertFalse(settings.isFavorite("openai", "gpt-4o"))

        val active = settings.activeFavorites()
        assertEquals(listOf("custom" to "gpt-5-mini", "openai" to "gpt-5.4"), active.map { it.first.id to it.second })

        val roundTrip = AppJson.decodeFromString(AppSettings.serializer(), AppJson.encodeToString(AppSettings.serializer(), settings))
        assertEquals(settings.favoriteModels, roundTrip.favoriteModels)
        assertEquals(settings.aiModelAliases, roundTrip.aiModelAliases)

        // Legacy settings JSON without new fields deserializes cleanly.
        val legacy = AppJson.decodeFromString(AppSettings.serializer(), """{"aiProvider":"openai"}""")
        assertTrue(legacy.favoriteModels.isEmpty())
        assertTrue(legacy.aiModelAliases.isEmpty())
    }
}
