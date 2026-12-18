package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = StudioBlack,
    primaryContainer = GoldContainer,
    onPrimaryContainer = OnGoldContainer,
    secondary = GoldBright,
    onSecondary = StudioBlack,
    secondaryContainer = StudioPanelElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = GoldBright,
    onTertiary = StudioBlack,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = OnGoldContainer,
    background = StudioBlack,
    onBackground = TextPrimary,
    surface = StudioCharcoal,
    onSurface = TextPrimary,
    surfaceVariant = StudioPanel,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioBlack,
    surfaceContainerLow = StudioCharcoal,
    surfaceContainer = StudioPanel,
    surfaceContainerHigh = StudioPanelElevated,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = StatusError,
    onError = StudioBlack,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
