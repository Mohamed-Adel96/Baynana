package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    AUTO,
    LIGHT,
    DARK,
    ROMANTIC_AUTO,
    ROMANTIC_DAY,
    BURGUNDY
}

enum class AppThemeVariant {
    LIGHT,
    DARK,
    ROMANTIC_DAY,
    BURGUNDY
}

val LocalAppThemeVariant = staticCompositionLocalOf { AppThemeVariant.LIGHT }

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

private val RomanticDayColorScheme = lightColorScheme(
    primary = RosePrimaryRomanticDay,
    onPrimary = OnRosePrimaryRomanticDay,
    primaryContainer = RosePrimaryContainerRomanticDay,
    onPrimaryContainer = OnRosePrimaryContainerRomanticDay,
    secondary = WoodSecondaryRomanticDay,
    onSecondary = OnWoodSecondaryRomanticDay,
    secondaryContainer = WoodSecondaryContainerRomanticDay,
    onSecondaryContainer = OnWoodSecondaryContainerRomanticDay,
    tertiary = BlushTertiaryRomanticDay,
    onTertiary = OnBlushTertiaryRomanticDay,
    tertiaryContainer = BlushTertiaryContainerRomanticDay,
    onTertiaryContainer = OnBlushTertiaryContainerRomanticDay,
    background = BlushBackgroundRomanticDay,
    onBackground = OnBlushBackgroundRomanticDay,
    surface = BlushSurfaceRomanticDay,
    onSurface = OnBlushBackgroundRomanticDay,
    surfaceVariant = BlushSurfaceVariantRomanticDay,
    onSurfaceVariant = OnBlushSurfaceVariantRomanticDay,
    outline = BlushOutlineRomanticDay,
    outlineVariant = BlushOutlineVariantRomanticDay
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

private val BurgundyColorScheme = darkColorScheme(
    primary = RosePrimaryBurgundy,
    onPrimary = OnRosePrimaryBurgundy,
    primaryContainer = RosePrimaryContainerBurgundy,
    onPrimaryContainer = OnRosePrimaryContainerBurgundy,
    secondary = WoodSecondaryBurgundy,
    onSecondary = OnWoodSecondaryBurgundy,
    secondaryContainer = WoodSecondaryContainerBurgundy,
    onSecondaryContainer = OnWoodSecondaryContainerBurgundy,
    tertiary = BlushTertiaryBurgundy,
    onTertiary = OnBlushTertiaryBurgundy,
    tertiaryContainer = BlushTertiaryContainerBurgundy,
    onTertiaryContainer = OnBlushTertiaryContainerBurgundy,
    background = WineBackgroundBurgundy,
    onBackground = OnWineBackgroundBurgundy,
    surface = WineSurfaceBurgundy,
    onSurface = OnWineBackgroundBurgundy,
    surfaceVariant = WineSurfaceVariantBurgundy,
    onSurfaceVariant = OnWineSurfaceVariantBurgundy,
    outline = WineOutlineBurgundy,
    outlineVariant = WineOutlineVariantBurgundy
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
    val systemDark = isSystemInDarkTheme()
    val themeVariant = when (themeMode) {
        ThemeMode.AUTO -> if (systemDark) AppThemeVariant.DARK else AppThemeVariant.LIGHT
        ThemeMode.LIGHT -> AppThemeVariant.LIGHT
        ThemeMode.DARK -> AppThemeVariant.DARK
        ThemeMode.ROMANTIC_AUTO -> if (systemDark) AppThemeVariant.BURGUNDY else AppThemeVariant.ROMANTIC_DAY
        ThemeMode.ROMANTIC_DAY -> AppThemeVariant.ROMANTIC_DAY
        ThemeMode.BURGUNDY -> AppThemeVariant.BURGUNDY
    }

    val colorScheme = when (themeVariant) {
        AppThemeVariant.LIGHT -> LightColorScheme
        AppThemeVariant.DARK -> DarkColorScheme
        AppThemeVariant.ROMANTIC_DAY -> RomanticDayColorScheme
        AppThemeVariant.BURGUNDY -> BurgundyColorScheme
    }

    CompositionLocalProvider(LocalAppThemeVariant provides themeVariant) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildBaynanaTypography(isArabic = isArabic),
            shapes = BaynanaShapes,
            content = content
        )
    }
}
