package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NexusDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = UserBubbleBg,
    onPrimaryContainer = SkyHighlight,
    secondary = ElectricCyan,
    onSecondary = Color(0xFF04141D),
    secondaryContainer = Color(0xFF0C2A3B),
    onSecondaryContainer = CyanBright,
    tertiary = SkyHighlight,
    onTertiary = Color(0xFF041625),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CodeBlockBg,
    surfaceContainerLow = ObsidianSidebarBg,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceElevated,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = GlassBorder,
    outlineVariant = GlassBorderSubtle,
    error = StatusRose,
    onError = Color.White,
    errorContainer = StatusRoseBg,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val NexusShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NexusAiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NexusDarkColorScheme,
        typography = NexusTypography,
        shapes = NexusShapes,
        content = content
    )
}
