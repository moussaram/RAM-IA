package com.moussaram.jarvis.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moussaram.jarvis.ui.theme.RamColors

@Composable
fun JarvisTitle(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "RAM IA",
            maxLines = 1,
            style = TextStyle(
                color = RamColors.Cyan,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                shadow = Shadow(RamColors.Cyan.copy(alpha = 0.8f), blurRadius = 28f),
            ),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "(Jarvis powered)",
            maxLines = 1,
            style = TextStyle(
                brush = Brush.horizontalGradient(listOf(RamColors.Violet, RamColors.Magenta)),
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                shadow = Shadow(RamColors.Violet.copy(alpha = 0.7f), blurRadius = 24f),
            ),
        )
    }
}
