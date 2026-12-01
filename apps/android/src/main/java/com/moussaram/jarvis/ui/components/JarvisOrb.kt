package com.moussaram.jarvis.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moussaram.jarvis.ui.state.AssistantState
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private val Night = Color(0xFF00111F)
private val ElectricBlue = Color(0xFF087BFF)
private val DeepBlue = Color(0xFF003EBD)
private val Aqua = Color(0xFF16E8FF)
private val WhiteBlue = Color(0xFFEAFBFF)

/** Orbe Jarvis : double anneau bleu, cœur noir lumineux et onde vocale cyan. */
@Composable
fun JarvisOrb(state: AssistantState, amplitude: Float, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "jarvis-orb")
    val breathe by transition.animateFloat(
        initialValue = 0.96f, targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathing",
    )
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2800), RepeatMode.Restart),
        label = "wave-phase",
    )
    val energy by animateFloatAsState(
        targetValue = when (state) {
            AssistantState.IDLE -> 0.22f
            AssistantState.LISTENING -> 0.55f + amplitude.coerceIn(0f, 1f) * 0.45f
            AssistantState.THINKING -> 0.38f
            AssistantState.SPEAKING -> 0.55f + amplitude.coerceIn(0f, 1f) * 0.45f
            AssistantState.ERROR -> 0.12f
        },
        animationSpec = tween(280),
        label = "voice-energy",
    )
    val error = state == AssistantState.ERROR
    val blue = if (error) Color(0xFFFF5368) else ElectricBlue
    val cyan = if (error) Color(0xFFFF9AA5) else Aqua
    val greeting = when (state) {
        AssistantState.IDLE -> "Bonjour, comment puis-je vous aider ?"
        AssistantState.LISTENING -> "Je vous écoute…"
        AssistantState.THINKING -> "Je réfléchis…"
        AssistantState.SPEAKING -> "Je vous réponds…"
        AssistantState.ERROR -> "Une erreur est survenue"
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val unit = size.minDimension
            val outer = unit * 0.455f * breathe
            val inner = unit * 0.355f
            // Large halo bleu qui détache l'orbe du fond presque noir.
            drawCircle(
                Brush.radialGradient(
                    listOf(blue.copy(alpha = 0.42f), DeepBlue.copy(alpha = 0.19f), Color.Transparent),
                    center = c, radius = outer * 1.34f
                ), radius = outer * 1.34f, center = c
            )
            // Anneau extérieur épais, bleu électrique.
            drawCircle(
                Brush.sweepGradient(listOf(DeepBlue, ElectricBlue, Color(0xFF0064FF), DeepBlue), center = c),
                radius = outer, center = c, style = Stroke(width = unit * 0.105f)
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF147CFF).copy(alpha = 0.30f), Color.Transparent), c, outer * 1.08f),
                radius = outer * 1.08f, center = c, style = Stroke(width = unit * 0.025f)
            )
            // Centre noir profond avec halo bleu concentré au milieu.
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFF075CEB).copy(alpha = 0.88f),
                    0.43f to Color(0xFF031D58).copy(alpha = 0.78f),
                    0.78f to Color(0xFF010713),
                    1f to Color.Black,
                    center = c, radius = inner
                ), radius = inner, center = c
            )
            // Liseré cyan intérieur et sa lumière diffuse.
            drawCircle(cyan.copy(alpha = 0.25f), radius = inner, center = c, style = Stroke(unit * 0.025f))
            drawCircle(
                Brush.sweepGradient(listOf(cyan, Color(0xFF247BFF), cyan, Color(0xFF0A50C9), cyan), center = c),
                radius = inner, center = c, style = Stroke(unit * 0.0065f)
            )
            // Halo central derrière l'onde.
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF087BFF).copy(alpha = 0.62f * energy), Color.Transparent), c, inner * 0.78f),
                radius = inner * 0.78f, center = c
            )
            // Ligne de référence et onde lumineuse à plusieurs tracés fins.
            val waveWidth = inner * 1.78f
            val waveHeight = inner * 0.39f
            val left = c.x - waveWidth / 2f
            val baseline = c.y
            drawLine(cyan.copy(alpha = 0.34f), Offset(left, baseline), Offset(left + waveWidth, baseline), unit * 0.002f)
            for (layer in 0..8) {
                val path = Path()
                val shift = layer * 0.20f
                for (i in 0..220) {
                    val x = i / 220f
                    val g1 = exp(-((x - 0.39f) * (x - 0.39f)) / 0.0018f)
                    val g2 = exp(-((x - 0.62f) * (x - 0.62f)) / 0.009f)
                    val envelope = 0.08f + 0.94f * g1 + 0.46f * g2
                    val oscillation = sin(x * 34f + phase + shift) * 0.22f +
                        sin(x * 67f - phase * 1.4f + shift) * 0.08f
                    val y = baseline - waveHeight * energy * envelope * (0.72f + oscillation)
                    val point = Offset(left + x * waveWidth, y)
                    if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                }
                drawPath(
                    path,
                    Brush.horizontalGradient(listOf(Color(0xFF087BFF), cyan, Color(0xFF20BFFF), cyan)),
                    alpha = 0.16f + (8 - layer) * 0.055f,
                    style = Stroke(width = unit * (0.0014f + (8 - layer) * 0.00016f), cap = StrokeCap.Round)
                )
            }
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
        ) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(0.72f))
            Text(
                text = greeting,
                color = WhiteBlue,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Light,
                textAlign = TextAlign.Center,
                letterSpacing = 0.15.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            androidx.compose.foundation.layout.Spacer(Modifier.weight(0.55f))
        }
    }
}
