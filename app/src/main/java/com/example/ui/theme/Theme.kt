package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val YakPulseDarkColorScheme = darkColorScheme(
    primary = CyanMint,
    onPrimary = OnCyanMint,
    primaryContainer = CyanMintContainer,
    onPrimaryContainer = CyanMint,
    secondary = SoftIndigo,
    onSecondary = OnIndigo,
    secondaryContainer = SoftIndigoContainer,
    onSecondaryContainer = SoftIndigo,
    tertiary = LiveAmber,
    onTertiary = ObsidianBg,
    tertiaryContainer = LiveAmberContainer,
    onTertiaryContainer = LiveAmber,
    error = AlertCoral,
    onError = TextPrimary,
    errorContainer = AlertCoralContainer,
    onErrorContainer = AlertCoral,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface0,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurface2,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder.copy(alpha = 0.6f),
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface0,
    surfaceContainer = ObsidianSurface1,
    surfaceContainerHigh = ObsidianSurface2,
    surfaceContainerHighest = ObsidianSurface3,
)

private val YakPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun YakPulseTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = YakPulseDarkColorScheme,
        typography = Typography,
        shapes = YakPulseShapes,
        content = content,
    )
}
