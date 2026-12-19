package com.gymfit.app.ui.coach

import android.net.Uri
import com.gymfit.app.data.chat.VoiceNote
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.gymfit.app.data.settings.inputsFor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymfit.app.AppContainer
import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.ChatMessage
import com.gymfit.app.ai.GeneratedPlan
import com.gymfit.app.ai.PlanEditor
import com.gymfit.app.ai.PlanRequest
import com.gymfit.app.data.chat.ChatImageStore
import com.gymfit.app.data.chat.Conversation
import com.gymfit.app.data.chat.StoredChatImage
import com.gymfit.app.data.chat.StoredMessage
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.plans.Plan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class PromptAction { Edit, Undo, Delete }

/** State for the AI coach: the plan builder, the generated plan preview and the (saved) chat. */
class CoachViewModel(private val container: AppContainer) : ViewModel() {

    // Plan builder (a 5-step wizard)
    var step by mutableIntStateOf(0)
    var methodId by mutableStateOf(WorkoutMethods.PPL6.id)
    var goal by mutableStateOf(AiCoach.GOALS.first())
    var level by mutableStateOf(AiCoach.LEVELS[1])
    var equipment by mutableStateOf(Equipment.entries.toSet())
    var sessionMinutes by mutableIntStateOf(60)
    var exercisesPerDay by mutableIntStateOf(6)
    var customDays by mutableIntStateOf(4)
    var priorities by mutableStateOf(emptySet<Muscle>())
    var notes by mutableStateOf("")

    var generating by mutableStateOf(false)
        private set
    var result by mutableStateOf<GeneratedPlan?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    // Chat: stored on the phone, so it survives leaving the screen and restarting the app.
    val messages: StateFlow<List<StoredMessage>> =
        container.chats.messages.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val currentChatId = container.chats.state.map { it.currentId }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val conversations: StateFlow<List<Conversation>> =
        container.chats.state.map { it.conversations }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The plan the coach can see and edit: the active plan, else the most recently changed one. */
    val currentPlan: StateFlow<Plan?> = container.plans.state
        .map { s -> s.plans.firstOrNull { it.id == s.activePlanId } ?: s.plans.maxByOrNull { it.updatedAt } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    var sending by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set
    var pendingImages by mutableStateOf<List<StoredChatImage>>(emptyList())
        private set
    var attachingImages by mutableStateOf(false)
        private set

    private var planJob: Job? = null
    private var chatJob: Job? = null

    private var recordingJob: Job? = null
    private var finish = CompletableDeferred<Unit>()
    var recording by mutableStateOf(false)
        private set
    var elapsed by mutableIntStateOf(0)
        private set
    var micLevel by mutableStateOf(0f)
        private set
    val busy get() = recording || attachingImages || sending || generating

    fun reportError(message: String) { chatError = message }

    fun record() {
        if (busy || pendingImages.any { it.isAudio } || pendingImages.size >= ChatImageStore.MAX_ATTACHMENTS) return
        finish = CompletableDeferred()
        recording = true
        elapsed = 0
        micLevel = 0f
        chatError = null
        recordingJob = viewModelScope.launch {
            try {
                val bytes = VoiceNote.capture(finish) { seconds, peak -> elapsed = seconds; micLevel = peak }
                pendingImages = pendingImages + container.chats.imageStore.saveVoice(bytes)
            } catch (e: Exception) {
                if (e !is CancellationException) chatError = "Couldn’t record. Check microphone access and try a longer note."
            } finally {
                recording = false
            }
        }
    }

    fun finishRecording() { finish.complete(Unit) }
    fun cancelRecording() { recordingJob?.cancel() }

    fun importText(uri: Uri) {
        if (busy) return
        attachingImages = true
        viewModelScope.launch {
            try {
                val text = container.chats.imageStore.readText(uri)
                draft = listOf(draft, text).filter { it.isNotBlank() }.joinToString("\n\n")
                chatError = null
                focusDraft = true
            } catch (e: Exception) {
                if (e !is CancellationException) chatError = "Choose a UTF-8 text file up to 32 KB."
            } finally {
                attachingImages = false
            }
        }
    }

    fun stopReply() {
        chatJob?.cancel()
        chatError = "Response stopped."
    }

    var draft by mutableStateOf("")
    var focusDraft by mutableStateOf(false)

    internal fun changePrompt(message: StoredMessage, action: PromptAction) {
        if (busy) return
        if (action != PromptAction.Delete && (draft.isNotEmpty() || pendingImages.isNotEmpty())) return
        attachingImages = true
        viewModelScope.launch {
            try {
                when (action) {
                    PromptAction.Edit -> {
                        pendingImages = container.chats.imageStore.duplicate(message.images)
                        draft = message.content
                        focusDraft = true
                    }
                    PromptAction.Undo -> {
                        val restored = container.chats.removeTurn(message.id, true) ?: return@launch
                        pendingImages = restored.images
                        draft = restored.content
                        focusDraft = true
                        chatError = null
                    }
                    PromptAction.Delete -> {
                        val latest = messages.value.lastOrNull { it.fromUser }?.id == message.id
                        if (container.chats.removeTurn(message.id, false) != null && latest) chatError = null
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                chatError = "Couldn't update the prompt. Please try again."
            } finally {
                attachingImages = false
            }
        }
    }

    fun addImages(uris: List<Uri>, audio: Boolean = false, camera: Boolean = false) {
        if (busy) return
        if (uris.isEmpty()) return
        val remaining = ChatImageStore.MAX_ATTACHMENTS - pendingImages.size
        if (remaining <= 0) return
        val toLoad = uris.take(remaining)
        viewModelScope.launch {
            attachingImages = true
            chatError = null
            try {
                val store = container.chats.imageStore
                val saved = toLoad.mapNotNull { if (audio) store.saveAudio(it) else store.saveFromUri(it, camera) }
                if (saved.isNotEmpty()) pendingImages = (pendingImages + saved).take(ChatImageStore.MAX_ATTACHMENTS)
                if (saved.size < toLoad.size) {
                    chatError = if (audio) "Choose an MP3 or WAV file up to 4 MB." else if (saved.isEmpty()) {
                        "Couldn't read the selected photo. Try another image."
                    } else {
                        "Some photos couldn't be attached."
                    }
                }
            } finally {
                attachingImages = false
            }
        }
    }

    fun removePendingImage(fileName: String) {
        val current = pendingImages
        pendingImages = current.filterNot { it.fileName == fileName }
        viewModelScope.launch(Dispatchers.IO) { container.chats.imageStore.deleteFiles(listOf(fileName)) }
    }

    fun clearPendingImages() {
        val toDelete = pendingImages.map { it.fileName }
        pendingImages = emptyList()
        if (toDelete.isNotEmpty()) viewModelScope.launch(Dispatchers.IO) { container.chats.imageStore.deleteFiles(toDelete) }
    }

    fun generate() {
        val method = WorkoutMethods.byId(methodId) ?: return
        planJob?.cancel()
        error = null
        result = null
        generating = true
        planJob = viewModelScope.launch {
            try {
                result = container.coach.generatePlan(
                    PlanRequest(method, goal, level, equipment, sessionMinutes, exercisesPerDay, priorities, customDays, notes),
                )
            } catch (e: Exception) {
                if (e !is CancellationException) error = e.message ?: "Something went wrong."
            } finally {
                generating = false
            }
        }
    }

    fun send(text: String) {
        if ((text.isBlank() && pendingImages.isEmpty()) || busy) return
        val attached = pendingImages
        pendingImages = emptyList()
        chatError = null
        sending = true
        chatJob = viewModelScope.launch {
            try {
                container.chats.append(StoredMessage(role = StoredMessage.USER, content = text.trim(), images = attached))
                answer()
            } catch (e: Exception) {
                if (e !is CancellationException) chatError = e.message ?: "Something went wrong."
            } finally {
                sending = false
            }
        }
    }

    /** Asks again after an error, for the last message the user sent. */
    fun retry() {
        if (busy || messages.value.lastOrNull()?.fromUser != true) return
        chatError = null
        sending = true
        chatJob = viewModelScope.launch {
            try {
                answer()
            } catch (e: Exception) {
                if (e !is CancellationException) chatError = e.message ?: "Something went wrong."
            } finally {
                sending = false
            }
        }
    }

    private suspend fun toChatMessages(stored: List<StoredMessage>): List<ChatMessage> {
        val settings = container.settings.current()
        val ep = settings.activeEndpoint() ?: error("Choose a model first.")
        val inputs = settings.inputsFor(ep)
        // Attach base64 images for only the 4 most recent messages that include images to keep payloads bounded.
        val imageMessageIds = stored.filter { it.images.isNotEmpty() }.takeLast(4).map { it.id }.toSet()
        return stored.map { m ->
            val latest = m.id == stored.lastOrNull()?.id
            val media = if (m.id in imageMessageIds) m.images.mapNotNull { file ->
                val accepted = if (file.isAudio) latest && inputs.audio else inputs.photos
                if (accepted) container.chats.imageStore.loadBase64(file) else null
            } else emptyList()
            if (latest && media.size != m.images.size) error("Check the attachments or choose a model that accepts them.")
            val (audio, images) = media.partition { it.mimeType.startsWith("audio/") }
            val content = if (media.size < m.images.size) m.content.ifBlank { "[Earlier attachment omitted]" } else m.content
            m.toChat().copy(content = content, images = images, audio = audio)
        }
    }

    /** Gets the coach's reply to the saved conversation and applies any plan changes it makes. */
    private suspend fun answer() {
        val history = toChatMessages(container.chats.messages.first())
        currentCoroutineContext().ensureActive()
        val plan = currentPlan.value
        val reply = container.coach.chat(history, plan)
        currentCoroutineContext().ensureActive()
        var message = StoredMessage(role = StoredMessage.ASSISTANT, content = reply.text)
        if (plan != null && reply.edits.isNotEmpty()) {
            val result = PlanEditor.apply(plan, reply.edits, ::findExercise)
            val skipped = result.skipped.map { "Skipped: $it" }
            message = if (result.applied.isNotEmpty()) {
                container.plans.update(plan.id) { result.plan }
                val after = container.plans.get(plan.id)?.updatedAt ?: 0
                message.copy(changes = result.applied + skipped, planName = plan.name, planId = plan.id, before = plan, afterUpdatedAt = after)
            } else {
                message.copy(changes = skipped, planName = plan.name)
            }
        }
        if (message.content.isBlank()) message = message.copy(content = if (message.changes.isNotEmpty()) "Done." else "…")
        container.chats.append(message)
    }

    /** Exact matches only: an id from the library or an exercise's full name. */
    private fun findExercise(ref: String): Exercise? {
        val catalog = container.catalog
        val r = ref.trim()
        return catalog.get(r)
            ?: catalog.get(r.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_'))
            ?: catalog.all.firstOrNull { it.name.equals(r, ignoreCase = true) }
    }

    /** Undo is offered only while nothing else has changed the plan since this reply changed it. */
    fun canUndo(m: StoredMessage, plan: Plan?): Boolean =
        m.before != null && !m.undone && plan != null && plan.id == m.planId && plan.updatedAt == m.afterUpdatedAt

    fun undo(m: StoredMessage) {
        val before = m.before ?: return
        viewModelScope.launch {
            container.plans.update(m.planId) { before }
            container.chats.updateMessage(m.id) { it.copy(undone = true) }
        }
    }

    /** Builds a plan from the conversation and shows it in the plan builder preview. */
    fun planFromChat(onReady: () -> Unit) {
        if (messages.value.isEmpty() || generating) return
        error = null
        result = null
        generating = true
        planJob = viewModelScope.launch {
            try {
                result = container.coach.planFromChat(toChatMessages(messages.value))
                onReady()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = e.message ?: "Something went wrong."
                onReady()
            } finally {
                generating = false
            }
        }
    }

    fun cancel() {
        planJob?.cancel()
        generating = false
    }

    fun newChat() {
        if (busy) return
        chatJob?.cancel()
        sending = false
        chatError = null
        draft = ""
        clearPendingImages()
        viewModelScope.launch { container.chats.newChat() }
    }

    fun openChat(id: String) {
        if (busy) return
        chatJob?.cancel()
        sending = false
        chatError = null
        draft = ""
        clearPendingImages()
        viewModelScope.launch { container.chats.open(id) }
    }

    fun renameChat(id: String, title: String) {
        if (busy || title.isBlank()) return
        viewModelScope.launch {
            try {
                container.chats.rename(id, title)
            } catch (_: java.io.IOException) {
                chatError = "Couldn't save the chat name. Try again."
            }
        }
    }

    fun deleteChat(id: String) {
        if (busy) return
        viewModelScope.launch {
            if (container.chats.state.first().currentId == id) {
                draft = ""
                clearPendingImages()
                chatError = null
            }
            container.chats.delete(id)
        }
    }

    fun discardResult() {
        result = null
        step = 0
    }

    fun save(onSaved: (String) -> Unit) {
        val plan = result?.plan ?: return
        viewModelScope.launch {
            container.plans.save(plan, makeActive = true)
            result = null
            step = 0
            onSaved(plan.id)
        }
    }
}
