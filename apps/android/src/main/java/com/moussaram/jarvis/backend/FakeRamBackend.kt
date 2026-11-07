package com.moussaram.jarvis.backend

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

class FakeRamBackend : RamBackend {
    private val level = MutableStateFlow(0f)
    override val amplitude: StateFlow<Float> = level.asStateFlow()
    override suspend fun listen(): String {
        try { repeat(35) { level.value = Random.nextFloat(); delay(80) } }
        finally { level.value = 0f }
        return "Quelle est la météo à Cotonou ?"
    }
    override suspend fun think(prompt: String): String {
        delay(1600)
        return "Il fait 31 degrés à Cotonou, avec un ciel dégagé."
    }
    override suspend fun speak(text: String) {
        try { repeat(45) { level.value = Random.nextFloat() * .85f; delay(80) } }
        finally { level.value = 0f }
    }
}
