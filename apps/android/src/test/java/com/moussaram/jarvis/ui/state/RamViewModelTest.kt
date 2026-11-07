package com.moussaram.jarvis.ui.state

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.moussaram.jarvis.backend.FakeRamBackend
import com.moussaram.jarvis.backend.RamBackend

@OptIn(ExperimentalCoroutinesApi::class)
class RamViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun fakeBackendCompletesFullCycle() = runTest(dispatcher) {
        val backend = FakeRamBackend()
        val model = RamViewModel(backend)
        val observed = mutableListOf<AssistantState>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.ui.collect { observed += it.state } }
        model.onMicClick()
        advanceUntilIdle()
        assertEquals(AssistantState.IDLE, model.ui.value.state)
        assertContainsInOrder(observed, AssistantState.LISTENING, AssistantState.THINKING, AssistantState.SPEAKING, AssistantState.IDLE)
        collector.cancel()
    }

    @Test fun secondTapCancelsCycle() = runTest(dispatcher) {
        val model = RamViewModel(FakeRamBackend())
        model.onMicClick()
        runCurrent()
        assertEquals(AssistantState.LISTENING, model.ui.value.state)
        model.onMicClick()
        advanceUntilIdle()
        assertEquals(AssistantState.IDLE, model.ui.value.state)
    }

    @Test fun backendFailureSetsError() = runTest(dispatcher) {
        val backend = object : RamBackend {
            override val amplitude = MutableStateFlow(0f)
            override suspend fun listen() = "bonjour"
            override suspend fun think(prompt: String): String = error("Le serveur est indisponible.")
            override suspend fun speak(text: String) = Unit
        }
        val model = RamViewModel(backend)
        model.onMicClick()
        advanceUntilIdle()
        assertEquals(AssistantState.ERROR, model.ui.value.state)
        assertEquals("Le serveur est indisponible.", model.ui.value.caption)
    }

    private fun assertContainsInOrder(actual: List<AssistantState>, vararg expected: AssistantState) {
        var index = 0
        expected.forEach { state ->
            val relative = actual.drop(index).indexOf(state)
            assertTrue("État $state manquant dans $actual", relative >= 0)
            index += relative + 1
        }
    }
}
