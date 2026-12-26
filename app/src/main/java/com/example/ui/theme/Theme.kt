package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val Xbox360ObsidianScheme = darkColorScheme(
    primary = AcidLime,
    onPrimary = ObsidianBg,
    primaryContainer = XboxEmeraldDeep,
    onPrimaryContainer = RingGlow,
    secondary = BluetoothCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = BluetoothCyanDeep,
    onSecondaryContainer = TextPrimary,
    tertiary = JewelAmberY,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ChassisDark,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ChassisDark,
    surfaceContainerHigh = ChassisElevated,
    outline = TitaniumBorder,
    outlineVariant = ColorTokens.SubtleDivider,
    error = CrimsonAlert,
    onError = TextPrimary
)

private object ColorTokens {
    val SubtleDivider = androidx.compose.ui.graphics.Color(0xFF262D35)
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun Xbox360LinkTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = Xbox360ObsidianScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
