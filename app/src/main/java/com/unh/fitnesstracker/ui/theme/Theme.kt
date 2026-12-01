package com.unh.fitnesstracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Green40,
    onPrimary = OnGreen,
    primaryContainer = GreenContainer,
    onPrimaryContainer = OnGreenContainer,
    secondary = Teal40,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = Color(0xFF006C51),
    onTertiary = Color.White,
    error = Coral40,
    onError = Color.White,
    errorContainer = Coral80,
    background = Neutral99,
    onBackground = Neutral10,
    surface = Neutral99,
    onSurface = Neutral10,
    surfaceVariant = Neutral95,
    onSurfaceVariant = Color(0xFF3F4943),
    outline = OutlineLight,
)

private val DarkColors = darkColorScheme(
    primary = Green80,
    onPrimary = Color(0xFF003824),
    primaryContainer = GreenDarkContainer,
    onPrimaryContainer = GreenContainer,
    secondary = Teal80,
    onSecondary = Color(0xFF073543),
    secondaryContainer = Color(0xFF224C58),
    onSecondaryContainer = TealContainer,
    tertiary = Color(0xFF6CDBB8),
    onTertiary = Color(0xFF00382A),
    error = Coral80,
    onError = Color(0xFF601410),
    background = Neutral10,
    onBackground = Neutral90,
    surface = Neutral10,
    onSurface = Neutral90,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = Color(0xFFBFC9C2),
    outline = Color(0xFF8A938C),
)

@Composable
fun FitnessTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content,
    )
}
