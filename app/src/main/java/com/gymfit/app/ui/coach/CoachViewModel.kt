package com.gymfit.app.ui.coach

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymfit.app.AppContainer
import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.ChatMessage
import com.gymfit.app.ai.GeneratedPlan
import com.gymfit.app.ai.PlanRequest
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** State for the AI coach: the plan builder form, generated plan preview and chat. */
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

    // Chat
    val messages = mutableStateListOf<ChatMessage>()
    var sending by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set

    private var planJob: Job? = null
    private var chatJob: Job? = null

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
                if (e !is kotlinx.coroutines.CancellationException) error = e.message ?: "Something went wrong."
            } finally {
                generating = false
            }
        }
    }

    fun send(text: String) {
        if (text.isBlank() || sending) return
        messages += ChatMessage(ChatMessage.Role.USER, text.trim())
        chatError = null
        sending = true
        chatJob = viewModelScope.launch {
            try {
                messages += ChatMessage(ChatMessage.Role.ASSISTANT, container.coach.chat(messages.toList()).trim())
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) chatError = e.message ?: "Something went wrong."
            } finally {
                sending = false
            }
        }
    }

    /** Builds a plan from the conversation and shows it in the plan builder preview. */
    fun planFromChat(onReady: () -> Unit) {
        if (messages.isEmpty() || generating) return
        error = null
        result = null
        generating = true
        planJob = viewModelScope.launch {
            try {
                result = container.coach.planFromChat(messages.toList())
                onReady()
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) error = e.message ?: "Something went wrong."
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

    fun clearChat() {
        chatJob?.cancel()
        sending = false
        messages.clear()
        chatError = null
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
