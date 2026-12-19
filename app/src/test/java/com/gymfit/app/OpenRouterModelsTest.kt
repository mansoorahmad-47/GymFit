package com.gymfit.app

import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.FREE_ROUTER
import com.gymfit.app.ai.FreeCatalog
import com.gymfit.app.ai.FreeModel
import com.gymfit.app.ai.OpenRouterModels
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.FavoriteModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenRouterModelsTest {
    private val free = AiProvider.OPENROUTER_FREE
    private val gemma = "google/gemma-4-31b-it:free"
    private val zero = """{"prompt":"0.000","completion":0}"""

    private fun row(
        id: String,
        images: Boolean = false,
        prices: String = zero,
        output: String = "text",
        path: String = "/api/v1/chat/completions",
    ): String {
        val inputs = if (images) """["text","image"]""" else """["text"]"""
        return """{"id":"$id","name":"Example: $id (free)","pricing":$prices,"endpoints":["$path"],
            "architecture":{"input_modalities":$inputs,"output_modalities":["$output"]},"unrelated":{"a":1}}"""
    }

    private fun read(vararg rows: String): List<FreeModel> =
        OpenRouterModels.read("""{"data":[${rows.joinToString(",")}]}""".byteInputStream())
            .map { it.copy(privateProviders = setOf("verified")) }

    @Test
    fun picksAVisionModelAndOnlyListsZeroCostChatChoices() {
        val result = read(
            row("text/chat:free"), row("vision/other:free", true), row(gemma, true), row(gemma, true),
            row("~alias/latest:free"), row(FREE_ROUTER, true),
            row("scaledown/toolcall:free"), row("scaledown/toolcall-fast:free"),
            row("other/tool-only:free").replace("\"unrelated\"", "\"supported_parameters\":[\"tools\",\"tool_choice\"],\"unrelated\""),
            row("paid/text", prices = """{"prompt":"0.01","completion":"0"}"""),
            row("paid/extra:free", prices = """{"prompt":"0","completion":"0","request":"0.1"}"""),
            row("paid/image", true, """{"prompt":0,"completion":0,"image":0.01}"""),
            row("unknown/price", prices = """{"prompt":"0"}"""),
            row("bad/price", prices = """{"prompt":"bad","completion":0}"""),
            row("negative/price", prices = """{"prompt":"-1","completion":0}"""),
            row("sound/only", output = "audio"), row("other/endpoint", path = "/api/v1/embeddings"),
        )
        assertEquals(listOf(gemma, "vision/other:free", "text/chat:free", "~alias/latest:free"), result.map { it.id })
        assertEquals("Example: $gemma", result.first().name)
        assertTrue(result.first().images)
        assertFalse(result.last().images)
    }

    @Test
    fun upgradesOldRouterThenKeepsManualChoiceUntilItLeavesTheCatalog() {
        val old = AppSettings(
            aiProvider = free.id, aiKeys = mapOf(free.id to "encrypted"), aiModels = mapOf(free.id to FREE_ROUTER),
            favoriteModels = listOf(FavoriteModel(free.id, "test/text:free"), FavoriteModel(free.id, "paid/model")),
        )
        val catalog = read(row("test/text:free"), row(gemma, true))
        val updated = old.withFreeModels(catalog)
        assertEquals(gemma, updated.modelFor(free))
        assertEquals(listOf(gemma, FREE_ROUTER, "test/text:free"), updated.modelChoices(free))
        assertEquals("test/text:free", updated.activeFavorites().single().second)
        for (choice in listOf("test/text:free", FREE_ROUTER)) {
            val selected = updated.copy(aiModels = mapOf(free.id to choice)).withFreeModels(catalog)
            val saved = AppJson.encodeToString(AppSettings.serializer(), selected)
            assertEquals(choice, AppJson.decodeFromString(AppSettings.serializer(), saved).modelFor(free))
        }
        val changed = updated.copy(aiModels = mapOf(free.id to "test/text:free")).withFreeModels(catalog.take(1))
        assertEquals(gemma, changed.modelFor(free))
        assertTrue(changed.activeFavorites().isEmpty())
    }

    @Test
    fun prefersOtherVisionOptionsThenAnEligibleTextModelWithoutVision() {
        val text = row("test/text:free")
        val one = AppSettings().withFreeModels(read(text, row("alt/photo:free", true)))
        assertEquals("alt/photo:free", one.modelFor(free))
        val textOnly = one.withFreeModels(read(text))
        assertEquals("test/text:free", textOnly.modelFor(free))
        assertFalse(textOnly.freeModel(FREE_ROUTER)!!.images)
    }

    @Test(expected = AiException::class)
    fun emptyCatalogDoesNotReplaceLastGoodList() {
        read(row("bad/no-price", prices = "null"))
    }

    @Test
    fun privateCatalogOnlyIncludesVerifiedModelsAndReappliesAfterToggleOff() {
        val listed = read(row(gemma, true), row("vision/collector:free", true), row("text/unknown:free"))
            .map { it.copy(privateProviders = if (it.id == gemma) setOf("verified") else emptySet()) }
        val initial = AppSettings(
            aiProvider = free.id, aiKeys = mapOf(free.id to "first"),
            favoriteModels = listOf(FavoriteModel(free.id, "vision/collector:free")),
        ).withFreeModels(listed)
        assertEquals(listOf(gemma, FREE_ROUTER), initial.modelChoices(free))
        assertTrue(initial.activeFavorites().isEmpty())
        val consent = initial.copy(allowFreeModelDataCollection = true,
            aiModels = mapOf(free.id to "vision/collector:free")).checkFreeModelConsent(initial)
        assertEquals("vision/collector:free", consent.modelFor(free))
        assertTrue("text/unknown:free" in consent.modelChoices(free))
        assertEquals("vision/collector:free", consent.activeFavorites().single().second)
        val off = consent.copy(allowFreeModelDataCollection = false)
        assertEquals(gemma, off.modelFor(free))
        assertFalse("vision/collector:free" in off.modelChoices(free))
        assertTrue(off.activeFavorites().isEmpty())
        assertFalse(consent.copy(aiKeys = mapOf(free.id to "second")).checkFreeModelConsent(consent).allowFreeModelDataCollection)
        assertFalse(consent.withoutFreeCoach().allowFreeModelDataCollection)
    }

    @Test
    fun privateEndpointListAndOldModelCacheFailClosed() {
        val ids = OpenRouterModels.readPrivateProviders(
            """{"data":[
                {"model_id":"safe/chat:free","tag":"provider","pricing":$zero,"safety_retention":false},
                {"model_id":"safe/chat:free","tag":"other","pricing":$zero,"safety_retention":true},
                {"model_id":"safe/chat:free","tag":"paid","pricing":{"prompt":"0","completion":"1"},"safety_retention":false},
                {"model_id":"unknown/chat:free","tag":"unknown","pricing":$zero},
                {"tag":"unknown"}]}""".byteInputStream(),
        )
        assertEquals(mapOf("safe/chat:free" to setOf("provider")), ids)
        val saved = AppJson.decodeFromString(AppSettings.serializer(),
            """{"freeModelWithCollection":"vision/old:free","freeModels":[{"id":"vision/old:free","name":"Old","images":true}]}""")
        assertEquals(listOf(FREE_ROUTER), saved.modelChoices(free))
        assertFalse(saved.allowFreeModelDataCollection)
    }

    @Test
    fun unreadablePrivacyRowsTriggerAShortRetryInsteadOfClearingTheCache() {
        for (body in listOf("""{"data":[]}""", """{"data":[{"tag":"provider"}]}""")) {
            val error = runCatching { OpenRouterModels.readPrivateProviders(body.byteInputStream()) }.exceptionOrNull()
            assertTrue(error is AiException)
        }
    }

    @Test
    fun missingPrivacyFeedPreservesKnownProvidersOnlyForStillFreeIds() {
        val old = read(row("first/text:free"), row("removed/paid"))
        val rows = read(row("first/text:free"), row("new/text:free")).map { it.copy(privateProviders = emptySet()) }
        val partial = FreeCatalog(rows, null).resolve(old)
        assertEquals(listOf("first/text:free"), AppSettings(freeModels = partial).visibleFreeModels().map { it.id })
        assertFalse(partial.last().hasVerifiedPrivateEndpoint)
        assertFalse(FreeCatalog(rows, emptyMap()).resolve(old).any { it.hasVerifiedPrivateEndpoint })
        assertFalse(FreeCatalog(rows, null).resolve(emptyList()).any { it.hasVerifiedPrivateEndpoint })
    }

    @Test
    fun legacyToolOnlyModelsCannotBeSelectedEvenWithDataCollectionOn() {
        val tools = FreeModel("scaledown/toolcall:free", "Toolcall", images = false)
        val old = AppSettings(freeModels = listOf(tools), aiModels = mapOf(free.id to tools.id),
            allowFreeModelDataCollection = true)
        assertFalse(tools.id in old.modelChoices(free))
        assertEquals(FREE_ROUTER, old.modelFor(free))
    }
}
