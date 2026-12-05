package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    AUTO,
    LIGHT,
    DARK
}

private val LightColorScheme = lightColorScheme(
    primary = RosePrimaryLight,
    onPrimary = OnRosePrimaryLight,
    primaryContainer = RosePrimaryContainerLight,
    onPrimaryContainer = OnRosePrimaryContainerLight,
    secondary = WoodSecondaryLight,
    onSecondary = OnWoodSecondaryLight,
    secondaryContainer = WoodSecondaryContainerLight,
    onSecondaryContainer = OnWoodSecondaryContainerLight,
    tertiary = BlushTertiaryLight,
    onTertiary = OnBlushTertiaryLight,
    tertiaryContainer = BlushTertiaryContainerLight,
    onTertiaryContainer = OnBlushTertiaryContainerLight,
    background = CreamBackgroundLight,
    onBackground = OnCreamBackgroundLight,
    surface = CreamSurfaceLight,
    onSurface = OnCreamBackgroundLight,
    surfaceVariant = CreamSurfaceVariantLight,
    onSurfaceVariant = OnCreamSurfaceVariantLight,
    outline = CreamOutlineLight,
    outlineVariant = CreamOutlineVariantLight
)

private val DarkColorScheme = darkColorScheme(
    primary = RosePrimaryDark,
    onPrimary = OnRosePrimaryDark,
    primaryContainer = RosePrimaryContainerDark,
    onPrimaryContainer = OnRosePrimaryContainerDark,
    secondary = WoodSecondaryDark,
    onSecondary = OnWoodSecondaryDark,
    secondaryContainer = WoodSecondaryContainerDark,
    onSecondaryContainer = OnWoodSecondaryContainerDark,
    tertiary = BlushTertiaryDark,
    onTertiary = OnBlushTertiaryDark,
    tertiaryContainer = BlushTertiaryContainerDark,
    onTertiaryContainer = OnBlushTertiaryContainerDark,
    background = PlumBackgroundDark,
    onBackground = OnPlumBackgroundDark,
    surface = PlumSurfaceDark,
    onSurface = OnPlumBackgroundDark,
    surfaceVariant = PlumSurfaceVariantDark,
    onSurfaceVariant = OnPlumSurfaceVariantDark,
    outline = PlumOutlineDark,
    outlineVariant = PlumOutlineVariantDark
)

val BaynanaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BaynanaTheme(
    themeMode: ThemeMode = ThemeMode.AUTO,
    isArabic: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildBaynanaTypography(isArabic = isArabic),
        shapes = BaynanaShapes,
        content = content
    )
}
