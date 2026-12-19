package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioLightGlassColorScheme = lightColorScheme(
    primary = AccentViolet,
    onPrimary = TextOnGradient,
    primaryContainer = AccentContainer,
    onPrimaryContainer = OnAccentContainer,
    secondary = AccentBlue,
    onSecondary = TextOnGradient,
    secondaryContainer = GlassMistSky,
    onSecondaryContainer = AccentIndigoDeep,
    tertiary = AccentPink,
    onTertiary = TextOnGradient,
    tertiaryContainer = GlassMistRose,
    onTertiaryContainer = ColorTokens.RoseInk,
    background = GlassPearlBase,
    onBackground = TextPrimary,
    surface = GlassSurfaceStrong,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = GlassPureWhite,
    surfaceContainerLow = GlassPearlCool,
    surfaceContainer = GlassSurfaceStrong,
    surfaceContainerHigh = GlassMistLavender,
    surfaceContainerHighest = GlassBorderCool,
    outline = GlassBorderCool,
    outlineVariant = GlassBorderSubtle,
    error = StatusError,
    onError = TextOnGradient,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

private object ColorTokens {
    val RoseInk = androidx.compose.ui.graphics.Color(0xFF701A5C)
}

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioLightGlassColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
