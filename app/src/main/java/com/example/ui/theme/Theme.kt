package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorErrorText = androidx.compose.ui.graphics.Color(0xFFFFD6D6)

private val DhoniHudColorScheme = darkColorScheme(
    primary = ReactorCyan,
    onPrimary = HudObsidian,
    primaryContainer = ReactorDeepBlue,
    onPrimaryContainer = ReactorPlasmaIce,
    secondary = ReactorElectricBlue,
    onSecondary = HudObsidian,
    secondaryContainer = HudPanelSurface,
    onSecondaryContainer = ReactorCyanBright,
    tertiary = HudAmber,
    onTertiary = HudObsidian,
    background = HudObsidian,
    onBackground = HudTextPrimary,
    surface = HudDeepSpace,
    onSurface = HudTextPrimary,
    surfaceVariant = HudPanelDark,
    onSurfaceVariant = HudTextSecondary,
    surfaceContainerLowest = HudObsidian,
    surfaceContainerLow = HudDeepSpace,
    surfaceContainer = HudPanelDark,
    surfaceContainerHigh = HudPanelElevated,
    surfaceContainerHighest = HudPanelSurface,
    outline = HudBorderCyan,
    outlineVariant = HudBorderCyan.copy(alpha = 0.45f),
    error = HudAlert,
    onError = HudObsidian,
    errorContainer = HudAlertContainer,
    onErrorContainer = ColorErrorText,
)

private val DhoniHudShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DhoniAiTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DhoniHudColorScheme,
        typography = DhoniTypography,
        shapes = DhoniHudShapes,
        content = content,
    )
}
