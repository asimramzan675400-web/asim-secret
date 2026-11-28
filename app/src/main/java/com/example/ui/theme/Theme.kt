package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AsimDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ElevatedNavy,
    onPrimaryContainer = ElectricCyan,
    secondary = VioletGlow,
    onSecondary = TextPrimary,
    secondaryContainer = DeepPurpleAccent,
    onSecondaryContainer = TextPrimary,
    tertiary = GoldAccent,
    onTertiary = ObsidianBlack,
    tertiaryContainer = GoldSoft,
    onTertiaryContainer = GoldAccent,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = MidnightNavy,
    onSurface = TextPrimary,
    surfaceVariant = DeepNavySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = MidnightNavy,
    surfaceContainer = DeepNavySurface,
    surfaceContainerHigh = ElevatedNavy,
    outline = GlassBorder,
    outlineVariant = SubtleBorder,
    error = CrimsonAlert,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonAlert,
)

private val AsimShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AsimSecretTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = AsimDarkColorScheme,
        typography = AsimTypography,
        shapes = AsimShapes,
        content = content,
    )
}
