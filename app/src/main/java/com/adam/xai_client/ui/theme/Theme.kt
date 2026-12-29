package com.adam.xai_client.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Blue80,
    onPrimary = Color(0xFF082F50),
    primaryContainer = Color(0xFF284564),
    onPrimaryContainer = Color(0xFFD5E7FC),
    secondary = Color(0xFFB4C9E2),
    secondaryContainer = Color(0xFF284564),
    onSecondaryContainer = Blue80,
    tertiary = Amber80,
    background = Color(0xFF11151B),
    surface = Color(0xFF11151B),
    surfaceContainer = Color(0xFF1D232C),
    surfaceContainerLow = Color(0xFF1A2029),
    surfaceContainerHigh = Color(0xFF263345),
    surfaceContainerHighest = Color(0xFF303945),
    surfaceVariant = Color(0xFF263345),
    onSurface = Color(0xFFE4E9F2),
    onSurfaceVariant = Color(0xFFAAB8CA),
    outlineVariant = Color(0xFF303945)
)

private val LightColorScheme = lightColorScheme(
    primary = Blue40,
    primaryContainer = Color(0xFFD5E7FC),
    onPrimaryContainer = Color(0xFF082F50),
    secondary = Color(0xFF435F79),
    secondaryContainer = Color(0xFFD5E7FC),
    onSecondaryContainer = Blue40,
    tertiary = Amber40,
    background = Color(0xFFF6F8FC),
    surface = Color(0xFFF6F8FC),
    surfaceContainer = Color.White,
    surfaceContainerLow = Color(0xFFE9EFF7),
    surfaceContainerHigh = Color(0xFFEAF1FA),
    surfaceContainerHighest = Color(0xFFDFE6EE),
    surfaceVariant = Color(0xFFEAF1FA),
    onSurface = Color(0xFF17202C),
    onSurfaceVariant = Color(0xFF526376),
    outlineVariant = Color(0xFFDFE6EE)
)

@Composable
fun Xai_clientTheme(
    themeMode: AppThemeMode = AppThemeMode.Default,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (themeMode.isDark) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
