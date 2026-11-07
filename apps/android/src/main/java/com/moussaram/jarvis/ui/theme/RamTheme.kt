package com.moussaram.jarvis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ramia.app.R

/** Single typography source shared by every Compose screen. */
val RamTerminalFont = FontFamily(Font(R.font.ram_terminal, FontWeight.Normal))
val RamTypography = androidx.compose.material3.Typography(
    displayLarge = TextStyle(fontFamily = RamTerminalFont, fontSize = 57.sp, lineHeight = 64.sp),
    displayMedium = TextStyle(fontFamily = RamTerminalFont, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = RamTerminalFont, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = RamTerminalFont, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = RamTerminalFont, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = RamTerminalFont, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = RamTerminalFont, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = RamTerminalFont, fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = RamTerminalFont, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = RamTerminalFont, fontSize = 18.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = RamTerminalFont, fontSize = 16.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = RamTerminalFont, fontSize = 14.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = RamTerminalFont, fontSize = 16.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = RamTerminalFont, fontSize = 14.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = RamTerminalFont, fontSize = 12.sp, lineHeight = 16.sp),
)

private val RamScheme = darkColorScheme(
    primary = RamColors.TerminalCyan,
    secondary = RamColors.Violet,
    tertiary = RamColors.Amber,
    background = RamColors.Bg,
    surface = RamColors.Bg,
    onBackground = RamColors.TerminalGreen,
    onSurface = RamColors.TerminalGreen,
    error = RamColors.Danger,
)

@Composable
fun RamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RamScheme, typography = RamTypography, content = content)
}
