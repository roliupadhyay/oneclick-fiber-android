package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MyJioLightColorScheme =
  lightColorScheme(
    primary = RoyalBluePrimary,
    onPrimary = MyJioSurfaceWhite,
    primaryContainer = LightBlueContainer,
    onPrimaryContainer = RoyalBluePrimary,
    secondary = VibrantBlue,
    onSecondary = MyJioSurfaceWhite,
    secondaryContainer = LightBlueContainer,
    onSecondaryContainer = RoyalBluePrimary,
    tertiary = GoldAmber,
    onTertiary = OnGoldAmber,
    background = MyJioBackground,
    onBackground = DarkSlateText,
    surface = MyJioSurfaceWhite,
    onSurface = DarkSlateText,
    surfaceVariant = MyJioSurfaceVariant,
    onSurfaceVariant = MutedSubtitle,
    outline = MyJioBorderSubtle,
    outlineVariant = MyJioBorderSubtle,
  )

private val OneClickShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun OneClickFiberTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = MyJioLightColorScheme,
    typography = OneClickTypography,
    shapes = OneClickShapes,
    content = content,
  )
}
