package com.moussaram.jarvis.ui.menu

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moussaram.jarvis.ui.theme.RamColors

@Composable
fun MenuButton(open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val inspection = LocalInspectionMode.current
    val animationsEnabled = remember(inspection) {
        inspection || runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
    }
    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = tween(if (animationsEnabled) 250 else 150),
        label = "menu-glyph",
    )
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = if (open) "Fermer le menu" else "Ouvrir le menu"
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val color = RamColors.TerminalCyan
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val half = size.width * .30f
            val stroke = 1.6.dp.toPx()
            val burgerAlpha = (1f - progress).coerceIn(0f, 1f)
            listOf(-5f, 0f, 5f).forEachIndexed { index, offset ->
                val turn = if (!animationsEnabled) 0f else if (index == 0) progress * 45f else if (index == 2) -progress * 45f else 0f
                rotate(degrees = turn, pivot = androidx.compose.ui.geometry.Offset(centerX, centerY)) {
                    drawLine(color.copy(alpha = burgerAlpha), androidx.compose.ui.geometry.Offset(centerX - half, centerY + offset.dp.toPx()), androidx.compose.ui.geometry.Offset(centerX + half, centerY + offset.dp.toPx()), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            val crossAlpha = progress.coerceIn(0f, 1f)
            val crossHalf = half * .78f
            rotate(if (animationsEnabled) progress * 12f else 0f, pivot = androidx.compose.ui.geometry.Offset(centerX, centerY)) {
                drawLine(color.copy(alpha = crossAlpha), androidx.compose.ui.geometry.Offset(centerX - crossHalf, centerY - crossHalf), androidx.compose.ui.geometry.Offset(centerX + crossHalf, centerY + crossHalf), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color.copy(alpha = crossAlpha), androidx.compose.ui.geometry.Offset(centerX - crossHalf, centerY + crossHalf), androidx.compose.ui.geometry.Offset(centerX + crossHalf, centerY - crossHalf), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            drawCircle(color.copy(alpha = .10f), radius = size.minDimension * .48f, style = Stroke(width = 1.dp.toPx()))
        }
    }
}
