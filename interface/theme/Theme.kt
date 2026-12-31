package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ForgeDarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = TextPrimary,
    primaryContainer = AccentBlueSoft,
    onPrimaryContainer = AccentBlueOutline,
    secondary = PanelSurfaceElevated,
    onSecondary = TextPrimary,
    secondaryContainer = PanelSurfacePressed,
    onSecondaryContainer = TextPrimary,
    tertiary = SelectionOrange,
    onTertiary = BgDeep,
    background = BgDeep,
    onBackground = TextPrimary,
    surface = PanelSurface,
    onSurface = TextPrimary,
    surfaceVariant = PanelSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = PanelBorderLight,
    outlineVariant = PanelDivider,
    error = StatusDanger,
    onError = TextPrimary
)

// Subtle, technical Blender-like corner rounding
val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp)
)

@Composable
fun Forge3DTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ForgeDarkColorScheme,
        typography = ForgeTypography,
        shapes = ForgeShapes,
        content = content
    )
}
