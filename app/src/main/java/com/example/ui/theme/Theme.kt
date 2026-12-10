package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FindMateLightColorScheme = lightColorScheme(
    primary = Navy800,
    onPrimary = PureWhite,
    primaryContainer = Lavender100,
    onPrimaryContainer = Navy800,
    secondary = Lavender500,
    onSecondary = PureWhite,
    secondaryContainer = Lavender50,
    onSecondaryContainer = Lavender600,
    tertiary = Navy600,
    onTertiary = PureWhite,
    tertiaryContainer = Navy100,
    onTertiaryContainer = Navy900,
    background = PearlBackground,
    onBackground = DeepInk,
    surface = PureWhite,
    onSurface = DeepInk,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = SlateText,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = PearlBackground,
    surfaceContainer = SurfaceMuted,
    surfaceContainerHigh = ColorTokens.SurfaceHigh,
    outline = SlateBorder,
    outlineVariant = ColorTokens.OutlineLight,
    error = StatusCoral,
    onError = PureWhite,
    errorContainer = StatusCoralContainer,
    onErrorContainer = StatusCoral
)

private val FindMateDarkColorScheme = darkColorScheme(
    primary = Lavender300,
    onPrimary = Navy900,
    primaryContainer = Navy700,
    onPrimaryContainer = Lavender100,
    secondary = Lavender200,
    onSecondary = Navy900,
    secondaryContainer = DarkNavyElevated,
    onSecondaryContainer = Lavender100,
    tertiary = Navy100,
    onTertiary = Navy900,
    tertiaryContainer = Navy700,
    onTertiaryContainer = PureWhite,
    background = DarkNavySurface,
    onBackground = DarkTextPrimary,
    surface = DarkNavyCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkNavyElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkNavySurface,
    surfaceContainerLow = DarkNavyCard,
    surfaceContainer = DarkNavyElevated,
    surfaceContainerHigh = Navy700,
    outline = Navy600,
    outlineVariant = Navy700,
    error = StatusCoralContainer,
    onError = StatusCoral,
    errorContainer = StatusCoral,
    onErrorContainer = PureWhite
)

private object ColorTokens {
    val SurfaceHigh = androidx.compose.ui.graphics.Color(0xFFE5E9F6)
    val OutlineLight = androidx.compose.ui.graphics.Color(0xFFE7EAF5)
}

val FindMateShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FindMateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FindMateDarkColorScheme else FindMateLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = FindMateShapes,
        content = content
    )
}
