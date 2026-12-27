package com.topit.filterreset.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1565D8),
    onPrimary = Color.White,
    tertiary = Color(0xFF17803D),
    onTertiary = Color.White,
    error = Color(0xFFC62F2F),
    onError = Color.White,
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF161B22),
    surface = Color.White,
    onSurface = Color(0xFF161B22),
    onSurfaceVariant = Color(0xFF586374),
    outlineVariant = Color(0xFFDDE3EA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2F7DEB),
    onPrimary = Color.White,
    tertiary = Color(0xFF3FBF6B),
    onTertiary = Color(0xFF06210F),
    error = Color(0xFFF0706B),
    onError = Color(0xFF2B0606),
    background = Color(0xFF0E1217),
    onBackground = Color(0xFFE8ECF1),
    surface = Color(0xFF171D25),
    onSurface = Color(0xFFE8ECF1),
    onSurfaceVariant = Color(0xFF9AA6B5),
    outlineVariant = Color(0xFF2A333E),
)

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
