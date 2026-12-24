package com.gymfit.app.ui.food

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymfit.app.AppContainer
import com.gymfit.app.ai.AiException
import com.gymfit.app.data.chat.StoredChatImage
import com.gymfit.app.data.food.Food
import com.gymfit.app.data.food.FoodEntry
import com.gymfit.app.data.food.energy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/** Food being looked at by the AI, before it goes in the diary. */
data class FoodDraft(
    val photo: StoredChatImage? = null,
    val description: String = "",
    val analysing: Boolean = true,
    val food: Food? = null,
    val error: String? = null,
    val portion: Double = 1.0,
)

class FoodViewModel(private val container: AppContainer) : ViewModel() {

    var draft by mutableStateOf<FoodDraft?>(null)
        private set
    private var job: Job? = null

    fun scan(uri: Uri, camera: Boolean) {
        dismiss()
        draft = FoodDraft()
        job = viewModelScope.launch {
            val photo = container.chats.imageStore.saveFromUri(uri, camera)
            draft = if (photo == null) FoodDraft(analysing = false, error = "Couldn’t read the photo. Try another one.") else FoodDraft(photo)
            if (photo != null) analyse()
        }
    }

    fun describe(text: String) {
        dismiss()
        draft = FoodDraft(description = text)
        job = viewModelScope.launch { analyse() }
    }

    /** Asks again, with [note] added to what the AI is told about the meal. */
    fun retry(note: String = "") {
        val d = draft ?: return
        job?.cancel()
        draft = d.copy(description = listOf(d.description, note).filter { it.isNotBlank() }.joinToString("\n"), analysing = true, error = null)
        job = viewModelScope.launch { analyse() }
    }

    fun setPortion(portion: Double) {
        draft = draft?.copy(portion = portion)
    }

    fun add(date: LocalDate) {
        val d = draft ?: return
        val entry = FoodEntry(date.toString(), d.food ?: return, d.portion)
        container.appScope.launch { container.food.save(entry) }
        dismiss()
    }

    fun dismiss() {
        job?.cancel()
        // The photo is only needed while the result is on screen.
        draft?.photo?.let { photo -> container.appScope.launch(Dispatchers.IO) { container.chats.imageStore.deleteFiles(listOf(photo.fileName)) } }
        draft = null
    }

    override fun onCleared() = dismiss()

    private suspend fun analyse() {
        val d = draft ?: return
        draft = try {
            val photo = d.photo?.let { container.chats.imageStore.loadBase64(it) ?: throw AiException("Couldn’t read the photo. Try another one.") }
            d.copy(analysing = false, food = container.coach.analyseFood(photo, d.description, aboutToday()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            d.copy(analysing = false, error = (e as? AiException)?.message ?: "Something went wrong. Try again.")
        }
    }

    /** The user's goal and what is eaten today, so the good and bad points fit them. */
    private suspend fun aboutToday(): String {
        val today = LocalDate.now()
        val food = container.food.state.first()
        val profile = food.profile ?: return ""
        val day = food.energy(today, container.steps.history.first(), container.log.state.first(), container.plans.state.first().plans) ?: return ""
        return "The user's goal: ${profile.goalOn(today).label}. Eaten today before this: ${day.eaten} of ${day.target} kcal, " +
            "${food.eaten(today).protein.roundToInt()} of ${profile.proteinTarget} g protein."
    }
}
