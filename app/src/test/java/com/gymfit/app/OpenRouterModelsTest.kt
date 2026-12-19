package com.gymfit.app

import com.gymfit.app.ai.AiException
import com.gymfit.app.ai.AiProvider
import com.gymfit.app.ai.FREE_ROUTER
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

    @Test
    fun picksAVisionModelAndOnlyListsZeroCostChatChoices() {
        val result = read(
            row("text/chat:free"), row("vision/other:free", true), row(gemma, true), row(gemma, true),
            row("~alias/latest:free"), row(FREE_ROUTER, true),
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
    fun prefersOtherVisionOptionsWhenGemmaIsGoneAndFallsBackToFreeRouterWithoutVision() {
        val text = row("test/text:free")
        val one = AppSettings().withFreeModels(read(text, row("alt/photo:free", true)))
        assertEquals("alt/photo:free", one.modelFor(free))
        assertEquals(FREE_ROUTER, one.withFreeModels(read(text)).modelFor(free))
    }

    @Test(expected = AiException::class)
    fun emptyCatalogDoesNotReplaceLastGoodList() {
        read(row("bad/no-price", prices = "null"))
    }

    @Test
    fun consentCannotFollowAnAccountOrModelChangeOrApplyToTheRouter() {
        val initial = AppSettings(
            aiProvider = free.id,
            aiKeys = mapOf(free.id to "first", "openai" to "key"),
            freeModels = read(row(gemma, true), row("alt/photo:free", true)),
        )
        val consent = initial.copy(freeModelWithCollection = gemma).checkFreeModelConsent(initial)
        assertEquals(gemma, consent.freeModelWithCollection)
        val router = initial.copy(aiModels = mapOf(free.id to FREE_ROUTER))
        assertEquals(null, router.copy(freeModelWithCollection = FREE_ROUTER).checkFreeModelConsent(router).freeModelWithCollection)
        for (changed in listOf(
            consent.copy(aiProvider = "openai"),
            consent.copy(aiKeys = mapOf(free.id to "second")),
            consent.copy(aiModels = mapOf(free.id to "alt/photo:free")),
            consent.withFreeModels(read(row("alt/photo:free", true))),
            consent.withoutFreeCoach(),
        )) {
            assertEquals(null, changed.checkFreeModelConsent(consent).freeModelWithCollection)
        }
    }
}
