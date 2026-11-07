package com.moussaram.jarvis.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.moussaram.jarvis.ui.state.AssistantState
import com.moussaram.jarvis.ui.theme.RamColors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private fun envelope(x: Float): Float {
    fun g(m: Float, s: Float) = exp(-((x - m) * (x - m)) / (2f * s * s))
    return (0.22f + 0.55f * g(0.22f, 0.16f) + 1.0f * g(0.44f, 0.025f) + 0.45f * g(0.78f, 0.20f))
        .coerceAtMost(1.2f)
}

/** Onde sonore turquoise → violet → ambre, réactive à l'état et au niveau audio. */
@Composable
fun JarvisWaveform(
    state: AssistantState,
    amplitude: Float,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing)),
        label = "phase",
    )
    val level by animateFloatAsState(
        targetValue = when (state) {
            AssistantState.IDLE -> 0.45f
            AssistantState.LISTENING -> 0.5f + amplitude * 0.5f
            AssistantState.THINKING -> 0.35f
            AssistantState.SPEAKING -> 0.55f + amplitude * 0.45f
            AssistantState.ERROR -> 0.12f
        },
        animationSpec = tween(300),
        label = "level",
    )
    val isError = state == AssistantState.ERROR

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val baseline = h * 0.86f
        val steps = 160
        val brush = if (isError) {
            Brush.horizontalGradient(listOf(RamColors.Danger, RamColors.Danger), 0f, w)
        } else {
            Brush.horizontalGradient(
                0f to RamColors.Cyan, 0.36f to RamColors.Violet, 0.5f to RamColors.Gold,
                0.72f to RamColors.Amber, 1f to RamColors.Amber,
                startX = 0f, endX = w,
            )
        }
        val layers = 5
        for (layer in 0 until layers) {
            val path = Path()
            val xs = FloatArray(steps + 1)
            val ys = FloatArray(steps + 1)
            for (i in 0..steps) {
                val x = i / steps.toFloat()
                val n = sin(x * 18f + phase + layer * 0.9f) * 0.5f +
                    sin(x * 41f - phase * 1.7f + layer) * 0.3f +
                    sin(x * 7f + phase * 0.6f) * 0.2f
                val y = baseline - h * 0.78f * level * envelope(x) * (0.55f + 0.45f * n) * (1f - 0.12f * layer)
                xs[i] = x * w; ys[i] = y
                if (i == 0) path.moveTo(xs[i], y) else path.lineTo(xs[i], y)
            }
            if (layer == 0) {
                val fill = Path().apply { addPath(path); lineTo(w, baseline); lineTo(0f, baseline); close() }
                drawPath(fill, brush, alpha = 0.10f)
                for (i in 0..steps step 2) {
                    drawLine(brush, Offset(xs[i], ys[i]), Offset(xs[i], baseline), strokeWidth = 1.3f, alpha = 0.22f)
                }
            }
            drawPath(path, brush, alpha = 0.95f - 0.17f * layer, style = Stroke(3.2f - 0.5f * layer, cap = StrokeCap.Round))
        }
    }
}
