package com.moussaram.jarvis.backend

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.SpeechRecognizer.ERROR_AUDIO
import android.speech.SpeechRecognizer.ERROR_CLIENT
import android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
import android.speech.SpeechRecognizer.ERROR_NETWORK
import android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT
import android.speech.SpeechRecognizer.ERROR_NO_MATCH
import android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY
import android.speech.SpeechRecognizer.ERROR_SERVER
import android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT
import android.speech.SpeechRecognizer.ERROR_TOO_MANY_REQUESTS
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.ViewModel
import com.ramia.data.network.RamApi
import com.ramia.agent.AgentOrchestrator
import com.ramia.core.domain.AgentPlan
import com.ramia.core.domain.AgentStep
import com.ramia.core.domain.RiskLevel
import com.ramia.phone.AndroidActionExecutor
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Adapter for Android voice input/output and RAM IA's existing authenticated API. */
class RamBackendImpl(context: Context, private val api: RamApi) : ViewModel(), RamBackend {
    private val appContext = context.applicationContext
    private val _amplitude = MutableStateFlow(0f)
    override val amplitude: StateFlow<Float> = _amplitude.asStateFlow()
    private val _pendingPlan = MutableStateFlow<AgentPlan?>(null)
    override val pendingPlan: StateFlow<AgentPlan?> = _pendingPlan.asStateFlow()
    private var pendingTaskId: String? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val ttsReady = CompletableDeferred<Unit>()
    private var activeSpeech: CancellableContinuation<Unit>? = null
    private var levelJob: Job? = null

    init {
        runOnMain {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(java.util.Locale("fr", "FR"))
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED)
                        ttsReady.completeExceptionally(IllegalStateException("La voix française n’est pas disponible sur cet appareil."))
                    else ttsReady.complete(Unit)
                } else ttsReady.completeExceptionally(IllegalStateException("La synthèse vocale n’a pas pu démarrer."))
            }
        }
    }

    override suspend fun listen(): String = withTimeout(45_000) {
        withContext(Dispatchers.Main.immediate) {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext))
                throw IllegalStateException("Aucun service de reconnaissance vocale n’est disponible.")
            suspendCancellableCoroutine { continuation ->
                val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
                recognizer = sr
                var smoothed = 0f
                val listener = object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 14f).coerceIn(0f, 1f)
                        smoothed = smoothed * .72f + normalized * .28f
                        _amplitude.value = smoothed
                    }
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onError(error: Int) {
                        finishRecognition(sr)
                        if (continuation.isActive) continuation.resumeWithException(recognitionError(error))
                    }
                    override fun onResults(results: Bundle?) {
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                        finishRecognition(sr)
                        if (continuation.isActive) {
                            if (text.isEmpty()) continuation.resumeWithException(IllegalStateException("Aucune parole détectée. Réessayez."))
                            else continuation.resume(text)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                }
                sr.setRecognitionListener(listener)
                continuation.invokeOnCancellation { runOnMain { finishRecognition(sr) } }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                try { sr.startListening(intent) }
                catch (e: Exception) { finishRecognition(sr); continuation.resumeWithException(IllegalStateException("Impossible de démarrer le microphone. Vérifiez son autorisation.")) }
            }
        }
    }

    override suspend fun think(prompt: String): String = withTimeout(30_000) {
        if (_pendingPlan.value != null) throw IllegalStateException("Confirme ou annule d’abord l’action déjà proposée.")
        val response = api.agentTurn(prompt)
        val answer = response.optString("content").trim()
        val actions = response.optJSONArray("actions") ?: JSONArray()
        if (actions.length() == 0) {
            if (answer.isEmpty()) throw IllegalStateException("Le serveur RAM IA n’a pas renvoyé de réponse.")
            return@withTimeout answer
        }
        val steps = mutableListOf<AgentStep>()
        var highRisk = false
        for (index in 0 until actions.length()) {
            val item = actions.getJSONObject(index)
            val paramsJson = item.optJSONObject("params") ?: JSONObject()
            val params = buildMap {
                val keys = paramsJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, paramsJson.optString(key))
                }
            }
            val risk = item.optString("risk_level", "HIGH")
            if (risk == "HIGH") highRisk = true
            steps += AgentStep(item.getString("action"), params, item.optBoolean("requires_confirmation", true))
        }
        val plan = AgentPlan(prompt.take(500), if (highRisk) RiskLevel.HIGH else RiskLevel.LOW, steps)
        val planJson = JSONObject().put("intent", plan.intent).put("risk_level", plan.risk.name.lowercase())
        val stepJson = JSONArray()
        plan.steps.forEach { step ->
            val params = JSONObject()
            step.parameters.forEach { (key, value) -> params.put(key, value) }
            stepJson.put(JSONObject().put("action", step.action).put("params", params)
                .put("requires_confirmation", step.requiresConfirmation))
        }
        planJson.put("steps", stepJson)
        val created = api.createTask(plan.intent, planJson, plan.risk.name)
        pendingTaskId = created.getString("id")
        _pendingPlan.value = plan
        (answer.ifEmpty { "J’ai préparé une action." }) +
            "\n\nJe te présente les étapes. Rien ne sera lancé avant ta confirmation."
    }

    override suspend fun confirmPendingPlan(): String {
        val plan = _pendingPlan.value ?: return "Aucune action n’attend de confirmation."
        val id = pendingTaskId ?: throw IllegalStateException("Identifiant de tâche manquant.")
        api.confirmTask(id, true)
        val result = AgentOrchestrator(listOf(AndroidActionExecutor(appContext))).run(plan, confirmed = true)
        val completed = result.steps.filter {
            it.status.name != "PLANNED" && it.status.name != "AWAITING_CONFIRMATION"
        }
        completed.forEach { step ->
            api.logAction(id, step.action, "ANDROID_INTENT", step.status.name, step.resultMessage)
        }
        val remaining = result.steps.filter { it.status.name == "PLANNED" }
        if (remaining.isNotEmpty()) {
            _pendingPlan.value = plan.copy(steps = remaining)
            return "La première étape a été traitée. Vérifie l’écran ouvert, puis confirme l’étape suivante."
        }
        api.completeTask(id)
        _pendingPlan.value = null
        pendingTaskId = null
        return if (result.steps.all { it.status.name == "SUCCEEDED" }) {
            "L’exécuteur Android confirme la réussite des actions autorisées."
        } else {
            "La tâche n’a pas entièrement abouti. Consulte le détail dans l’historique des tâches."
        }
    }

    override suspend fun cancelPendingPlan() {
        val id = pendingTaskId
        if (id != null) api.confirmTask(id, false)
        _pendingPlan.value = null
        pendingTaskId = null
    }

    override suspend fun speak(text: String) {
        withContext(Dispatchers.Main.immediate) {
            ttsReady.await()
            suspendCancellableCoroutine { continuation ->
                activeSpeech = continuation
                val utteranceId = "ramia-${System.nanoTime()}"
                val listener = object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { startLevelAnimation() }
                    override fun onDone(id: String?) { completeSpeech(continuation, null) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) { completeSpeech(continuation, IllegalStateException("La lecture vocale a échoué.")) }
                    override fun onError(id: String?, errorCode: Int) { completeSpeech(continuation, IllegalStateException("La lecture vocale a échoué.")) }
                }
                tts?.setOnUtteranceProgressListener(listener)
                continuation.invokeOnCancellation { runOnMain { stopSpeaking() } }
                val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (result == TextToSpeech.ERROR) completeSpeech(continuation, IllegalStateException("La lecture vocale a échoué."))
            }
        }
    }

    private fun startLevelAnimation() {
        levelJob?.cancel()
        levelJob = kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).let { scope ->
            scope.launch { var phase = 0f; while (true) { _amplitude.value = (.6f + .3f * sin(phase)).coerceIn(.3f, .9f); phase += .22f; delay(70) } }
        }
    }

    private fun completeSpeech(continuation: CancellableContinuation<Unit>, error: Throwable?) {
        levelJob?.cancel(); levelJob = null; _amplitude.value = 0f
        if (activeSpeech === continuation) activeSpeech = null
        if (continuation.isActive) if (error == null) continuation.resume(Unit) else continuation.resumeWithException(error)
    }

    private fun stopSpeaking() { tts?.stop(); levelJob?.cancel(); levelJob = null; _amplitude.value = 0f }
    private fun finishRecognition(sr: SpeechRecognizer) {
        runCatching { sr.cancel() }; runCatching { sr.destroy() }
        if (recognizer === sr) recognizer = null
        _amplitude.value = 0f
    }
    private fun recognitionError(code: Int) = IllegalStateException(when (code) {
        ERROR_AUDIO -> "Le microphone a rencontré une erreur audio."
        ERROR_CLIENT -> "La reconnaissance vocale a été interrompue. Réessayez."
        ERROR_INSUFFICIENT_PERMISSIONS -> "Autorisez le microphone dans les réglages pour parler à RAM."
        ERROR_NETWORK, ERROR_NETWORK_TIMEOUT -> "Le service de reconnaissance est inaccessible. Vérifiez votre connexion."
        ERROR_NO_MATCH, ERROR_SPEECH_TIMEOUT -> "Aucune parole détectée. Réessayez."
        ERROR_RECOGNIZER_BUSY -> "Le microphone est déjà utilisé. Réessayez dans un instant."
        ERROR_SERVER -> "Le service de reconnaissance vocale a échoué. Réessayez."
        ERROR_TOO_MANY_REQUESTS -> "Trop de demandes vocales. Réessayez dans un instant."
        else -> "La reconnaissance vocale a échoué (code $code)."
    })

    override fun onCleared() {
        runOnMain {
            recognizer?.let(::finishRecognition)
            stopSpeaking(); tts?.shutdown(); tts = null
        }
        super.onCleared()
    }

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) action()
        else android.os.Handler(Looper.getMainLooper()).post(action)
    }
}
