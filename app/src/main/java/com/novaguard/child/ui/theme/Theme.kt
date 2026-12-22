package com.novaguard.child.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaColors.Cyan,
    onPrimary = NovaColors.Navy900,
    primaryContainer = NovaColors.SurfaceVariant,
    onPrimaryContainer = NovaColors.TextPrimary,
    secondary = NovaColors.Blue,
    onSecondary = NovaColors.TextPrimary,
    secondaryContainer = NovaColors.SurfaceVariant,
    onSecondaryContainer = NovaColors.TextPrimary,
    background = NovaColors.Navy900,
    onBackground = NovaColors.TextPrimary,
    surface = NovaColors.Surface,
    onSurface = NovaColors.TextPrimary,
    surfaceVariant = NovaColors.SurfaceVariant,
    onSurfaceVariant = NovaColors.TextSecondary,
    surfaceContainerHigh = NovaColors.Surface,
    surfaceContainerHighest = NovaColors.SurfaceVariant,
    outline = NovaColors.Outline,
    outlineVariant = NovaColors.Outline,
    error = NovaColors.Danger
)

/** NOVA GUARD is always dark: deep navy / black with blue and cyan accents. */
@Composable
fun NovaChildTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NovaDarkColorScheme,
        typography = NovaTypography,
        content = content
    )
}
