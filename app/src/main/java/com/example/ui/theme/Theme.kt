package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorOutlineSubtle = androidx.compose.ui.graphics.Color(0xFF26262D)

private val PulseIrDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = AmberInk,
    primaryContainer = AmberMuted,
    onPrimaryContainer = AmberTextOnDark,
    secondary = KeyCapHighlight,
    onSecondary = InkPrimary,
    secondaryContainer = KeyCapSurface,
    onSecondaryContainer = InkPrimary,
    tertiary = PowerCrimson,
    onTertiary = InkPrimary,
    tertiaryContainer = PowerCrimsonContainer,
    onTertiaryContainer = PowerCrimsonBright,
    background = ChassisBlack,
    onBackground = InkPrimary,
    surface = DeckSurface,
    onSurface = InkPrimary,
    surfaceVariant = KeyCapSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ChassisBlack,
    surfaceContainerLow = ChassisGlow,
    surfaceContainer = DeckSurface,
    surfaceContainerHigh = DeckSurfaceHigh,
    surfaceContainerHighest = KeyCapSurface,
    outline = HardwareBorder,
    outlineVariant = ColorOutlineSubtle,
    error = PowerCrimson,
    onError = InkPrimary,
    errorContainer = PowerCrimsonContainer,
    onErrorContainer = PowerCrimsonBright
)

val PulseIrShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PulseIrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulseIrDarkColorScheme,
        typography = PulseIrTypography,
        shapes = PulseIrShapes,
        content = content
    )
}
