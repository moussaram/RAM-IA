package com.moussaram.jarvis.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moussaram.jarvis.ui.components.JarvisMicBar
import com.moussaram.jarvis.ui.components.JarvisOrb
import com.moussaram.jarvis.ui.state.RamUiState
import com.moussaram.jarvis.ui.state.RamViewModel
import com.moussaram.jarvis.ui.theme.RamTheme

@Composable
fun JarvisScreen(viewModel: RamViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.onMicClick() else viewModel.onPermissionDenied()
    }
    JarvisContent(ui) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.onMicClick() else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
    ui.pendingPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = { if (!ui.isExecutingAction) viewModel.onCancelAction() },
            title = { Text("Confirmer l’action de RAM IA") },
            text = {
                Column {
                    Text("Intention : ${plan.intent}")
                    Spacer(Modifier.height(8.dp))
                    plan.steps.forEachIndexed { index, step ->
                        val parameters = step.parameters.entries.joinToString(", ") { "${it.key}: ${it.value}" }
                        Text("${index + 1}. ${step.action}" + if (parameters.isBlank()) "" else " — $parameters")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("RAM attend ton accord. Aucun message ne sera envoyé et aucun appel ne sera passé automatiquement.")
                }
            },
            confirmButton = {
                TextButton(enabled = !ui.isExecutingAction, onClick = viewModel::onConfirmAction) {
                    Text(if (ui.isExecutingAction) "Exécution…" else "Confirmer")
                }
            },
            dismissButton = {
                TextButton(enabled = !ui.isExecutingAction, onClick = viewModel::onCancelAction) {
                    Text("Annuler")
                }
            },
        )
    }
}

@Composable
fun JarvisContent(ui: RamUiState, onMicClick: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF00111F), Color(0xFF000914), Color(0xFF00040A)))
        )
    ) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.weight(0.35f))
            JarvisOrb(ui.state, ui.amplitude, Modifier.fillMaxWidth().aspectRatio(1f))
            Spacer(Modifier.weight(0.28f))
            Text(
                text = when (ui.state) {
                    com.moussaram.jarvis.ui.state.AssistantState.IDLE -> "Touchez le micro pour parler"
                    com.moussaram.jarvis.ui.state.AssistantState.LISTENING -> "ÉCOUTE EN COURS"
                    com.moussaram.jarvis.ui.state.AssistantState.THINKING -> "TRAITEMENT EN COURS"
                    com.moussaram.jarvis.ui.state.AssistantState.SPEAKING -> "RAM IA VOUS RÉPOND"
                    com.moussaram.jarvis.ui.state.AssistantState.ERROR -> ui.caption.ifEmpty { "Une erreur est survenue" }
                },
                color = Color(0xFF9BC9E8),
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            JarvisMicBar(ui.state, onMicClick, Modifier.padding(top = 20.dp, bottom = 18.dp))
            Spacer(Modifier.weight(0.18f))
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 384, heightDp = 800)
@Composable
private fun PreviewIdle() = RamTheme { JarvisContent(RamUiState()) {} }
