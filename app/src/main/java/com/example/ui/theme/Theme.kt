package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AlMakhzanjiDarkColorScheme = darkColorScheme(
    primary = ERROR_RED,
    onPrimary = Color.White,
    primaryContainer = DarkSurfaceElevated,
    onPrimaryContainer = ERROR_RED,
    secondary = ARABIC_BLUE,
    onSecondary = DarkCanvas,
    secondaryContainer = DarkSurfaceElevated,
    onSecondaryContainer = ARABIC_BLUE,
    tertiary = SectionTeal,
    onTertiary = DarkCanvas,
    tertiaryContainer = DarkSurfaceElevated,
    onTertiaryContainer = SectionTeal,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextMuted,
    surfaceContainerLowest = DarkCanvas,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = DarkOutline,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = ERROR_RED,
    onError = Color.White,
    errorContainer = DarkSurfaceElevated,
    onErrorContainer = ERROR_RED
)

private val AlMakhzanjiLightColorScheme = lightColorScheme(
    primary = LightRedAccent,
    onPrimary = Color.White,
    primaryContainer = LightSurfaceElevated,
    onPrimaryContainer = LightRedAccent,
    secondary = LightBlueLink,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceElevated,
    onSecondaryContainer = LightBlueLink,
    tertiary = LightSectionTeal,
    onTertiary = Color.White,
    tertiaryContainer = LightSurfaceElevated,
    onTertiaryContainer = LightSectionTeal,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightCanvas,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceElevated,
    surfaceContainerHighest = LightOutline,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = LightWrongRed,
    onError = Color.White,
    errorContainer = LightSurfaceElevated,
    onErrorContainer = LightRedAccent
)

private val AlMakhzanjiHighContrastDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF7A7E),
    onPrimary = HcDarkCanvas,
    primaryContainer = HcDarkSurfaceElevated,
    onPrimaryContainer = Color(0xFFFF7A7E),
    secondary = HcDarkArabicBlue,
    onSecondary = HcDarkCanvas,
    secondaryContainer = HcDarkSurfaceElevated,
    onSecondaryContainer = HcDarkArabicBlue,
    tertiary = HighContrastDarkSectionPalette.meanings.accent,
    onTertiary = HcDarkCanvas,
    tertiaryContainer = HcDarkSurfaceElevated,
    onTertiaryContainer = HighContrastDarkSectionPalette.meanings.accent,
    background = HcDarkCanvas,
    onBackground = HcDarkTextPrimary,
    surface = HcDarkSurface,
    onSurface = HcDarkTextPrimary,
    surfaceVariant = HcDarkSurfaceElevated,
    onSurfaceVariant = HcDarkTextMuted,
    surfaceContainerLowest = HcDarkCanvas,
    surfaceContainerLow = HcDarkSurface,
    surfaceContainer = HcDarkSurface,
    surfaceContainerHigh = HcDarkSurfaceElevated,
    surfaceContainerHighest = HcDarkOutline,
    outline = HcDarkOutline,
    outlineVariant = HcDarkOutline,
    error = Color(0xFFFF7A7E),
    onError = HcDarkCanvas,
    errorContainer = HcDarkSurfaceElevated,
    onErrorContainer = Color(0xFFFF7A7E)
)

private val AlMakhzanjiHighContrastLightColorScheme = lightColorScheme(
    primary = Color(0xFF6B0910),
    onPrimary = Color.White,
    primaryContainer = HcLightSurfaceElevated,
    onPrimaryContainer = Color(0xFF6B0910),
    secondary = HcLightArabicBlue,
    onSecondary = Color.White,
    secondaryContainer = HcLightSurfaceElevated,
    onSecondaryContainer = HcLightArabicBlue,
    tertiary = HighContrastLightSectionPalette.meanings.accent,
    onTertiary = Color.White,
    tertiaryContainer = HcLightSurfaceElevated,
    onTertiaryContainer = HighContrastLightSectionPalette.meanings.accent,
    background = HcLightCanvas,
    onBackground = HcLightTextPrimary,
    surface = HcLightSurface,
    onSurface = HcLightTextPrimary,
    surfaceVariant = HcLightSurfaceElevated,
    onSurfaceVariant = HcLightTextMuted,
    surfaceContainerLowest = HcLightSurface,
    surfaceContainerLow = HcLightSurfaceElevated,
    surfaceContainer = HcLightSurface,
    surfaceContainerHigh = HcLightSurfaceElevated,
    surfaceContainerHighest = HcLightOutline,
    outline = HcLightOutline,
    outlineVariant = HcLightOutline,
    error = Color(0xFF6B0910),
    onError = Color.White,
    errorContainer = HcLightSurfaceElevated,
    onErrorContainer = Color(0xFF6B0910)
)

val AlMakhzanjiShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

fun applyColorOverridesToScheme(
    base: androidx.compose.material3.ColorScheme,
    overrides: Map<ColorRole, Int>
): androidx.compose.material3.ColorScheme {
    if (overrides.isEmpty()) return base
    fun resolved(role: ColorRole, fallback: Color): Color =
        overrides[role]?.let { ContrastMath.colorFromArgbInt(it) } ?: fallback

    val bg = resolved(ColorRole.BACKGROUND, base.background)
    val surface = resolved(ColorRole.CARD_SURFACE, base.surface)
    val onText = resolved(ColorRole.ENGLISH_TEXT, base.onSurface)
    val secondaryText = resolved(ColorRole.SECONDARY_TEXT, base.onSurfaceVariant)
    val errorColor = resolved(ColorRole.ERROR_RED, base.error)
    val arBlue = resolved(ColorRole.ARABIC_BLUE, base.secondary)
    val meaningsColor = resolved(ColorRole.MEANINGS, base.tertiary)

    return base.copy(
        primary = errorColor,
        onPrimary = ContrastMath.readableForegroundOn(errorColor),
        onPrimaryContainer = errorColor,
        secondary = arBlue,
        onSecondary = ContrastMath.readableForegroundOn(arBlue),
        onSecondaryContainer = arBlue,
        tertiary = meaningsColor,
        onTertiary = ContrastMath.readableForegroundOn(meaningsColor),
        onTertiaryContainer = meaningsColor,
        background = bg,
        onBackground = onText,
        surface = surface,
        onSurface = onText,
        onSurfaceVariant = secondaryText,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        error = errorColor,
        onError = ContrastMath.readableForegroundOn(errorColor),
        onErrorContainer = errorColor
    )
}

@Composable
fun AlMakhzanjiTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    highContrast: Boolean = false,
    customOverrides: Map<ColorRole, Int> = emptyMap(),
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val baseScheme = when {
        useDark && highContrast -> AlMakhzanjiHighContrastDarkColorScheme
        !useDark && highContrast -> AlMakhzanjiHighContrastLightColorScheme
        useDark -> AlMakhzanjiDarkColorScheme
        else -> AlMakhzanjiLightColorScheme
    }
    val baseSemantic = when {
        useDark && highContrast -> HighContrastDarkSemanticColors
        !useDark && highContrast -> HighContrastLightSemanticColors
        useDark -> DarkSemanticColors
        else -> LightSemanticColors
    }

    val colorScheme = applyColorOverridesToScheme(baseScheme, customOverrides)
    val semanticColors = baseSemantic.withRoleOverrides(customOverrides)

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AlMakhzanjiTypography,
            shapes = AlMakhzanjiShapes,
            content = content
        )
    }
}
