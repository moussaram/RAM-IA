package com.moussaram.jarvis.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.moussaram.jarvis.backend.RamBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RamViewModel(private val backend: RamBackend) : ViewModel() {

    private val _ui = MutableStateFlow(RamUiState())
    val ui: StateFlow<RamUiState> = _ui.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            backend.amplitude.collect { level -> _ui.update { it.copy(amplitude = level) } }
        }
        viewModelScope.launch {
            backend.pendingPlan.collect { plan -> _ui.update { it.copy(pendingPlan = plan) } }
        }
    }

    /** Un appui lance le cycle écoute → réflexion → parole. Un second appui l'interrompt. */
    fun onMicClick() {
        if (_ui.value.pendingPlan != null) {
            set(AssistantState.IDLE, "Confirme ou annule d'abord l'action proposée.")
            return
        }
        if (job?.isActive == true) {
            job?.cancel()
            set(AssistantState.IDLE, "")
            return
        }
        job = viewModelScope.launch {
            try {
                set(AssistantState.LISTENING, "Je vous écoute…")
                val question = backend.listen()
                set(AssistantState.THINKING, question)
                val answer = backend.think(question)
                set(AssistantState.SPEAKING, answer)
                backend.speak(answer)
                set(AssistantState.IDLE, "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                set(AssistantState.ERROR, e.message ?: "Une erreur est survenue. Réessayez.")
            }
        }
    }

    fun onConfirmAction() {
        if (_ui.value.isExecutingAction) return
        viewModelScope.launch {
            _ui.update { it.copy(isExecutingAction = true, caption = "Exécution de l'action confirmée…") }
            try {
                val message = backend.confirmPendingPlan()
                set(AssistantState.IDLE, message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                set(AssistantState.ERROR, e.message ?: "L'action n'a pas pu être exécutée.")
            } finally {
                _ui.update { it.copy(isExecutingAction = false) }
            }
        }
    }

    fun onCancelAction() {
        if (_ui.value.isExecutingAction) return
        viewModelScope.launch {
            runCatching { backend.cancelPendingPlan() }
                .onSuccess { set(AssistantState.IDLE, "Action annulée. Rien n'a été exécuté.") }
                .onFailure { set(AssistantState.ERROR, it.message ?: "Impossible d'annuler l'action.") }
        }
    }

    fun onPermissionDenied() =
        set(AssistantState.ERROR, "Autorisez le micro dans les réglages pour parler à RAM.")

    private fun set(state: AssistantState, caption: String) =
        _ui.update { it.copy(state = state, caption = caption) }

    companion object {
        fun factory(backend: RamBackend) = viewModelFactory {
            initializer { RamViewModel(backend) }
        }
    }
}
