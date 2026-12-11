package com.hatcorp.controldqs.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val Navy950 = Color(0xFF070B1C)
val Navy900 = Color(0xFF0B1026)
val Navy800 = Color(0xFF161C36)
val Navy700 = Color(0xFF222A4A)
val Violet600 = Color(0xFF5A35F0)
val Violet500 = Color(0xFF6D4AFF)
val Violet400 = Color(0xFF8468FF)
val Violet300 = Color(0xFFA99BFF)
val Mist = Color(0xFFC9CCE0)
val Outline = Color(0x33FFFFFF)
val ErrorRed = Color(0xFFFF6B7A)
val SuccessGreen = Color(0xFF5BE3A1)

private val ColorScheme = darkColorScheme(
    primary = Violet500,
    onPrimary = Color.White,
    secondary = Violet300,
    background = Navy950,
    onBackground = Color.White,
    surface = Navy900,
    onSurface = Color.White,
    surfaceVariant = Navy800,
    onSurfaceVariant = Mist,
    border = Outline,
    error = ErrorRed,
)

@Composable
fun ControlDQSTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ColorScheme, typography = AppTypography, content = content)
}
