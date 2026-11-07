package com.moussaram.jarvis.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.moussaram.jarvis.ui.state.AssistantState
import com.moussaram.jarvis.ui.theme.RamColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class P3(val x: Float, val y: Float, val z: Float)
private data class RingSpec(val tilt: Float, val rx: Float, val ry: Float, val seed: Float)
private data class Spark(val angle: Float, val radius: Float, val size: Float, val speed: Float)

private fun fibonacciSphere(n: Int): List<P3> {
    val golden = PI * (3.0 - sqrt(5.0))
    return List(n) { i ->
        val y = 1f - 2f * (i + 0.5f) / n
        val r = sqrt(1f - y * y)
        val t = (golden * i).toFloat()
        P3(cos(t) * r, y, sin(t) * r)
    }
}

/** Orbe central : globe de particules, méridiens, anneaux orbitaux et puce « R ». */
@Composable
fun JarvisOrb(
    state: AssistantState,
    amplitude: Float,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing)),
        label = "spin",
    )
    val orbit by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "orbit",
    )
    val breath by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    val energy by animateFloatAsState(
        targetValue = when (state) {
            AssistantState.IDLE -> 0.2f
            AssistantState.LISTENING -> 0.45f + amplitude * 0.55f
            AssistantState.THINKING -> 0.7f
            AssistantState.SPEAKING -> 0.55f + amplitude * 0.45f
            AssistantState.ERROR -> 0.15f
        },
        animationSpec = tween(350),
        label = "energy",
    )

    val measurer = rememberTextMeasurer()
    val points = remember { fibonacciSphere(300) }
    val rings = remember {
        listOf(RingSpec(-22f, 1.58f, 0.42f, 0f), RingSpec(24f, 1.52f, 0.36f, 2.1f), RingSpec(82f, 1.22f, 0.28f, 4.2f))
    }
    val sparks = remember {
        List(26) { i ->
            val f = i / 26f
            Spark(f * 2f * PI.toFloat(), 1.08f + (i * 37 % 10) / 14f, 1.2f + (i % 3) * 0.7f, 0.4f + (i % 5) * 0.15f)
        }
    }

    val isError = state == AssistantState.ERROR
    val c1 = if (isError) RamColors.Danger else RamColors.Cyan
    val c2 = if (isError) RamColors.Danger else RamColors.Violet
    val c3 = if (isError) RamColors.Danger else RamColors.Amber
    val c4 = if (isError) RamColors.Danger else RamColors.Gold

    Canvas(modifier) {
        val c = center
        val base = size.minDimension * 0.30f
        val r = base * (1f + 0.02f * breath + 0.06f * energy)

        // Halo
        drawCircle(
            brush = Brush.radialGradient(
                listOf(c2.copy(alpha = 0.18f + 0.22f * energy), Color.Transparent),
                center = c, radius = r * 2.1f,
            ),
            radius = r * 2.1f, center = c,
        )

        // Corps du globe
        drawCircle(
            brush = Brush.radialGradient(
                0f to RamColors.CoreFill.copy(alpha = 0.85f),
                0.7f to c2.copy(alpha = 0.16f),
                1f to c1.copy(alpha = 0.42f),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
        drawCircle(
            brush = Brush.sweepGradient(listOf(c1, c2, c4, c1), center = c),
            radius = r, center = c, style = Stroke(2.2f),
        )

        // Méridiens
        for (k in 0 until 7) {
            val phase = Math.toRadians((spin + k * 180.0 / 7)).toFloat()
            val w = abs(cos(phase)) * r
            drawOval(
                color = (if (k % 2 == 0) c1 else c2).copy(alpha = 0.32f),
                topLeft = Offset(c.x - w, c.y - r), size = Size(2 * w, 2 * r),
                style = Stroke(1.1f),
            )
        }
        // Parallèles
        for (lat in -2..2) {
            val dy = r * lat * 0.32f
            val hw = sqrt((r * r - dy * dy).coerceAtLeast(0f))
            drawOval(
                color = c1.copy(alpha = 0.22f),
                topLeft = Offset(c.x - hw, c.y + dy - hw * 0.16f), size = Size(2 * hw, hw * 0.32f),
                style = Stroke(1f),
            )
        }

        // Particules en rotation
        val a = Math.toRadians(spin.toDouble()).toFloat()
        val ca = cos(a); val sa = sin(a)
        points.forEachIndexed { i, p ->
            val x = p.x * ca + p.z * sa
            val z = -p.x * sa + p.z * ca
            val depth = (z + 1f) / 2f
            val color = when {
                i % 7 == 0 -> c3
                i % 5 == 0 -> c2
                else -> lerp(c1, c2, depth)
            }
            drawCircle(
                color = color.copy(alpha = 0.12f + 0.8f * depth),
                radius = 0.7f + 1.7f * depth,
                center = Offset(c.x + x * r, c.y + p.y * r),
            )
        }

        // Anneaux orbitaux + satellites
        val orbitRad = Math.toRadians(orbit.toDouble()).toFloat()
        rings.forEach { ring ->
            val wob = sin(orbitRad + ring.seed) * (4f + 6f * energy)
            rotate(ring.tilt + wob, pivot = c) {
                val w = r * ring.rx
                val h = r * ring.ry
                val brush = Brush.sweepGradient(listOf(c1, c2, c4, c3, c1), center = c)
                drawOval(brush, Offset(c.x - w, c.y - h), Size(2 * w, 2 * h), alpha = 0.14f, style = Stroke(12f))
                drawOval(brush, Offset(c.x - w, c.y - h), Size(2 * w, 2 * h), alpha = 0.95f, style = Stroke(2.4f, cap = StrokeCap.Round))
                val th = orbitRad * (1f + ring.seed * 0.15f) + ring.seed
                val sat = Offset(c.x + w * cos(th), c.y + h * sin(th))
                drawCircle(c4.copy(alpha = 0.35f), radius = 11f, center = sat)
                drawCircle(Color.White, radius = 3.2f, center = sat)
            }
        }

        // Étincelles
        sparks.forEachIndexed { i, s ->
            val ang = s.angle + orbitRad * s.speed
            drawCircle(
                color = (if (i % 2 == 0) c3 else c1).copy(alpha = 0.75f),
                radius = s.size,
                center = Offset(c.x + cos(ang) * r * s.radius * 1.25f, c.y + sin(ang) * r * s.radius * 0.95f),
            )
        }

        // Noyau
        val core = r * 0.40f
        drawCircle(RamColors.CoreFill, radius = core, center = c)
        drawCircle(
            Brush.sweepGradient(listOf(c1, c2, c1), center = c),
            radius = core, center = c, style = Stroke(3f),
        )
        drawCircle(c2.copy(alpha = 0.4f), radius = core * 0.88f, center = c, style = Stroke(1f))

        // Puce
        val chip = core * 0.50f
        val tl = Offset(c.x - chip, c.y - chip)
        val sz = Size(2 * chip, 2 * chip)
        drawRoundRect(RamColors.ChipFill, tl, sz, CornerRadius(chip * 0.3f))
        drawRoundRect(Brush.linearGradient(listOf(c1, c2), tl, tl + Offset(sz.width, sz.height)), tl, sz, CornerRadius(chip * 0.3f), style = Stroke(2.6f))
        val pin = core * 0.28f
        for (i in -1..1) {
            val o = i * chip * 0.5f
            val pins = listOf(
                Offset(c.x + o, c.y - chip) to Offset(c.x + o, c.y - chip - pin),
                Offset(c.x + o, c.y + chip) to Offset(c.x + o, c.y + chip + pin),
                Offset(c.x - chip, c.y + o) to Offset(c.x - chip - pin, c.y + o),
                Offset(c.x + chip, c.y + o) to Offset(c.x + chip + pin, c.y + o),
            )
            pins.forEach { (from, to) ->
                drawLine(c2.copy(alpha = 0.9f), from, to, strokeWidth = 2f, cap = StrokeCap.Round)
                drawCircle(c1, radius = 3.2f, center = to)
            }
        }

        // Lettre R
        val layout = measurer.measure(
            "R",
            TextStyle(
                color = Color(0xFFC9F8FF),
                fontSize = (chip * 1.15f).toSp(),
                fontWeight = FontWeight.Black,
            ),
        )
        drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f))
    }
}
