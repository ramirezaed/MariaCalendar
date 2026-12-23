package com.example.widget.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import com.example.widget.model.EventPalette

// Paleta de la app, derivada del widget (#261D1E + rosa #F2B8B5) para Material 3 oscuro.
val AppBackground = Color(0xFF171213)
val AppSurface = Color(0xFF261D1E)
val AppSurfaceHigh = Color(0xFF322829)
val AppSurfaceHighest = Color(0xFF3D3132)
val AppOnSurface = Color(0xFFF4E8E7)
val AppOnSurfaceVariant = Color(0xFFD6C1C1)
val AppOutline = Color(0xFF9F8B8C)
val AppOutlineVariant = Color(0xFF4E3F40)
val AppPrimary = Color(0xFFF2B8B5)
val AppOnPrimary = Color(0xFF442326)
val AppPrimaryContainer = Color(0xFF5D3A3C)
val AppOnPrimaryContainer = Color(0xFFFFDAD8)
val AppSecondary = Color(0xFFDCC2C1)
val AppOnSecondary = Color(0xFF3E2C2C)
val AppSecondaryContainer = Color(0xFF563F40)
val AppOnSecondaryContainer = Color(0xFFF8DDDC)
val AppTertiary = Color(0xFFE7C58F)
val AppOnTertiary = Color(0xFF412F0D)
val AppTertiaryContainer = Color(0xFF5B4521)
val AppOnTertiaryContainer = Color(0xFFFFE1AE)
val AppError = Color(0xFFFFB4AB)
val AppOnError = Color(0xFF690005)
val AppErrorContainer = Color(0xFF93000A)
val AppOnErrorContainer = Color(0xFFFFDAD6)
val EventInk = Color(0xFF211819)

/** Color de Compose para cada color pastel de la paleta compartida. */
fun EventPalette.toComposeColor(): Color = Color(hex.toColorInt())

fun EventPalette.onColor(): Color = if (this == EventPalette.LAVENDER) Color(0xFF12233D) else EventInk
