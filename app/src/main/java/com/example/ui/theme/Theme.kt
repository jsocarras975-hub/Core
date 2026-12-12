package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CorePulseDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianCanvas,
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = SignalEmerald,
    onSecondary = ObsidianCanvas,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = SignalEmerald,
    tertiary = InstrumentAmber,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = InstrumentAmber,
    error = AlertCrimson,
    onError = TitaniumWhite,
    errorContainer = CrimsonContainer,
    onErrorContainer = AlertCrimson,
    background = ObsidianCanvas,
    onBackground = TitaniumWhite,
    surface = CarbonSurface,
    onSurface = TitaniumWhite,
    surfaceVariant = SteelSurfaceVariant,
    onSurfaceVariant = SlateSecondary,
    outline = HairlineBezel,
    outlineVariant = HairlineGlow,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = SteelSurfaceVariant,
    surfaceContainerHigh = ElevatedGraphite,
    surfaceContainerHighest = HairlineBezel
)

@Immutable
data class TelemetryPalette(
    val cyan: Color = ElectricCyan,
    val emerald: Color = SignalEmerald,
    val amber: Color = InstrumentAmber,
    val crimson: Color = AlertCrimson,
    val violet: Color = TelemetryViolet,
    val bezel: Color = HairlineBezel,
    val mutedText: Color = SlateMuted
)

val LocalTelemetryPalette = staticCompositionLocalOf { TelemetryPalette() }

val CorePulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CorePulseTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalTelemetryPalette provides TelemetryPalette()) {
        MaterialTheme(
            colorScheme = CorePulseDarkColorScheme,
            typography = CorePulseTypography,
            shapes = CorePulseShapes,
            content = content
        )
    }
}
