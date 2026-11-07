package com.moussaram.jarvis.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moussaram.jarvis.ui.state.AssistantState
import com.moussaram.jarvis.ui.theme.RamColors

/** Barre capsule avec bouton micro central lumineux. */
@Composable
fun JarvisMicBar(
    state: AssistantState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = state == AssistantState.LISTENING || state == AssistantState.THINKING || state == AssistantState.SPEAKING
    val pulse by rememberInfiniteTransition(label = "mic").animateFloat(
        initialValue = 1f, targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val accent = if (state == AssistantState.ERROR) RamColors.Danger else RamColors.Cyan

    Box(modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.04f))
                .border(
                    1.dp,
                    Brush.horizontalGradient(listOf(accent.copy(alpha = 0.5f), RamColors.Violet.copy(alpha = 0.3f), accent.copy(alpha = 0.5f))),
                    RoundedCornerShape(22.dp),
                ),
        )
        Box(
            Modifier
                .size(60.dp)
                .scale(if (active) pulse else 1f)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), RamColors.BgDeep)))
                .border(1.5.dp, Brush.linearGradient(listOf(accent, RamColors.Violet)), CircleShape)
                .semantics { contentDescription = if (active) "Arrêter RAM" else "Parler à RAM" }
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            MicGlyph(Modifier.size(24.dp), color = Color(0xFFBFF6FF))
        }
    }
}

/** Icône micro dessinée à la main : aucune dépendance à material-icons. */
@Composable
private fun MicGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)
        drawRoundRect(color, Offset(w * 0.35f, h * 0.04f), Size(w * 0.30f, h * 0.50f), CornerRadius(w * 0.15f), style = stroke)
        drawArc(color, 0f, 180f, false, Offset(w * 0.20f, h * 0.20f), Size(w * 0.60f, h * 0.50f), style = stroke)
        drawLine(color, Offset(w * 0.5f, h * 0.70f), Offset(w * 0.5f, h * 0.92f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.35f, h * 0.92f), Offset(w * 0.65f, h * 0.92f), sw, StrokeCap.Round)
    }
}
