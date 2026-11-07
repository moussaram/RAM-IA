package com.ramia.app

import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moussaram.jarvis.ui.theme.RamColors
import com.moussaram.jarvis.ui.theme.RamTypography
import com.ramia.data.network.ApiException
import com.ramia.data.network.RamApi
import com.ramia.app.data.TokenVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val BrowserNight = Color(0xFF070B12)
private val BrowserCyan = RamColors.TerminalCyan

class BrowserAgentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = RamColors.TerminalCyan, background = BrowserNight, surface = Color(0xFF101925), onSurface = RamColors.TerminalGreen, onBackground = RamColors.TerminalGreen), typography = RamTypography) {
            BrowserAgentScreen(intent.getStringExtra("browser_mission").orEmpty(), onBack = ::finish)
        } }
    }
}

@Composable
private fun BrowserAgentScreen(mission: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val api = remember { RamApi(BuildConfig.RAMIA_API_BASE_URL, TokenVault(context)) }
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var sessionId by remember { mutableStateOf("") }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var voiceFile by remember { mutableStateOf<File?>(null) }

    fun runMission() {
        busy = true; error = ""
        scope.launch {
            try {
                val response = api.browserMission(mission)
                sessionId = response.optString("session_id")
                result = response
            } catch (e: Exception) { error = if (e is ApiException) e.message ?: "Erreur navigateur" else "Le navigateur RAM ou le backend est indisponible." }
            finally { busy = false }
        }
    }
    LaunchedEffect(mission) { runMission() }
    LaunchedEffect(result?.optString("status")) {
        val current = result ?: return@LaunchedEffect
        if (current.optString("status") in setOf("completed", "cancelled", "manual_handoff")) {
            val text = current.optString("content").take(3500)
            if (text.isNotBlank()) runCatching {
                val audio = api.synthesizeSpeech(text)
                val file = File(context.cacheDir, "ramia-browser-reply.mp3").also { it.delete() }
                withContext(Dispatchers.IO) { file.writeBytes(audio) }
                voiceFile = file
                MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    setDataSource(file.absolutePath)
                    setOnCompletionListener { it.release(); if (player === it) player = null; voiceFile?.delete(); voiceFile = null }
                    setOnErrorListener { mp, _, _ -> mp.release(); player = null; voiceFile?.delete(); voiceFile = null; true }
                    setOnPreparedListener { it.start() }
                    prepareAsync()
                    player = this
                }
            }
        }
    }
    DisposableEffect(Unit) { onDispose { player?.release(); voiceFile?.delete() } }

    Column(Modifier.fillMaxSize().background(BrowserNight).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Retour", tint = BrowserCyan) }
            Column(Modifier.weight(1f)) {
                Text("NAVIGATEUR RAM", color = RamColors.TerminalGreen, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(if (busy) "NAVIGUE · OBSERVE · ANALYSE" else result?.optString("url").orEmpty(), color = BrowserCyan.copy(alpha = .8f), fontSize = 10.sp, maxLines = 1)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("MISSION", color = BrowserCyan, fontSize = 10.sp, letterSpacing = 2.sp)
            Text(mission, color = RamColors.TerminalGreen, fontSize = 15.sp, modifier = Modifier.padding(top = 5.dp, bottom = 12.dp))
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = BrowserCyan)
                Text("RAM utilise un navigateur Chromium isolé. Cette session n’accède pas aux cookies du téléphone.", color = RamColors.TerminalGreen.copy(alpha = 0.78f), fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
            if (error.isNotBlank()) Text(error, color = Color(0xFFFF7184), modifier = Modifier.padding(vertical = 12.dp))
            val current = result
            if (current != null) {
                Text(when (current.optString("status")) {
                    "needs_confirmation" -> "CONFIRMATION REQUISE"
                    "manual_handoff" -> "INTERVENTION MANUELLE REQUISE"
                    "completed" -> "MISSION TERMINÉE"
                    "cancelled" -> "ACTION ANNULÉE"
                    else -> "NAVIGATEUR"
                }, color = if (current.optString("status") == "needs_confirmation") Color(0xFFFFC857) else BrowserCyan, fontSize = 10.sp, letterSpacing = 2.sp)
                Text(current.optString("content"), color = RamColors.TerminalGreen, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
                if (current.optString("status") == "needs_confirmation") {
                    Text(current.optString("action"), color = RamColors.TerminalCyan, fontWeight = FontWeight.SemiBold)
                    current.optString("preview").takeIf { it.isNotBlank() }?.let {
                        Text("Texte à saisir :\n$it", color = RamColors.TerminalGreen.copy(alpha = 0.78f), fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    Text("RAM exécutera uniquement cette action après ton accord. Les pages ne peuvent pas confirmer à ta place.", color = RamColors.TerminalGreen.copy(alpha = 0.78f), fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(enabled = !busy, onClick = { busy = true; scope.launch {
                            try { result = api.confirmBrowserAction(sessionId, true) }
                            catch (e: Exception) { error = if (e is ApiException) e.message ?: "Erreur de confirmation" else "Impossible de reprendre le navigateur." }
                            finally { busy = false }
                        } }) { Text("Confirmer l’action") }
                        OutlinedButton(enabled = !busy, onClick = { busy = true; scope.launch {
                            try { result = api.confirmBrowserAction(sessionId, false) }
                            catch (e: Exception) { error = if (e is ApiException) e.message ?: "Erreur d’annulation" else "Impossible d’annuler." }
                            finally { busy = false }
                        } }) { Text("Annuler") }
                    }
                }
                current.optString("screenshot_base64").takeIf { it.isNotBlank() }?.let { encoded ->
                    val bitmap = remember(encoded) { runCatching {
                        val bytes = Base64.decode(encoded, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }.getOrNull() }
                    bitmap?.let { Image(it, contentDescription = "Capture actuelle du navigateur RAM", modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) }
                }
            }
        }
        Text("Les actions Web importantes attendent une confirmation. Les mots de passe, codes et données de paiement ne sont pas saisis par RAM.", color = RamColors.TerminalGreen.copy(alpha = 0.78f), fontSize = 10.sp, modifier = Modifier.padding(12.dp))
    }
}
