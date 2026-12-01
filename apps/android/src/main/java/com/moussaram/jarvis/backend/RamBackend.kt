package com.moussaram.jarvis.backend

import com.ramia.core.domain.AgentPlan
import kotlinx.coroutines.flow.StateFlow

interface RamBackend {
    val amplitude: StateFlow<Float>
    val pendingPlan: StateFlow<AgentPlan?>
    suspend fun listen(): String
    suspend fun think(prompt: String): String
    suspend fun confirmPendingPlan(): String
    suspend fun cancelPendingPlan()
    suspend fun speak(text: String)
}
