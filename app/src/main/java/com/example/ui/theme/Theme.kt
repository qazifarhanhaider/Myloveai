package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MunaDarkColorScheme = darkColorScheme(
    primary = NeonPurple,
    onPrimary = Color.White,
    primaryContainer = VividViolet,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricBlue,
    onSecondary = ObsidianBlack,
    secondaryContainer = Color(0xFF0A2A42),
    onSecondaryContainer = ElectricBlue,
    tertiary = WarmMagenta,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepCosmicPurple,
    onSurface = TextPrimary,
    surfaceVariant = MidnightViolet,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    outlineVariant = Color(0x26A855F7),
    error = RoseError,
    onError = ObsidianBlack
)

private val MunaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun MunaAITheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MunaDarkColorScheme,
        typography = MunaTypography,
        shapes = MunaShapes,
        content = content
    )
}
