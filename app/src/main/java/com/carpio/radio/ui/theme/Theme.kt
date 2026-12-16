package com.carpio.radio.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val BrandOrange = Color(0xFFFF8A3D)
val BrandCoral = Color(0xFFF0444E)
val BrandMagenta = Color(0xFFB0186E)
val BrandPurple = Color(0xFF6A11CB)
val BrandPink = Color(0xFFFC2D7C)
val BrandGradient = Brush.linearGradient(listOf(BrandPurple, BrandPink))

private val LightFallback = lightColorScheme(
    primary = Color(0xFFC0283A), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD8), onPrimaryContainer = Color(0xFF410008),
    secondary = Color(0xFF8E4A5B), tertiary = Color(0xFF9A4A00),
    background = Color(0xFFFFF8F7), surface = Color(0xFFFFF8F7),
)
private val DarkFallback = darkColorScheme(
    primary = Color(0xFFFFB3B0), onPrimary = Color(0xFF680014),
    primaryContainer = Color(0xFF920F24), onPrimaryContainer = Color(0xFFFFDAD8),
    secondary = Color(0xFFFFB1C3), tertiary = Color(0xFFFFB68A),
    background = Color(0xFF1A1111), surface = Color(0xFF1A1111),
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
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkFallback
        else -> LightFallback
    }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
}
