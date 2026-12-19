package com.gymfit.app.data.chat

import com.gymfit.app.core.AppJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTitleTest {
    private val first = StoredMessage(id = "first", role = StoredMessage.USER, content = "Original prompt")
    private val chat = Conversation(id = "a", title = first.content, createdAt = 1, updatedAt = 2, messages = listOf(first))
    private val other = Conversation(id = "b", title = "Another chat", createdAt = 3, updatedAt = 4)
    private val state = ChatState(listOf(chat, other), currentId = other.id)

    @Test
    fun renamePersistsWithoutChangingChatHistoryOrderOrActiveSelection() {
        val renamed = state.withRenamedChat(chat.id, "  Leg day notes  ")
        val encoded = AppJson.encodeToString(ChatState.serializer(), renamed)
        val restored = AppJson.decodeFromString(ChatState.serializer(), encoded)

        assertEquals(other.id, restored.currentId)
        assertEquals(listOf(chat.id, other.id), restored.conversations.map { it.id })
        assertEquals(chat.copy(title = "Leg day notes", hasCustomTitle = true), restored.conversations.first())
        assertEquals(other, restored.current)
    }

    @Test
    fun invalidNamesDoNothing() {
        assertSame(state, state.withRenamedChat(chat.id, "   "))
        assertSame(state, state.withRenamedChat("missing", "New name"))
        assertEquals(MAX_CHAT_TITLE_LENGTH, state.withRenamedChat(chat.id, "x".repeat(200)).conversations.first().title.length)
    }

    @Test
    fun removingTheOriginalPromptDoesNotOverwriteAManualTitle() {
        val oldState = AppJson.decodeFromString(ChatState.serializer(),
            """{"conversations":[{"id":"a","title":"Original prompt"}]}""")
        assertFalse(oldState.conversations.single().hasCustomTitle)
        assertEquals("Next prompt", chat.titleAfterRemovingTurn(first.id) { "Next prompt" })
        val named = state.withRenamedChat(chat.id, "My title").conversations.first()
        assertTrue(named.hasCustomTitle)
        assertEquals("My title", named.titleAfterRemovingTurn(first.id) { "Next prompt" })
    }
}
