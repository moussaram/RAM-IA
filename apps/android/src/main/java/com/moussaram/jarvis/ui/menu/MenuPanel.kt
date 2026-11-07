package com.moussaram.jarvis.ui.menu

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moussaram.jarvis.ui.theme.RamColors

@Composable
fun MenuPanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    onSelect: (MenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = remember {
        runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(if (animationsEnabled) 200 else 150)),
        exit = fadeOut(tween(150)),
    ) {
        var revealCards by remember { mutableStateOf(false) }
        LaunchedEffect(visible) {
            revealCards = false
            if (visible) revealCards = true
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(RamColors.BgDeep.copy(alpha = .90f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 112.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                var staggerIndex = 0
                MenuGroup.entries.forEach { group ->
                    val items = MenuRegistry.items.filter { it.group == group }
                    if (items.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(group.label, color = RamColors.TextSoft, fontSize = 12.sp, letterSpacing = 1.4.sp)
                            items.chunked(3).forEach { row ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    row.forEach { item ->
                                        MenuCard(
                                            item = item,
                                            visible = revealCards,
                                            entering = visible,
                                            index = staggerIndex++,
                                            animationsEnabled = animationsEnabled,
                                            onClick = { onSelect(item) },
                                            modifier = Modifier.weight(1f).aspectRatio(1f),
                                        )
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuCard(
    item: MenuItem,
    visible: Boolean,
    entering: Boolean,
    index: Int,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (animationsEnabled) tween(if (entering) 200 else 150, delayMillis = if (entering) index * 35 else 0) else tween(150),
        label = "menu-card-alpha-${item.id}",
    )
    val scale by animateFloatAsState(
        targetValue = if (visible || !animationsEnabled || !entering) 1f else .85f,
        animationSpec = if (animationsEnabled && entering) tween(200, delayMillis = index * 35) else snap(),
        label = "menu-card-scale-${item.id}",
    )
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .graphicsLayer { this.alpha = alpha }
            .scale(scale)
            .background(Color.White.copy(alpha = .04f), shape)
            .border(1.dp, Brush.linearGradient(listOf(RamColors.Cyan.copy(alpha = .58f), RamColors.Violet.copy(alpha = .58f))), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(item.icon, contentDescription = null, tint = RamColors.TerminalCyan, modifier = Modifier.size(32.dp))
        Text(
            item.title,
            modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
            color = RamColors.TextSoft,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
