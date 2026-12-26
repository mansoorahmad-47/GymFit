package com.gymfit.app.data.chat

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import com.gymfit.app.ai.ChatMessage
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.InputStream
import java.io.OutputStream

/** One chat message. [changes] lists the plan edits the coach made with this reply. */
@Serializable
data class StoredMessage(
    val id: String = newId(),
    val role: String,
    val content: String,
    val at: Long = System.currentTimeMillis(),
    val changes: List<String> = emptyList(),
    val planName: String = "",
    val undone: Boolean = false,
    /** For undo: the plan before this reply changed it, and its updatedAt right after the change. */
    val planId: String = "",
    val before: Plan? = null,
    val afterUpdatedAt: Long = 0,
    val images: List<StoredChatImage> = emptyList(),
) {
    val fromUser: Boolean get() = role == USER

    fun toChat() = ChatMessage(if (fromUser) ChatMessage.Role.USER else ChatMessage.Role.ASSISTANT, content)

    companion object {
        const val USER = "user"
        const val ASSISTANT = "assistant"
    }
}

@Serializable
data class Conversation(
    val id: String = newId(),
    val title: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<StoredMessage> = emptyList(),
    val hasCustomTitle: Boolean = false,
)

internal fun List<StoredMessage>.turnAt(id: String): List<StoredMessage> {
    val start = indexOfFirst { it.fromUser && it.id == id }
    if (start < 0) return emptyList()
    return listOf(this[start]) + drop(start + 1).takeWhile { !it.fromUser }
}

@Serializable
data class ChatState(
    val conversations: List<Conversation> = emptyList(),
    /** Open conversation; null means a new, empty chat. */
    val currentId: String? = null,
    /** The file was damaged and started again empty; the copy in Google Drive can fill it. */
    val lost: Boolean = false,
) {
    val current: Conversation? get() = conversations.firstOrNull { it.id == currentId }

    internal fun withRenamedChat(id: String, title: String): ChatState {
        val clean = title.trim().take(MAX_CHAT_TITLE_LENGTH).trimEnd()
        if (clean.isBlank() || conversations.none { it.id == id }) return this
        return copy(conversations = conversations.map { chat ->
            if (chat.id == id) chat.copy(title = clean, hasCustomTitle = true) else chat
        })
    }
}

internal const val MAX_CHAT_TITLE_LENGTH = 100

internal fun Conversation.titleAfterRemovingTurn(removedId: String, suggestedTitle: () -> String): String =
    if (!hasCustomTitle && messages.firstOrNull()?.id == removedId) suggestedTitle() else title

object ChatSerializer : Serializer<ChatState> {
    override val defaultValue = ChatState()

    override suspend fun readFrom(input: InputStream): ChatState = try {
        AppJson.decodeFromString(ChatState.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Cannot read chats", e)
    }

    override suspend fun writeTo(t: ChatState, output: OutputStream) {
        output.write(AppJson.encodeToString(ChatState.serializer(), t).encodeToByteArray())
    }
}

private val Context.chatStore: DataStore<ChatState> by dataStore(
    fileName = "chats.json",
    serializer = ChatSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { ChatState(lost = true) },
)

/** Keeps AI coach conversations on the phone so they survive leaving the screen or restarting the app. */
class ChatRepository(context: Context) {

    private val store = context.applicationContext.chatStore
    val imageStore = ChatImageStore(context)

    val state: Flow<ChatState> = store.data
    val messages: Flow<List<StoredMessage>> = store.data.map { it.current?.messages.orEmpty() }

    /** Adds [message] to the open conversation, starting one if needed. */
    suspend fun append(message: StoredMessage) {
        store.updateData { s ->
            val now = System.currentTimeMillis()
            val open = s.current
            if (open == null) {
                val c = Conversation(title = titleFrom(message), createdAt = now, updatedAt = now, messages = listOf(message))
                // Two phones together can have more chats than one; a new chat then replaces only the oldest.
                s.copy(conversations = (listOf(c) + s.conversations).take(maxOf(MAX_CONVERSATIONS, s.conversations.size)), currentId = c.id)
            } else {
                val c = open.copy(
                    title = open.title.ifBlank { titleFrom(message) },
                    updatedAt = now,
                    messages = (open.messages + message).takeLast(MAX_MESSAGES),
                )
                s.copy(conversations = listOf(c) + s.conversations.filterNot { it.id == c.id })
            }
        }
    }

    suspend fun removeTurn(id: String, restoreDraft: Boolean): StoredMessage? {
        var removed = emptyList<StoredMessage>()
        store.updateData { state ->
            val chat = state.current ?: return@updateData state
            val turn = chat.messages.turnAt(id)
            if (turn.isEmpty() || (restoreDraft && turn.last() != chat.messages.last())) return@updateData state
            removed = turn
            val remaining = chat.messages - turn.toSet()
            val others = state.conversations.filterNot { it.id == chat.id }
            if (remaining.isEmpty()) state.copy(currentId = null, conversations = others)
            else {
                val title = chat.titleAfterRemovingTurn(id) {
                    remaining.firstOrNull { it.fromUser }?.let(::titleFrom).orEmpty()
                }
                state.copy(conversations = listOf(chat.copy(messages = remaining, title = title, updatedAt = System.currentTimeMillis())) + others)
            }
        }
        val discarded = if (restoreDraft) removed.drop(1) else removed
        withContext(Dispatchers.IO) { imageStore.deleteFiles(discarded.flatMap { it.images }.map { it.fileName }) }
        return removed.firstOrNull()
    }

    suspend fun updateMessage(id: String, transform: (StoredMessage) -> StoredMessage) {
        store.updateData { s ->
            s.copy(conversations = s.conversations.map { c ->
                if (c.messages.none { it.id == id }) c else c.copy(messages = c.messages.map { if (it.id == id) transform(it) else it })
            })
        }
    }

    /** For chats that come back from the user's Google Drive. */
    suspend fun restore(change: (List<Conversation>) -> List<Conversation>) {
        var unused = emptyList<String>()
        store.updateData { s ->
            val chats = change(s.conversations)
            unused = s.conversations.files() - chats.files().toSet()
            s.copy(conversations = chats, lost = false)
        }
        if (unused.isNotEmpty()) withContext(Dispatchers.IO) { imageStore.deleteFiles(unused) }
    }

    suspend fun newChat() = store.updateData { it.copy(currentId = null) }

    suspend fun open(id: String) = store.updateData { s -> if (s.conversations.any { it.id == id }) s.copy(currentId = id) else s }

    suspend fun rename(id: String, title: String) = store.updateData { it.withRenamedChat(id, title) }

    suspend fun delete(id: String) {
        var filesToDelete: List<String> = emptyList()
        store.updateData { s ->
            filesToDelete = s.conversations
                .filter { it.id == id }
                .flatMap { c -> c.messages.flatMap { m -> m.images.map { it.fileName } } }
            s.copy(conversations = s.conversations.filterNot { it.id == id }, currentId = s.currentId.takeUnless { it == id })
        }
        if (filesToDelete.isNotEmpty()) {
            withContext(Dispatchers.IO) { imageStore.deleteFiles(filesToDelete) }
        }
    }

    private fun List<Conversation>.files() = flatMap { c -> c.messages.flatMap { m -> m.images.map { it.fileName } } }

    private fun titleFrom(m: StoredMessage): String = when {
        !m.fromUser -> ""
        m.content.isNotBlank() -> m.content.trim().lineSequence().first().take(60)
        m.images.any { it.isAudio } -> "Audio"
        m.images.size == 1 -> "Photo"
        m.images.isNotEmpty() -> "${m.images.size} photos"
        else -> ""
    }

    internal companion object {
        const val MAX_CONVERSATIONS = 50
        const val MAX_MESSAGES = 200
    }
}
