package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RoadTunesColorScheme = darkColorScheme(
    primary = BrightOrange,
    onPrimary = ObsidianBlack,
    primaryContainer = DeepOrangeContainer,
    onPrimaryContainer = WarmAmber,
    secondary = VibrantOrange,
    onSecondary = ObsidianBlack,
    secondaryContainer = CharcoalCard,
    onSecondaryContainer = TextPrimary,
    tertiary = WarmAmber,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PureDrivingBlack,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalElevated,
    surfaceContainerHigh = CharcoalCard,
    surfaceContainerHighest = CharcoalBorder,
    outline = CharcoalBorder,
    outlineVariant = CharcoalCard,
    error = ErrorRed,
    onError = ObsidianBlack
)

private val RoadTunesShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun RoadTunesTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RoadTunesColorScheme,
        typography = RoadTunesTypography,
        shapes = RoadTunesShapes,
        content = content
    )
}
