package com.yusencx.mangashelf.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE8EAED),
    onPrimary = Color(0xFF0B0D10),
    primaryContainer = Color(0xFF2A2F36),
    onPrimaryContainer = Color(0xFFE8EAED),
    secondary = Color(0xFF9AA0A6),
    onSecondary = Color(0xFF0B0D10),
    secondaryContainer = Color(0xFF1A1E24),
    onSecondaryContainer = Color(0xFFE8EAED),
    tertiary = Color(0xFFE8EAED),
    onTertiary = Color(0xFF0B0D10),
    tertiaryContainer = Color(0xFF1A1E24),
    onTertiaryContainer = Color(0xFFE8EAED),
    background = Color(0xFF0B0D10),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF12151A),
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF1A1E24),
    onSurfaceVariant = Color(0xFF9AA0A6),
    surfaceTint = Color(0xFFE8EAED),
    inverseSurface = Color(0xFFE8EAED),
    inverseOnSurface = Color(0xFF0B0D10),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF0B0D10),
    errorContainer = Color(0xFF3A1414),
    onErrorContainer = Color(0xFFFFB4B4),
    outline = Color(0xFF2A2F36),
    outlineVariant = Color(0xFF1F242A),
    scrim = Color(0xFF000000)
)

@Composable
fun MangaShelfTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
