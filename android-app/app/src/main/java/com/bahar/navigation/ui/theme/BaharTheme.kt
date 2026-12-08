package com.bahar.navigation.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DaylightColorScheme = lightColorScheme(
    primary = Color(0xFF0A3D62),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0E4FF),
    onPrimaryContainer = Color(0xFF001D36),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4BA),
    onSecondaryContainer = Color(0xFF3A1F00),
    tertiary = Color(0xFF0F766E),
    onTertiary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF090D16),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5F9),
    surfaceContainer = Color(0xFFE9EFF6),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

// Pure #000000 AMOLED black background with night-vision amber & red accents
private val NightAmoledColorScheme = darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF1F1300),
    primaryContainer = Color(0xFF3D2800),
    onPrimaryContainer = Color(0xFFFFDDA8),
    secondary = Color(0xFFEF4444),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF450A0A),
    onSecondaryContainer = Color(0xFFFECACA),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF002438),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0A0D12),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0E131B),
    surfaceContainer = Color(0xFF131924),
    surfaceContainerHigh = Color(0xFF1A2230),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF334155),
    error = Color(0xFFEF4444),
    onError = Color(0xFF2B0000),
    errorContainer = Color(0xFF5C0A0A),
    onErrorContainer = Color(0xFFFFDAD6)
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
