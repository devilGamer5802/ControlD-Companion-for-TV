package com.hatcorp.controldqs.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val Navy950 = Color(0xFF070B1C)
val Navy900 = Color(0xFF0B1026)
val Navy800 = Color(0xFF161C36)
val Violet500 = Color(0xFF6D4AFF)
val Violet300 = Color(0xFFA99BFF)
val Mist = Color(0xFFC9CCE0)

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
)

@Composable
fun ControlDQSTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ColorScheme, content = content)
}
