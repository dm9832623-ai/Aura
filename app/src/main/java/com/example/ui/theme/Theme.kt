package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AetherDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyanDark,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = SoftIceText,
    secondary = EmeraldPulse,
    onSecondary = OnCyanDark,
    secondaryContainer = EmeraldPulseContainer,
    onSecondaryContainer = OnEmeraldPulseContainer,
    tertiary = SolarAmber,
    onTertiary = OnCyanDark,
    tertiaryContainer = SolarAmberContainer,
    onTertiaryContainer = OnSolarAmberContainer,
    background = ObsidianVoid,
    onBackground = SoftIceText,
    surface = ObsidianSurface,
    onSurface = SoftIceText,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = CoralError,
    onError = OnCyanDark,
    errorContainer = CoralErrorContainer,
    onErrorContainer = OnCoralErrorContainer,
)

private val AetherLightColorScheme = lightColorScheme(
    primary = FrostPrimary,
    onPrimary = FrostSurface,
    primaryContainer = FrostPrimaryContainer,
    onPrimaryContainer = FrostOnSurface,
    secondary = EmeraldPulse,
    onSecondary = FrostSurface,
    secondaryContainer = OnEmeraldPulseContainer,
    onSecondaryContainer = EmeraldPulseContainer,
    tertiary = SolarAmber,
    onTertiary = FrostSurface,
    tertiaryContainer = OnSolarAmberContainer,
    onTertiaryContainer = SolarAmberContainer,
    background = FrostBackground,
    onBackground = FrostOnSurface,
    surface = FrostSurface,
    onSurface = FrostOnSurface,
    surfaceVariant = FrostSurfaceElevated,
    onSurfaceVariant = FrostOnSurfaceVariant,
    outline = FrostOutline,
    outlineVariant = FrostOutline,
)

val AetherShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun AetherTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) AetherDarkColorScheme else AetherLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AetherTypography,
        shapes = AetherShapes,
        content = content,
    )
}
