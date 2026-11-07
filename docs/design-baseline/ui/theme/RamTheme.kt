package com.moussaram.jarvis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val RamScheme = darkColorScheme(
    primary = RamColors.Cyan,
    secondary = RamColors.Violet,
    tertiary = RamColors.Amber,
    background = RamColors.Bg,
    surface = RamColors.Bg,
    error = RamColors.Danger,
)

@Composable
fun RamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RamScheme, content = content)
}
