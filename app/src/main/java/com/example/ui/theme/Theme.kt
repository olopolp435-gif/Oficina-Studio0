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
    tertiary = AxisGreen,
    onTertiary = BgDeep,
    background = BgDeep,
    onBackground = TextPrimary,
    surface = PanelSurface,
    onSurface = TextPrimary,
    surfaceVariant = PanelSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = PanelBorder,
    outlineVariant = PanelDivider,
    error = StatusDanger,
    onError = TextPrimary
)

val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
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
