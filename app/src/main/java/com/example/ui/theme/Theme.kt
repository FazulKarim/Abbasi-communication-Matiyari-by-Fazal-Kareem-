package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AbbasiLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = SlateNavy,
    onSecondary = Color.White,
    secondaryContainer = SurfaceMuted,
    onSecondaryContainer = SlateNavy,
    tertiary = AmberWarning,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    error = CrimsonUdhar,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimsonContainer,
    background = CanvasLightGray,
    onBackground = SlateNavy,
    surface = CardWhite,
    onSurface = SlateNavy,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = SlateSecondary,
    outline = SubtleBorder,
    outlineVariant = SubtleBorder
)

val AbbasiShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AbbasiPosTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AbbasiLightColorScheme,
        typography = Typography,
        shapes = AbbasiShapes,
        content = content
    )
}
