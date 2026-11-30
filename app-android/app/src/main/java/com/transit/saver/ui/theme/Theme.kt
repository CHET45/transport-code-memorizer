package com.transit.saver.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = TransitBlueDark,
    onPrimary = Color(0xFF002F65),
    primaryContainer = TransitBlueContainerDark,
    onPrimaryContainer = Color(0xFFD7E3FF),
    tertiary = TransitTealDark,
    background = TransitBackgroundDark,
    surface = TransitSurfaceDark,
)

private val LightColors = lightColorScheme(
    primary = TransitBlue,
    onPrimary = Color.White,
    primaryContainer = TransitBlueContainer,
    onPrimaryContainer = Color(0xFF001B3F),
    tertiary = TransitTeal,
    background = TransitBackground,
    surface = TransitSurface,
)

@Composable
fun TransitSaverTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content,
    )
}