package com.dicelive.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF052E16),
    primaryContainer = Color(0xFF14532D),
    onPrimaryContainer = Color(0xFFDCFCE7),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF3A2500),
    secondaryContainer = Color(0xFF422C08),
    onSecondaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF0E1512),
    onBackground = Color(0xFFF1F5F2),
    surface = Color(0xFF151F1B),
    onSurface = Color(0xFFF1F5F2),
    surfaceVariant = Color(0xFF202E28),
    onSurfaceVariant = Color(0xFFC4D1C9),
    outline = Color(0xFF475B51)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF166534),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCFCE7),
    onPrimaryContainer = Color(0xFF052E16),
    secondary = Color(0xFFB45309),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF111B16),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111B16),
    surfaceVariant = Color(0xFFE5EDE8),
    onSurfaceVariant = Color(0xFF3A4B42),
    outline = Color(0xFF8AA094)
)

@Composable
fun DiceLiveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
