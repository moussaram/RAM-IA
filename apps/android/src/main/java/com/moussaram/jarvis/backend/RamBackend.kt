package com.moussaram.jarvis.backend

import kotlinx.coroutines.flow.StateFlow

interface RamBackend {
    val amplitude: StateFlow<Float>
    suspend fun listen(): String
    suspend fun think(prompt: String): String
    suspend fun speak(text: String)
}
