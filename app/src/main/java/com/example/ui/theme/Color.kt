package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Preserved signature Arabic Blue & Semantic Highlights
val ARABIC_BLUE = Color(0xFF6CB4FF)
val LightArabicBlue = Color(0xFF093C82)
val HcDarkArabicBlue = Color(0xFF8ECAFF)
val HcLightArabicBlue = Color(0xFF062A60)

val CAUTION_YELLOW = Color(0xFFFFE9A0)
val LIGHT_YELLOW = CAUTION_YELLOW
val LightYellowTextOnHighlight = Color(0xFF0B0B0C)

val CORRECT_GREEN = Color(0xFF3DD68C)
val CorrectGreen = CORRECT_GREEN
val LightCorrectGreen = Color(0xFF055231)

val ERROR_RED = Color(0xFFE5484D)
val WrongRed = ERROR_RED
val LightWrongRed = Color(0xFF8A111C)

// 7 Vivid Medium Flat Solid Section Colors (50% <= HSL L <= 62%, HSL S >= 70%, >= 4.5:1 on #151517 and #0B0B0C)
val SectionOrange = Color(0xFFF2862E)   // H=27°,  L=56.5%, S=88.3%
val SectionLime = Color(0xFF9DDF2A)     // H=82°,  L=52.0%, S=73.9%
val SectionTeal = Color(0xFF19E6CE)     // H=173°, L=50.0%, S=80.4%
val SectionIndigo = Color(0xFF587EE4)   // H=224°, L=62.0%, S=72.2%
val SectionViolet = Color(0xFFAC5AE2)   // H=276°, L=62.0%, S=70.1%
val SectionMagenta = Color(0xFFD946EF)  // H=292°, L=60.6%, S=84.1%
val SectionPink = Color(0xFFEC4899)     // H=330°, L=60.4%, S=81.2%

val SectionAccentColors: List<Color> = listOf(
    SectionOrange,
    SectionLime,
    SectionTeal,
    SectionIndigo,
    SectionViolet,
    SectionMagenta,
    SectionPink
)

// Near-black Flat Dark Palette
val DarkCanvas = Color(0xFF0B0B0C)
val DarkSurface = Color(0xFF151517)
val DarkSurfaceElevated = Color(0xFF1C1C1F)
val DarkOutline = Color(0xFF2C2C32)
val DarkTextPrimary = Color(0xFFF5F5F7)
val DarkTextMuted = Color(0xFFB8BBC4)

val DarkRedAccent = ERROR_RED
val DarkBlueLink = ARABIC_BLUE

// Flat Light Palette
val LightCanvas = Color(0xFFF3F5F8)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFE7EBF2)
val LightOutline = Color(0xFF8A94A6)
val LightTextPrimary = Color(0xFF131722)
val LightTextMuted = Color(0xFF2C3342)

val LightRedAccent = LightWrongRed
val LightBlueLink = LightArabicBlue

val LightSectionOrange = Color(0xFF9E4400)
val LightSectionLime = Color(0xFF3E6100)
val LightSectionTeal = Color(0xFF005A50)
val LightSectionIndigo = Color(0xFF1F3FA8)
val LightSectionViolet = Color(0xFF5D1A94)
val LightSectionMagenta = Color(0xFF870B99)
val LightSectionPink = Color(0xFF991158)

val LightSectionAccentColors: List<Color> = listOf(
    LightSectionOrange,
    LightSectionLime,
    LightSectionTeal,
    LightSectionIndigo,
    LightSectionViolet,
    LightSectionMagenta,
    LightSectionPink
)

// High Contrast Dark Palette
val HcDarkCanvas = Color(0xFF000000)
val HcDarkSurface = Color(0xFF09090B)
val HcDarkSurfaceElevated = Color(0xFF111115)
val HcDarkOutline = Color(0xFFFFFFFF)
val HcDarkTextPrimary = Color(0xFFFFFFFF)
val HcDarkTextMuted = Color(0xFFE5E5EC)

// High Contrast Light Palette
val HcLightCanvas = Color(0xFFFFFFFF)
val HcLightSurface = Color(0xFFFFFFFF)
val HcLightSurfaceElevated = Color(0xFFF3F4F8)
val HcLightOutline = Color(0xFF000000)
val HcLightTextPrimary = Color(0xFF000000)
val HcLightTextMuted = Color(0xFF1B1E26)

// Shared utility tokens for Compose UI outside theme package
val OnAccentDarkText = DarkCanvas
val OnAccentLightText = Color.White
val VectorMaskColor = Color.Black

enum class SectionKind {
    MEANINGS,
    VERB_FORMS,
    SYNONYMS,
    ANTONYMS,
    PHRASAL_VERBS,
    IDIOMS,
    COLLOCATIONS,
    CONFUSABLES,
    WORD_FAMILY,
    EXAMPLES
}

@Immutable
data class SectionAccentStyle(
    val accent: Color,
    val container: Color
)

@Immutable
data class SectionAccentPalette(
    val meanings: SectionAccentStyle,
    val verbForms: SectionAccentStyle,
    val synonyms: SectionAccentStyle,
    val antonyms: SectionAccentStyle,
    val phrasalVerbs: SectionAccentStyle,
    val idioms: SectionAccentStyle,
    val collocations: SectionAccentStyle,
    val confusables: SectionAccentStyle,
    val wordFamily: SectionAccentStyle,
    val examples: SectionAccentStyle
) {
    fun styleFor(kind: SectionKind): SectionAccentStyle = when (kind) {
        SectionKind.MEANINGS -> meanings
        SectionKind.VERB_FORMS -> verbForms
        SectionKind.SYNONYMS -> synonyms
        SectionKind.ANTONYMS -> antonyms
        SectionKind.PHRASAL_VERBS -> phrasalVerbs
        SectionKind.IDIOMS -> idioms
        SectionKind.COLLOCATIONS -> collocations
        SectionKind.CONFUSABLES -> confusables
        SectionKind.WORD_FAMILY -> wordFamily
        SectionKind.EXAMPLES -> examples
    }

    fun allAccentColors(): List<Pair<SectionKind, Color>> = listOf(
        SectionKind.MEANINGS to meanings.accent,
        SectionKind.VERB_FORMS to verbForms.accent,
        SectionKind.SYNONYMS to synonyms.accent,
        SectionKind.ANTONYMS to antonyms.accent,
        SectionKind.PHRASAL_VERBS to phrasalVerbs.accent,
        SectionKind.IDIOMS to idioms.accent,
        SectionKind.COLLOCATIONS to collocations.accent,
        SectionKind.CONFUSABLES to confusables.accent,
        SectionKind.WORD_FAMILY to wordFamily.accent,
        SectionKind.EXAMPLES to examples.accent
    )

    fun primarySevenAccents(): List<Pair<SectionKind, Color>> = listOf(
        SectionKind.MEANINGS to meanings.accent,
        SectionKind.VERB_FORMS to verbForms.accent,
        SectionKind.SYNONYMS to synonyms.accent,
        SectionKind.ANTONYMS to antonyms.accent,
        SectionKind.PHRASAL_VERBS to phrasalVerbs.accent,
        SectionKind.IDIOMS to idioms.accent,
        SectionKind.COLLOCATIONS to collocations.accent
    )
}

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
    val onSectionAccent: Color,
    val sectionAccentList: List<Color>,
    val divider: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val borderWidth: Dp,
    val isHighContrast: Boolean,
    val sections: SectionAccentPalette
) {
    fun accentAt(index: Int): Color {
        val list = sectionAccentList.ifEmpty { SectionAccentColors }
        return list[((index % list.size) + list.size) % list.size]
    }

    fun categoryColorFor(category: String): Color {
        val norm = category.trim().lowercase()
        if (norm.isEmpty()) return sections.meanings.accent
        val knownIndex = KNOWN_GRAMMAR_CATEGORIES.indexOfFirst { norm.contains(it) }
        if (knownIndex >= 0) return accentAt(knownIndex)
        val hash = abs(norm.hashCode())
        return accentAt(hash)
    }

    private companion object {
        val KNOWN_GRAMMAR_CATEGORIES = listOf(
            "tense",
            "conditional",
            "passive",
            "modal",
            "reported",
            "relative",
            "clause",
            "preposition",
            "article",
            "gerund",
            "infinitive",
            "conjunction",
            "pronoun",
            "adjective",
            "adverb",
            "noun",
            "verb",
            "question",
            "negation",
            "comparison",
            "inversion",
            "subjunctive",
            "punctuation",
            "phrasal"
        )
    }
}

// Flat solid palettes: cards always stay neutral (surface / surfaceVariant) — ZERO secondary hue-tinted fills
val DarkSectionPalette = SectionAccentPalette(
    meanings = SectionAccentStyle(accent = SectionTeal, container = DarkSurface),
    verbForms = SectionAccentStyle(accent = SectionLime, container = DarkSurface),
    synonyms = SectionAccentStyle(accent = SectionViolet, container = DarkSurface),
    antonyms = SectionAccentStyle(accent = SectionPink, container = DarkSurface),
    phrasalVerbs = SectionAccentStyle(accent = SectionOrange, container = DarkSurface),
    idioms = SectionAccentStyle(accent = SectionMagenta, container = DarkSurface),
    collocations = SectionAccentStyle(accent = SectionIndigo, container = DarkSurface),
    confusables = SectionAccentStyle(accent = SectionTeal, container = DarkSurface),
    wordFamily = SectionAccentStyle(accent = SectionLime, container = DarkSurface),
    examples = SectionAccentStyle(accent = SectionOrange, container = DarkSurface)
)

val LightSectionPalette = SectionAccentPalette(
    meanings = SectionAccentStyle(accent = LightSectionTeal, container = LightSurface),
    verbForms = SectionAccentStyle(accent = LightSectionLime, container = LightSurface),
    synonyms = SectionAccentStyle(accent = LightSectionViolet, container = LightSurface),
    antonyms = SectionAccentStyle(accent = LightSectionPink, container = LightSurface),
    phrasalVerbs = SectionAccentStyle(accent = LightSectionOrange, container = LightSurface),
    idioms = SectionAccentStyle(accent = LightSectionMagenta, container = LightSurface),
    collocations = SectionAccentStyle(accent = LightSectionIndigo, container = LightSurface),
    confusables = SectionAccentStyle(accent = LightSectionTeal, container = LightSurface),
    wordFamily = SectionAccentStyle(accent = LightSectionLime, container = LightSurface),
    examples = SectionAccentStyle(accent = LightSectionOrange, container = LightSurface)
)

val HighContrastDarkSectionPalette = SectionAccentPalette(
    meanings = SectionAccentStyle(accent = Color(0xFF4CF5E0), container = HcDarkSurface),
    verbForms = SectionAccentStyle(accent = Color(0xFFB8F54C), container = HcDarkSurface),
    synonyms = SectionAccentStyle(accent = Color(0xFFD99CFF), container = HcDarkSurface),
    antonyms = SectionAccentStyle(accent = Color(0xFFFF85C2), container = HcDarkSurface),
    phrasalVerbs = SectionAccentStyle(accent = Color(0xFFFFA95C), container = HcDarkSurface),
    idioms = SectionAccentStyle(accent = Color(0xFFF08CFF), container = HcDarkSurface),
    collocations = SectionAccentStyle(accent = Color(0xFF8FB0FF), container = HcDarkSurface),
    confusables = SectionAccentStyle(accent = Color(0xFF4CF5E0), container = HcDarkSurface),
    wordFamily = SectionAccentStyle(accent = Color(0xFFB8F54C), container = HcDarkSurface),
    examples = SectionAccentStyle(accent = Color(0xFFFFA95C), container = HcDarkSurface)
)

val HighContrastLightSectionPalette = SectionAccentPalette(
    meanings = SectionAccentStyle(accent = Color(0xFF003B34), container = HcLightSurface),
    verbForms = SectionAccentStyle(accent = Color(0xFF284000), container = HcLightSurface),
    synonyms = SectionAccentStyle(accent = Color(0xFF3E0E66), container = HcLightSurface),
    antonyms = SectionAccentStyle(accent = Color(0xFF6B083B), container = HcLightSurface),
    phrasalVerbs = SectionAccentStyle(accent = Color(0xFF6B2D00), container = HcLightSurface),
    idioms = SectionAccentStyle(accent = Color(0xFF5D046B), container = HcLightSurface),
    collocations = SectionAccentStyle(accent = Color(0xFF102875), container = HcLightSurface),
    confusables = SectionAccentStyle(accent = Color(0xFF003B34), container = HcLightSurface),
    wordFamily = SectionAccentStyle(accent = Color(0xFF284000), container = HcLightSurface),
    examples = SectionAccentStyle(accent = Color(0xFF6B2D00), container = HcLightSurface)
)

val DarkSemanticColors = SemanticColors(
    arabicText = ARABIC_BLUE,
    definitionTranslation = ARABIC_BLUE,
    wordSubline = ARABIC_BLUE,
    exampleTranslation = ARABIC_BLUE,
    cautionHighlight = CAUTION_YELLOW,
    cautionTextOnHighlight = LightYellowTextOnHighlight,
    correctGreen = CORRECT_GREEN,
    correctGreenContainer = DarkSurfaceElevated,
    wrongRed = ERROR_RED,
    wrongRedContainer = DarkSurfaceElevated,
    formulaPurple = SectionViolet,
    formulaPurpleContainer = DarkSurfaceElevated,
    tipTeal = SectionTeal,
    tipTealContainer = DarkSurfaceElevated,
    onSectionAccent = OnAccentDarkText,
    sectionAccentList = SectionAccentColors,
    divider = DarkOutline,
    cardSurface = DarkSurface,
    elevatedSurface = DarkSurfaceElevated,
    borderWidth = 1.dp,
    isHighContrast = false,
    sections = DarkSectionPalette
)

val LightSemanticColors = SemanticColors(
    arabicText = LightArabicBlue,
    definitionTranslation = LightArabicBlue,
    wordSubline = LightArabicBlue,
    exampleTranslation = LightArabicBlue,
    cautionHighlight = CAUTION_YELLOW,
    cautionTextOnHighlight = LightYellowTextOnHighlight,
    correctGreen = LightCorrectGreen,
    correctGreenContainer = LightSurfaceElevated,
    wrongRed = LightWrongRed,
    wrongRedContainer = LightSurfaceElevated,
    formulaPurple = LightSectionViolet,
    formulaPurpleContainer = LightSurfaceElevated,
    tipTeal = LightSectionTeal,
    tipTealContainer = LightSurfaceElevated,
    onSectionAccent = Color.White,
    sectionAccentList = LightSectionAccentColors,
    divider = LightOutline,
    cardSurface = LightSurface,
    elevatedSurface = LightSurfaceElevated,
    borderWidth = 1.dp,
    isHighContrast = false,
    sections = LightSectionPalette
)

val HighContrastDarkSemanticColors = SemanticColors(
    arabicText = HcDarkArabicBlue,
    definitionTranslation = HcDarkArabicBlue,
    wordSubline = HcDarkArabicBlue,
    exampleTranslation = HcDarkArabicBlue,
    cautionHighlight = CAUTION_YELLOW,
    cautionTextOnHighlight = LightYellowTextOnHighlight,
    correctGreen = Color(0xFF6CF2AE),
    correctGreenContainer = HcDarkSurfaceElevated,
    wrongRed = Color(0xFFFF7A7E),
    wrongRedContainer = HcDarkSurfaceElevated,
    formulaPurple = HighContrastDarkSectionPalette.synonyms.accent,
    formulaPurpleContainer = HcDarkSurfaceElevated,
    tipTeal = HighContrastDarkSectionPalette.meanings.accent,
    tipTealContainer = HcDarkSurfaceElevated,
    onSectionAccent = HcDarkCanvas,
    sectionAccentList = listOf(
        HighContrastDarkSectionPalette.phrasalVerbs.accent,
        HighContrastDarkSectionPalette.verbForms.accent,
        HighContrastDarkSectionPalette.meanings.accent,
        HighContrastDarkSectionPalette.collocations.accent,
        HighContrastDarkSectionPalette.synonyms.accent,
        HighContrastDarkSectionPalette.idioms.accent,
        HighContrastDarkSectionPalette.antonyms.accent
    ),
    divider = HcDarkOutline,
    cardSurface = HcDarkSurface,
    elevatedSurface = HcDarkSurfaceElevated,
    borderWidth = 2.dp,
    isHighContrast = true,
    sections = HighContrastDarkSectionPalette
)

val HighContrastLightSemanticColors = SemanticColors(
    arabicText = HcLightArabicBlue,
    definitionTranslation = HcLightArabicBlue,
    wordSubline = HcLightArabicBlue,
    exampleTranslation = HcLightArabicBlue,
    cautionHighlight = CAUTION_YELLOW,
    cautionTextOnHighlight = LightYellowTextOnHighlight,
    correctGreen = Color(0xFF033B22),
    correctGreenContainer = HcLightSurfaceElevated,
    wrongRed = Color(0xFF6B0910),
    wrongRedContainer = HcLightSurfaceElevated,
    formulaPurple = HighContrastLightSectionPalette.synonyms.accent,
    formulaPurpleContainer = HcLightSurfaceElevated,
    tipTeal = HighContrastLightSectionPalette.meanings.accent,
    tipTealContainer = HcLightSurfaceElevated,
    onSectionAccent = Color.White,
    sectionAccentList = listOf(
        HighContrastLightSectionPalette.phrasalVerbs.accent,
        HighContrastLightSectionPalette.verbForms.accent,
        HighContrastLightSectionPalette.meanings.accent,
        HighContrastLightSectionPalette.collocations.accent,
        HighContrastLightSectionPalette.synonyms.accent,
        HighContrastLightSectionPalette.idioms.accent,
        HighContrastLightSectionPalette.antonyms.accent
    ),
    divider = HcLightOutline,
    cardSurface = HcLightSurface,
    elevatedSurface = HcLightSurfaceElevated,
    borderWidth = 2.dp,
    isHighContrast = true,
    sections = HighContrastLightSectionPalette
)

object ContrastMath {
    private fun linearize(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    fun relativeLuminance(color: Color): Double =
        0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    fun hslLightness(color: Color): Double {
        val r = color.red.toDouble()
        val g = color.green.toDouble()
        val b = color.blue.toDouble()
        return (max(r, max(g, b)) + min(r, min(g, b))) / 2.0
    }

    fun hslSaturation(color: Color): Double {
        val r = color.red.toDouble()
        val g = color.green.toDouble()
        val b = color.blue.toDouble()
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        if (d == 0.0) return 0.0
        val l = (mx + mn) / 2.0
        return if (l > 0.5) d / (2.0 - mx - mn) else d / (mx + mn)
    }
}

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }
