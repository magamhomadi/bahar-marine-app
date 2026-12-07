package com.bahar.navigation.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DaylightColorScheme = lightColorScheme(
    primary = Color(0xFF0A2540),
    onPrimary = Color.White,
    secondary = Color(0xFFD97706),
    onSecondary = Color.Black,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF090D16),
    surface = Color(0xFFF1F5F9),
    onSurface = Color(0xFF090D16),
    error = Color(0xFFB91C1C),
    onError = Color.White
)

// Pure #000000 AMOLED black background with night-vision red & amber accents
private val NightAmoledColorScheme = darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color.Black,
    secondary = Color(0xFFEF4444),
    onSecondary = Color.White,
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0B0E14),
    onSurface = Color(0xFFF1F5F9),
    error = Color(0xFFEF4444),
    onError = Color.Black
)

@Composable
fun BaharTheme(
    isNightAmoled: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (isNightAmoled) NightAmoledColorScheme else DaylightColorScheme,
        content = content
    )
}
