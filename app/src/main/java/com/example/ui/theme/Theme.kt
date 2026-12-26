package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VortexDarkColorScheme = darkColorScheme(
    primary = VortexEmber,
    onPrimary = Color.White,
    primaryContainer = VortexEmberContainer,
    onPrimaryContainer = VortexEmberBright,
    secondary = VortexTeal,
    onSecondary = ObsidianBg,
    secondaryContainer = VortexTealContainer,
    onSecondaryContainer = VortexTeal,
    tertiary = PrivateViolet,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline.copy(alpha = 0.6f),
    error = StatusDanger
)

private val VortexLightColorScheme = lightColorScheme(
    primary = VortexEmber,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5DC),
    onPrimaryContainer = VortexEmberDeep,
    secondary = Color(0xFF0D9488),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF0F766E),
    tertiary = PrivateViolet,
    background = PearlBg,
    onBackground = PearlTextPrimary,
    surface = PearlSurface,
    onSurface = PearlTextPrimary,
    surfaceVariant = PearlSurfaceHigh,
    onSurfaceVariant = PearlTextSecondary,
    surfaceContainerLowest = PearlSurface,
    surfaceContainerLow = PearlBg,
    surfaceContainer = PearlSurfaceHigh,
    surfaceContainerHigh = PearlSurfaceHighest,
    outline = PearlOutline,
    outlineVariant = PearlOutline.copy(alpha = 0.65f),
    error = StatusDanger
)

val VortexShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VortexTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VortexDarkColorScheme else VortexLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VortexTypography,
        shapes = VortexShapes,
        content = content
    )
}
