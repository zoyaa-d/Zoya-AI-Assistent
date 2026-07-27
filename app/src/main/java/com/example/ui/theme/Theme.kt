package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ZoyaDarkColorScheme = darkColorScheme(
    primary = GlowingMagenta,
    onPrimary = Color.White,
    secondary = NeonCyan,
    onSecondary = Color.Black,
    tertiary = ElectricViolet,
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceContainer = DarkCardSurface,
    outline = TextSecondary
)

@Composable
fun ZoyaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ZoyaDarkColorScheme,
        typography = Typography,
        content = content
    )
}
