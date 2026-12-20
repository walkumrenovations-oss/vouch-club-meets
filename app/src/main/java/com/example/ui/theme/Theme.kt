package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VouchDarkColorScheme = darkColorScheme(
    primary = CoralVermilion,
    onPrimary = Color(0xFF210A07),
    primaryContainer = CoralVermilionMuted,
    onPrimaryContainer = Color(0xFFFFDBD4),
    secondary = ChampagneBrass,
    onSecondary = Color(0xFF221807),
    secondaryContainer = ChampagneBrassMuted,
    onSecondaryContainer = Color(0xFFF3E2C5),
    tertiary = EmeraldSeal,
    onTertiary = Color(0xFF052115),
    tertiaryContainer = EmeraldSealMuted,
    onTertiaryContainer = Color(0xFFBDF7DA),
    background = ObsidianBackground,
    onBackground = IvoryText,
    surface = CharcoalSurface,
    onSurface = IvoryText,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = WarmTaupeText,
    surfaceContainerLowest = Color(0xFF0B0B0D),
    surfaceContainerLow = Color(0xFF151518),
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalSurfaceHigh,
    surfaceContainerHighest = CharcoalSurfaceHighest,
    outline = CharcoalOutline,
    outlineVariant = CharcoalOutlineVariant,
    error = SoftError,
    onError = Color(0xFF3E0004),
    errorContainer = SoftErrorContainer,
    onErrorContainer = Color(0xFFFFDAD9)
)

private val VouchLightColorScheme = lightColorScheme(
    primary = DeepVermilion,
    onPrimary = Color.White,
    primaryContainer = DeepVermilionSoft,
    onPrimaryContainer = Color(0xFF410E08),
    secondary = BurnishedBrass,
    onSecondary = Color.White,
    secondaryContainer = BurnishedBrassSoft,
    onSecondaryContainer = Color(0xFF35240A),
    tertiary = DeepEmerald,
    onTertiary = Color.White,
    tertiaryContainer = DeepEmeraldSoft,
    onTertiaryContainer = Color(0xFF093624),
    background = LinenBackground,
    onBackground = EspressoText,
    surface = CreamSurface,
    onSurface = EspressoText,
    surfaceVariant = SandSurfaceHigh,
    onSurfaceVariant = StoneText,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F2EA),
    surfaceContainer = SandSurfaceHigh,
    surfaceContainerHigh = SandSurfaceHighest,
    surfaceContainerHighest = Color(0xFFDFD6C9),
    outline = SandOutline,
    outlineVariant = SandOutlineVariant,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = Color(0xFF410E0B)
)

val VouchShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VouchTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VouchDarkColorScheme else VouchLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VouchTypography,
        shapes = VouchShapes,
        content = content
    )
}
