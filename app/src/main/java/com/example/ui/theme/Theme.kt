package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorMixSurfaceHighest = androidx.compose.ui.graphics.Color(0xFF1D3150)

private val PhantomDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = OnNeonDark,
    primaryContainer = ElectricBlueDeep,
    onPrimaryContainer = IceWhite,
    secondary = ElectricBlue,
    onSecondary = IceWhite,
    secondaryContainer = GlassPanelElevated,
    onSecondaryContainer = NeonCyan,
    tertiary = HazardAmber,
    onTertiary = OnNeonDark,
    background = AbyssVoid,
    onBackground = IceWhite,
    surface = TacticalSlate,
    onSurface = IceWhite,
    surfaceVariant = GlassPanel,
    onSurfaceVariant = SteelSlate,
    outline = GlassBorder,
    outlineVariant = SubtleDivider,
    error = EliminationCrimson,
    onError = IceWhite,
    surfaceContainerLowest = AbyssVoid,
    surfaceContainerLow = TacticalSlate,
    surfaceContainer = GlassPanel,
    surfaceContainerHigh = GlassPanelElevated,
    surfaceContainerHighest = ColorMixSurfaceHighest
)

val PhantomShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PhantomStrikeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PhantomDarkColorScheme,
        typography = PhantomTypography,
        shapes = PhantomShapes,
        content = content
    )
}
