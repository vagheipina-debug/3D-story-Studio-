package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioAccentPrimary,
    onPrimary = StudioBgPrimary,
    primaryContainer = Color(0xFF1F2D54),
    onPrimaryContainer = StudioTextPrimary,
    secondary = StudioAccentSecondary,
    onSecondary = StudioBgPrimary,
    secondaryContainer = Color(0xFF2B2248),
    onSecondaryContainer = StudioTextPrimary,
    tertiary = StudioAccentTertiary,
    onTertiary = StudioBgPrimary,
    background = StudioBgPrimary,
    onBackground = StudioTextPrimary,
    surface = StudioPanelBg,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioElevatedPanel,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioBgPrimary,
    surfaceContainerLow = StudioBgSecondary,
    surfaceContainer = StudioPanelBg,
    surfaceContainerHigh = StudioElevatedPanel,
    surfaceContainerHighest = StudioElevatedHigh,
    outline = StudioBorderStrong,
    outlineVariant = StudioBorder,
    error = StudioError,
    onError = StudioBgPrimary
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun StoryStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
