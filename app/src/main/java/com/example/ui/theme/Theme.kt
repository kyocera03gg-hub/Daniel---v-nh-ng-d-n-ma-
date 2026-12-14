package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkFintechColorScheme = darkColorScheme(
    primary = SkyAccent,
    onPrimary = Color(0xFF04121C),
    primaryContainer = PanelElevated,
    onPrimaryContainer = TextPrimary,
    secondary = EmeraldUp,
    onSecondary = Color(0xFF04110C),
    secondaryContainer = Color(0xFF0F2B26),
    onSecondaryContainer = EmeraldUp,
    tertiary = VioletAccent,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF231B3B),
    onTertiaryContainer = VioletAccent,
    error = CoralDown,
    onError = Color.White,
    errorContainer = Color(0xFF3A1220),
    onErrorContainer = CoralDown,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = PanelDark,
    onSurface = TextPrimary,
    surfaceVariant = PanelElevated,
    onSurfaceVariant = TextMuted,
    outline = LineBorder,
    outlineVariant = LineBorderStrong,
)

private val LightFintechColorScheme = lightColorScheme(
    primary = SkyDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = EmeraldDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color.White,
    error = CoralDark,
    onError = Color.White,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightMuted,
    outline = LightOutline,
    outlineVariant = LightOutline,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun SoThuChiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkFintechColorScheme else LightFintechColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
