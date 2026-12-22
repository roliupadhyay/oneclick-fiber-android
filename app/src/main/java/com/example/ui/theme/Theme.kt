package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme =
  darkColorScheme(
    primary = FiberCyanBright,
    onPrimary = FiberNavy,
    primaryContainer = FiberCyanContainerDark,
    onPrimaryContainer = Color(0xFFB5F0FC),
    secondary = FiberNavyContainer,
    onSecondary = FiberDarkTextPrimary,
    secondaryContainer = FiberDarkSurfaceVariant,
    onSecondaryContainer = FiberDarkTextPrimary,
    tertiary = FiberSuccessDark,
    onTertiary = FiberNavy,
    background = FiberDarkBackground,
    onBackground = FiberDarkTextPrimary,
    surface = FiberDarkSurface,
    onSurface = FiberDarkTextPrimary,
    surfaceVariant = FiberDarkSurfaceVariant,
    onSurfaceVariant = FiberDarkTextSecondary,
    outline = FiberDarkOutline,
    outlineVariant = Color(0xFF1D3550),
  )

private val LightColorScheme =
  lightColorScheme(
    primary = FiberCyan,
    onPrimary = Color.White,
    primaryContainer = FiberCyanContainerLight,
    onPrimaryContainer = FiberNavy,
    secondary = FiberNavy,
    onSecondary = Color.White,
    secondaryContainer = FiberLightSurfaceVariant,
    onSecondaryContainer = FiberLightTextPrimary,
    tertiary = FiberSuccessLight,
    onTertiary = Color.White,
    background = FiberLightBackground,
    onBackground = FiberLightTextPrimary,
    surface = FiberLightSurface,
    onSurface = FiberLightTextPrimary,
    surfaceVariant = FiberLightSurfaceVariant,
    onSurfaceVariant = FiberLightTextSecondary,
    outline = FiberLightOutline,
    outlineVariant = Color(0xFFDCE7EF),
  )

private val OneClickShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
  )

@Composable
fun OneClickFiberTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = OneClickShapes,
    content = content,
  )
}
