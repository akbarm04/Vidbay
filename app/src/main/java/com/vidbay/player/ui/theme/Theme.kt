package com.vidbay.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val VidbayDarkColorScheme = darkColorScheme(
    primary = VidbayPrimary,
    onPrimary = VidbayOnPrimary,
    primaryContainer = VidbayPrimaryContainer,
    onPrimaryContainer = VidbayOnPrimaryContainer,
    secondary = VidbaySecondary,
    onSecondary = VidbayOnSecondary,
    background = VidbayBackground,
    onBackground = VidbayTextPrimary,
    surface = VidbaySurface,
    onSurface = VidbayTextPrimary,
    surfaceVariant = VidbaySurfaceVariant,
    onSurfaceVariant = VidbayTextSecondary,
    surfaceContainer = VidbaySurface,
    surfaceContainerHigh = VidbaySurfaceElevated,
    outline = VidbayOutline,
    error = VidbayError,
    onError = VidbayOnError
)

@Composable
fun VidbayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VidbayDarkColorScheme,
        typography = VidbayTypography,
        content = content
    )
}
