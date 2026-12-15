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
)

@Serializable
data class ChatState(
    val conversations: List<Conversation> = emptyList(),
    /** Open conversation; null means a new, empty chat. */
    val currentId: String? = null,
) {
    val current: Conversation? get() = conversations.firstOrNull { it.id == currentId }
}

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
    corruptionHandler = ReplaceFileCorruptionHandler { ChatState() },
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
                s.copy(conversations = (listOf(c) + s.conversations).take(MAX_CONVERSATIONS), currentId = c.id)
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

    suspend fun updateMessage(id: String, transform: (StoredMessage) -> StoredMessage) {
        store.updateData { s ->
            s.copy(conversations = s.conversations.map { c ->
                if (c.messages.none { it.id == id }) c else c.copy(messages = c.messages.map { if (it.id == id) transform(it) else it })
            })
        }
    }

    suspend fun newChat() = store.updateData { it.copy(currentId = null) }

    suspend fun open(id: String) = store.updateData { s -> if (s.conversations.any { it.id == id }) s.copy(currentId = id) else s }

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

    private fun titleFrom(m: StoredMessage): String = when {
        !m.fromUser -> ""
        m.content.isNotBlank() -> m.content.trim().lineSequence().first().take(60)
        m.images.size == 1 -> "Photo"
        m.images.isNotEmpty() -> "${m.images.size} photos"
        else -> ""
    }

    private companion object {
        const val MAX_CONVERSATIONS = 50
        const val MAX_MESSAGES = 200
    }
}
