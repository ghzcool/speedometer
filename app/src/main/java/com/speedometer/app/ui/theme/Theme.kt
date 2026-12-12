package com.speedometer.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SpeedoColorScheme = darkColorScheme(
    primary = SpeedoLime,
    onPrimary = Color.Black,
    primaryContainer = SpeedoLime.copy(alpha = 0.14f),
    onPrimaryContainer = SpeedoLime,
    secondary = SpeedoWhite,
    onSecondary = Color.Black,
    background = SpeedoBlack,
    onBackground = SpeedoWhite,
    surface = SpeedoSurface,
    onSurface = SpeedoWhite,
    surfaceVariant = SpeedoCard,
    onSurfaceVariant = SpeedoMuted,
    surfaceContainer = SpeedoSurface,
    surfaceContainerHigh = SpeedoCard,
    surfaceContainerHighest = SpeedoCard,
    outline = SpeedoBorder,
    outlineVariant = SpeedoBorder,
    error = SpeedoDanger,
    onError = SpeedoWhite
)

private val SpeedoShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SpeedoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpeedoColorScheme,
        typography = SpeedoTypography,
        shapes = SpeedoShapes,
        content = content
    )
}
