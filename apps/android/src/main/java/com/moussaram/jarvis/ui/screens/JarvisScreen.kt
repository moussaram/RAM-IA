package com.moussaram.jarvis.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moussaram.jarvis.ui.components.JarvisMicBar
import com.moussaram.jarvis.ui.components.JarvisOrb
import com.moussaram.jarvis.ui.components.JarvisTitle
import com.moussaram.jarvis.ui.components.JarvisWaveform
import com.moussaram.jarvis.ui.state.AssistantState
import com.moussaram.jarvis.ui.state.RamUiState
import com.moussaram.jarvis.ui.state.RamViewModel
import com.moussaram.jarvis.ui.theme.RamColors
import com.moussaram.jarvis.ui.theme.RamTheme

/** Écran avec logique : gère la permission micro puis délègue au ViewModel. */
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

/** Écran sans état : facile à prévisualiser et à tester. */
@Composable
fun JarvisContent(ui: RamUiState, onMicClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RamColors.BgDeep, RamColors.Bg, RamColors.BgDeep))),
    ) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            JarvisTitle(Modifier.padding(top = 24.dp))
            Spacer(Modifier.weight(1f))
            JarvisOrb(ui.state, ui.amplitude, Modifier.fillMaxWidth().aspectRatio(1f))
            Text(
                text = ui.caption.ifEmpty { defaultCaption(ui.state) },
                color = if (ui.state == AssistantState.ERROR) RamColors.Danger else RamColors.TextSoft,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp),
            )
            Spacer(Modifier.weight(1f))
            JarvisWaveform(ui.state, ui.amplitude, Modifier.fillMaxWidth().height(150.dp))
            JarvisMicBar(ui.state, onMicClick, Modifier.padding(vertical = 16.dp))
        }
    }
}

private fun defaultCaption(state: AssistantState) = when (state) {
    AssistantState.IDLE -> "Appuyez sur le micro pour parler"
    AssistantState.LISTENING -> "Je vous écoute…"
    AssistantState.THINKING -> "Je réfléchis…"
    AssistantState.SPEAKING -> ""
    AssistantState.ERROR -> "Une erreur est survenue"
}

@Preview(showBackground = true, widthDp = 384, heightDp = 800)
@Composable
private fun PreviewIdle() = RamTheme { JarvisContent(RamUiState()) {} }

@Preview(showBackground = true, widthDp = 384, heightDp = 800)
@Composable
private fun PreviewSpeaking() = RamTheme {
    JarvisContent(RamUiState(AssistantState.SPEAKING, 0.7f, "Il fait 31 degrés à Cotonou.")) {}
}
