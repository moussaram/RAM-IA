package com.moussaram.jarvis.ui.state

/** Les 5 états de l'assistant, pilotent orbe, onde et légende. */
enum class AssistantState { IDLE, LISTENING, THINKING, SPEAKING, ERROR }

data class RamUiState(
    val state: AssistantState = AssistantState.IDLE,
    /** Niveau sonore normalisé 0f..1f (micro ou voix de synthèse). */
    val amplitude: Float = 0f,
    /** Texte affiché sous l'orbe : transcription, réponse ou message d'erreur. */
    val caption: String = "",
)
