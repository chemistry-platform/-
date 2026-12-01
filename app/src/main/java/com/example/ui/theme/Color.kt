package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Required Arabic & Semantic Highlight Colors
val ARABIC_BLUE = Color(0xFF6CB4FF)
val LIGHT_YELLOW = Color(0xFFFFE9A0)
val LightYellowTextOnHighlight = Color(0xFF16181D)

val CorrectGreen = Color(0xFF3DD68C)
val CorrectGreenContainer = Color(0xFF102A1E)
val WrongRed = Color(0xFFE5484D)
val WrongRedContainer = Color(0xFF331416)
val FormulaPurple = Color(0xFFB48CFF)
val FormulaPurpleContainer = Color(0xFF241A36)
val TipTeal = Color(0xFF2DD4BF)
val TipTealContainer = Color(0xFF0E2926)

// Dark Palette (exact high-contrast near-black palette — no blue-gray surfaces)
val DarkCanvas = Color(0xFF0B0B0C)
val DarkSurface = Color(0xFF151517)
val DarkSurfaceElevated = Color(0xFF1C1C1F)
val DarkOutline = Color(0xFF262629)
val DarkTextPrimary = Color(0xFFF5F5F7)
val DarkTextMuted = Color(0xFF9E9EA7)

val DarkRedAccent = WrongRed
val DarkRedContainer = WrongRedContainer
val DarkBlueLink = ARABIC_BLUE
val DarkBlueContainer = Color(0xFF162433)

// Light Palette (crisp editorial palette preserving identical semantic hue roles)
val LightCanvas = Color(0xFFF7F7F9)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFEEEEF1)
val LightOutline = Color(0xFFDADCE2)
val LightTextPrimary = Color(0xFF16181D)
val LightTextMuted = Color(0xFF5A606D)

val LightRedAccent = Color(0xFFC93035)
val LightRedContainer = Color(0xFFFDE8E9)
val LightBlueLink = Color(0xFF165EC9)
val LightBlueContainer = Color(0xFFE4EEFD)
val LightGreenContainer = Color(0xFFE3F9EE)
val LightPurpleContainer = Color(0xFFF1E8FF)
val LightTealContainer = Color(0xFFE0FAF6)

@Immutable
data class SemanticColors(
    val arabicText: Color,
    val definitionTranslation: Color,
    val wordSubline: Color,
    val exampleTranslation: Color,
    val cautionHighlight: Color,
    val cautionTextOnHighlight: Color,
    val correctGreen: Color,
    val correctGreenContainer: Color,
    val wrongRed: Color,
    val wrongRedContainer: Color,
    val formulaPurple: Color,
    val formulaPurpleContainer: Color,
    val tipTeal: Color,
    val tipTealContainer: Color,
    val divider: Color,
    val cardSurface: Color,
    val elevatedSurface: Color
)

val DarkSemanticColors = SemanticColors(
    arabicText = ARABIC_BLUE,
    definitionTranslation = ARABIC_BLUE,
    wordSubline = ARABIC_BLUE,
    exampleTranslation = ARABIC_BLUE,
    cautionHighlight = LIGHT_YELLOW,
    cautionTextOnHighlight = LightYellowTextOnHighlight,
    correctGreen = CorrectGreen,
    correctGreenContainer = CorrectGreenContainer,
    wrongRed = WrongRed,
    wrongRedContainer = WrongRedContainer,
    formulaPurple = FormulaPurple,
    formulaPurpleContainer = FormulaPurpleContainer,
    tipTeal = TipTeal,
    tipTealContainer = TipTealContainer,
    divider = DarkOutline,
    cardSurface = DarkSurface,
    elevatedSurface = DarkSurfaceElevated
)

val LightSemanticColors = SemanticColors(
    arabicText = ARABIC_BLUE,
    definitionTranslation = ARABIC_BLUE,
    wordSubline = ARABIC_BLUE,
    exampleTranslation = ARABIC_BLUE,
    cautionHighlight = LIGHT_YELLOW,
    cautionTextOnHighlight = LightYellowTextOnHighlight,
    correctGreen = CorrectGreen,
    correctGreenContainer = LightGreenContainer,
    wrongRed = WrongRed,
    wrongRedContainer = LightRedContainer,
    formulaPurple = FormulaPurple,
    formulaPurpleContainer = LightPurpleContainer,
    tipTeal = TipTeal,
    tipTealContainer = LightTealContainer,
    divider = LightOutline,
    cardSurface = LightSurface,
    elevatedSurface = LightSurfaceElevated
)

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }
