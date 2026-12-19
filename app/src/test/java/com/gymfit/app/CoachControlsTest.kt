package com.gymfit.app

import com.gymfit.app.ai.AiProvider
import com.gymfit.app.data.chat.StoredMessage
import com.gymfit.app.data.chat.turnAt
import com.gymfit.app.data.chat.VoiceNote
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.ModelInputs
import com.gymfit.app.data.settings.inputsFor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachControlsTest {
    private val ep = AiEndpoint("local", AiProvider.CUSTOM, "Local", "Local")

    @Test
    fun modelFiltersMatchOnlyTheRequestedInputCombination() {
        val options = listOf(ModelInputs(), ModelInputs(true), ModelInputs(true, true))
        val catalog = options.map { it.copy(features = listOf("Reasoning")) } + ModelInputs(audio = true)
        options.forEachIndexed { index, filter ->
            assertEquals(listOf(catalog[index]), catalog.filter { it.matchesInputs(filter) })
        }
    }

    @Test
    fun voiceNoteProducesBoundedMonoPcmWav() {
        val data = ByteArray(16000 * 2 * VoiceNote.LIMIT)
        val wav = VoiceNote.wav(data)
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertTrue(wav.size <= 4 * 1024 * 1024)
        assertEquals("RIFF", wav.decodeToString(0, 4))
        assertEquals("WAVE", wav.decodeToString(8, 12))
        assertEquals(wav.size - 8, header.getInt(4))
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(16000, header.getInt(24))
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(data.size, header.getInt(40))
    }

    @Test
    fun modelSelectionUsesReportedInputsThenScopedOverrides() {
        val model = "nvidia/nemotron-3-ultra-550b-a55b"
        val settings = AppSettings()
        assertEquals("Text only", settings.inputsFor(ep, model).label)
        assertEquals("Photos + audio + text", settings.inputsFor(ep, "nvidia/nemotron-3-nano-omni-30b").label)
        assertEquals("Photos + text", settings.inputsFor(ep, "qwen/qwen3-vl").label)
        val info = Json.parseToJsonElement("""{"architecture":{"input_modalities":["text","audio"]}}""").jsonObject
        val reported = requireNotNull(ModelInputs.reported(info))
        val cached = settings.copy(modelInputs = mapOf(ep.id to mapOf(model to reported)))
        assertEquals("Audio + text", cached.inputsFor(ep, model).label)
        val manual = cached.copy(inputOverrides = mapOf(settings.modelKey(ep.id, model) to ModelInputs(true)))
        assertEquals("Photos + text", manual.inputsFor(ep, model).label)
        assertEquals("Text only", manual.inputsFor(ep.copy(id = "other"), model).label)
    }

    @Test
    fun deletingOneTurnPreservesFollowingAndUnansweredPrompts() {
        val first = StoredMessage(role = StoredMessage.USER, content = "first")
        val reply = StoredMessage(role = StoredMessage.ASSISTANT, content = "reply")
        val failed = StoredMessage(role = StoredMessage.USER, content = "failed")
        val next = StoredMessage(role = StoredMessage.USER, content = "next")
        val history = listOf(first, reply, failed, next)
        assertEquals(listOf(first, reply), history.turnAt(first.id))
        assertEquals(listOf(failed), history.turnAt(failed.id))
        assertTrue(history.turnAt(reply.id).isEmpty())
        assertTrue(history.turnAt("missing").isEmpty())
    }
}
