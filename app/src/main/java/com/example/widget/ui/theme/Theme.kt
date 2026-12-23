package com.example.widget.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ColorInversePrimary = AppOnPrimaryContainer
private val ColorSurfaceLow = androidx.compose.ui.graphics.Color(0xFF201819)
private val ColorSurfaceLowest = androidx.compose.ui.graphics.Color(0xFF120D0E)

private val DarkColorScheme = darkColorScheme(
    primary = AppPrimary,
    onPrimary = AppOnPrimary,
    primaryContainer = AppPrimaryContainer,
    onPrimaryContainer = AppOnPrimaryContainer,
    inversePrimary = ColorInversePrimary,
    secondary = AppSecondary,
    onSecondary = AppOnSecondary,
    secondaryContainer = AppSecondaryContainer,
    onSecondaryContainer = AppOnSecondaryContainer,
    tertiary = AppTertiary,
    onTertiary = AppOnTertiary,
    tertiaryContainer = AppTertiaryContainer,
    onTertiaryContainer = AppOnTertiaryContainer,
    background = AppBackground,
    onBackground = AppOnSurface,
    surface = AppSurface,
    onSurface = AppOnSurface,
    surfaceVariant = AppSurfaceHigh,
    onSurfaceVariant = AppOnSurfaceVariant,
    surfaceTint = AppPrimary,
    inverseSurface = AppOnSurface,
    inverseOnSurface = AppSurface,
    error = AppError,
    onError = AppOnError,
    errorContainer = AppErrorContainer,
    onErrorContainer = AppOnErrorContainer,
    outline = AppOutline,
    outlineVariant = AppOutlineVariant,
    scrim = AppBackground,
    surfaceBright = AppSurfaceHighest,
    surfaceContainer = AppSurface,
    surfaceContainerHigh = AppSurfaceHigh,
    surfaceContainerHighest = AppSurfaceHighest,
    surfaceContainerLow = ColorSurfaceLow,
    surfaceContainerLowest = ColorSurfaceLowest,
    surfaceDim = AppBackground,
)

/**
 * Tema oscuro fijo de la app. No usa colores dinámicos para mantener la identidad rosa cálida
 * del widget en todos los dispositivos.
 */
@Composable
fun WidgetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content,
    )
}
