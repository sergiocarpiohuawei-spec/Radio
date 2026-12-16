package com.carpio.radio.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Mismos colores que CarpioTV: siempre oscuro con acento rojo. */
val Accent = Color(0xFFE53935)
val AppBackground = Color(0xFF0E0F13)
val AppSurface = Color(0xFF1C1F27)

private val CarpioColors = darkColorScheme(
    primary = Accent, onPrimary = Color.White,
    primaryContainer = Accent, onPrimaryContainer = Color.White,
    secondary = Color(0xFFE6E6E6), onSecondary = Color(0xFF111111),
    secondaryContainer = Color(0xFF2E323C), onSecondaryContainer = Color.White,
    tertiary = Color.White,
    tertiaryContainer = Color(0xFF3A1C1E), onTertiaryContainer = Color.White,
    background = AppBackground, onBackground = Color.White,
    surface = AppSurface, onSurface = Color.White,
    surfaceVariant = Color(0xFF22252D), onSurfaceVariant = Color(0xFFA0A4AE),
    surfaceContainerLowest = AppBackground, surfaceContainerLow = Color(0xFF16181E),
    surfaceContainer = AppSurface, surfaceContainerHigh = AppSurface,
    surfaceContainerHighest = Color(0xFF262A33),
    outline = Color(0xFF787C86), outlineVariant = Color(0xFF3A3E48),
)

private val AppTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun RadioTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CarpioColors, typography = AppTypography, shapes = AppShapes, content = content)
}
