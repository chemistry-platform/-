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
val LightArabicBlue = Color(0xFF1F5FBF)
val HcDarkArabicBlue = Color(0xFF8ECAFF)
val HcLightArabicBlue = Color(0xFF062A60)

// Dedicated flat Example Arabic colors (distinct hue ~115° from ARABIC_BLUE, green/red/yellow, and all 7 section accents; >= 4.5:1 on canvas/surface/surfaceVariant)
val EXAMPLE_AR = Color(0xFFA8E6A3)
val LightExampleAr = Color(0xFF3F2373)
val HcDarkExampleAr = Color(0xFFBEF5B8)
val HcLightExampleAr = Color(0xFF2B1259)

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

// Crisp Flat Neutral Light Palette (Item 11: #F6F7F9 page, #FFFFFF cards/boxes, #D5D9E2 card border, #C3C8D4 button border)
val LightCanvas = Color(0xFFF6F7F9)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightOutline = Color(0xFFD5D9E2)
val LightButtonBorder = Color(0xFFC3C8D4)
val LightTextPrimary = Color(0xFF111318)
val LightTextMuted = Color(0xFF565C6B)

val LightRedAccent = LightWrongRed
val LightBlueLink = LightArabicBlue

// Darker variants of the 7 section hues (all >= 4.5:1 on white, non-green for verb forms/lime slot)
val LightSectionOrange = Color(0xFFA34F0A)  // H=27°,  L=34%
val LightSectionLime = Color(0xFF7A4B00)    // Warm amber-olive alternative (non-green, CR > 6.5:1)
val LightSectionTeal = Color(0xFF0B5366)    // Deep blue-teal (non-green, CR > 8:1)
val LightSectionIndigo = Color(0xFF1B40A7)  // H=224°, L=38%
val LightSectionViolet = Color(0xFF6E1DA5)  // H=276°, L=38%
val LightSectionMagenta = Color(0xFF900EA4) // H=292°, L=35%
val LightSectionPink = Color(0xFFAB125E)    // H=330°, L=37%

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
    verbForms = SectionAccentStyle(accent = Color(0xFF5C3400), container = HcLightSurface),
    synonyms = SectionAccentStyle(accent = Color(0xFF3E0E66), container = HcLightSurface),
    antonyms = SectionAccentStyle(accent = Color(0xFF6B083B), container = HcLightSurface),
    phrasalVerbs = SectionAccentStyle(accent = Color(0xFF6B2D00), container = HcLightSurface),
    idioms = SectionAccentStyle(accent = Color(0xFF5D046B), container = HcLightSurface),
    collocations = SectionAccentStyle(accent = Color(0xFF102875), container = HcLightSurface),
    confusables = SectionAccentStyle(accent = Color(0xFF003B34), container = HcLightSurface),
    wordFamily = SectionAccentStyle(accent = Color(0xFF5C3400), container = HcLightSurface),
    examples = SectionAccentStyle(accent = Color(0xFF6B2D00), container = HcLightSurface)
)

val DarkSemanticColors = SemanticColors(
    arabicText = ARABIC_BLUE,
    definitionTranslation = ARABIC_BLUE,
    wordSubline = ARABIC_BLUE,
    exampleTranslation = EXAMPLE_AR,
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
    exampleTranslation = LightExampleAr,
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
    exampleTranslation = HcDarkExampleAr,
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
    exampleTranslation = HcLightExampleAr,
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

    fun isHardToRead(foreground: Color, background: Color): Boolean =
        contrastRatio(foreground, background) < 4.5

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

    fun hslHue(color: Color): Double {
        val r = color.red.toDouble()
        val g = color.green.toDouble()
        val b = color.blue.toDouble()
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        if (d == 0.0) return 0.0
        val h = when (mx) {
            r -> ((g - b) / d) + (if (g < b) 6.0 else 0.0)
            g -> ((b - r) / d) + 2.0
            else -> ((r - g) / d) + 4.0
        }
        return (h * 60.0).coerceIn(0.0, 360.0)
    }

    fun colorToHsl(color: Color): Triple<Float, Float, Float> = Triple(
        hslHue(color).toFloat(),
        hslSaturation(color).toFloat().coerceIn(0f, 1f),
        hslLightness(color).toFloat().coerceIn(0f, 1f)
    )

    fun hslToColor(hueDeg: Float, saturation: Float, lightness: Float): Color {
        val h = ((hueDeg % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    fun colorToArgbInt(color: Color): Int {
        val r = (color.red * 255f + 0.5f).toInt().coerceIn(0, 255)
        val g = (color.green * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b = (color.blue * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun colorFromArgbInt(argb: Int): Color = Color(argb or (0xFF shl 24))

    fun toHexString(color: Color): String {
        val argb = colorToArgbInt(color)
        return String.format("#%06X", argb and 0xFFFFFF)
    }

    fun parseHexColor(raw: String): Color? {
        val clean = raw.trim().removePrefix("#")
        if (clean.length != 6 && clean.length != 8) return null
        val parsed = clean.toLongOrNull(16) ?: return null
        val rgb = (parsed and 0xFFFFFFL).toInt()
        return Color(rgb or (0xFF shl 24))
    }

    fun readableForegroundOn(background: Color): Color =
        if (contrastRatio(OnAccentDarkText, background) >= contrastRatio(OnAccentLightText, background)) {
            OnAccentDarkText
        } else {
            OnAccentLightText
        }
}

enum class ColorRole(
    val key: String,
    val labelEn: String,
    val labelAr: String,
    val isSectionRole: Boolean
) {
    MEANINGS("meanings", "Meanings", "المعاني", true),
    VERB_FORMS("verb_forms", "Verb forms", "تصريفات الأفعال", true),
    SYNONYMS("synonyms", "Synonyms", "المترادفات", true),
    ANTONYMS("antonyms", "Antonyms", "المتضادات", true),
    PHRASAL_VERBS("phrasal_verbs", "Phrasal verbs", "الأفعال المركبة", true),
    IDIOMS("idioms", "Idioms", "التعبيرات الاصطلاحية", true),
    COLLOCATIONS("collocations", "Collocations", "المتلازمات اللفظية", true),
    ENGLISH_TEXT("english_text", "English text", "النص الإنجليزي", false),
    SECONDARY_TEXT("secondary_text", "Secondary text", "النص الثانوي", false),
    ARABIC_BLUE("arabic_blue", "Arabic blue", "الأزرق العربي", false),
    EXAMPLE_AR("example_ar", "Example Arabic", "عربي الأمثلة", false),
    ERROR_RED("error_red", "Error red", "أحمر الخطأ", false),
    CORRECT_GREEN("correct_green", "Correct green", "أخضر الصواب", false),
    CAUTION_YELLOW("caution_yellow", "Caution yellow", "أصفر التنبيه", false),
    BACKGROUND("background", "Background", "الخلفية", false),
    CARD_SURFACE("card_surface", "Card", "البطاقة", false);

    companion object {
        fun fromKey(key: String?): ColorRole? = entries.firstOrNull { it.key == key }
    }
}

val PRESET_FLAT_COLORS_24: List<Color> = listOf(
    Color(0xFFF2862E), // Vivid Orange
    Color(0xFF9DDF2A), // Vivid Lime
    Color(0xFF19E6CE), // Vivid Teal
    Color(0xFF587EE4), // Vivid Indigo
    Color(0xFFAC5AE2), // Vivid Violet
    Color(0xFFD946EF), // Vivid Magenta
    Color(0xFFEC4899), // Vivid Pink
    Color(0xFF6CB4FF), // Arabic Blue
    Color(0xFF3DD68C), // Correct Green
    Color(0xFFE5484D), // Error Red
    Color(0xFFFFE9A0), // Caution Yellow
    Color(0xFFF59E0B), // Amber Gold
    Color(0xFF38BDF8), // Sky Cyan
    Color(0xFF818CF8), // Periwinkle
    Color(0xFFFB7185), // Coral Rose
    Color(0xFF2DD4BF), // Seafoam
    Color(0xFFA3E635), // Chartreuse
    Color(0xFFFACC15), // Sunflower
    Color(0xFF093C82), // Deep Royal Blue
    Color(0xFF005A50), // Deep Teal
    Color(0xFF5D1A94), // Deep Violet
    Color(0xFF9E4400), // Deep Burnt Orange
    Color(0xFF0B0B0C), // Flat Near Black
    Color(0xFFFFFFFF)  // Pure Flat White
)

fun baseSemanticPalette(useDark: Boolean, highContrast: Boolean): SemanticColors = when {
    useDark && highContrast -> HighContrastDarkSemanticColors
    !useDark && highContrast -> HighContrastLightSemanticColors
    useDark -> DarkSemanticColors
    else -> LightSemanticColors
}

fun defaultColorForRole(role: ColorRole, useDark: Boolean, highContrast: Boolean): Color {
    val sem = baseSemanticPalette(useDark, highContrast)
    return when (role) {
        ColorRole.MEANINGS -> sem.sections.meanings.accent
        ColorRole.VERB_FORMS -> sem.sections.verbForms.accent
        ColorRole.SYNONYMS -> sem.sections.synonyms.accent
        ColorRole.ANTONYMS -> sem.sections.antonyms.accent
        ColorRole.PHRASAL_VERBS -> sem.sections.phrasalVerbs.accent
        ColorRole.IDIOMS -> sem.sections.idioms.accent
        ColorRole.COLLOCATIONS -> sem.sections.collocations.accent
        ColorRole.ENGLISH_TEXT -> when {
            useDark && highContrast -> HcDarkTextPrimary
            !useDark && highContrast -> HcLightTextPrimary
            useDark -> DarkTextPrimary
            else -> LightTextPrimary
        }
        ColorRole.SECONDARY_TEXT -> when {
            useDark && highContrast -> HcDarkTextMuted
            !useDark && highContrast -> HcLightTextMuted
            useDark -> DarkTextMuted
            else -> LightTextMuted
        }
        ColorRole.ARABIC_BLUE -> sem.arabicText
        ColorRole.EXAMPLE_AR -> sem.exampleTranslation
        ColorRole.ERROR_RED -> sem.wrongRed
        ColorRole.CORRECT_GREEN -> sem.correctGreen
        ColorRole.CAUTION_YELLOW -> sem.cautionHighlight
        ColorRole.BACKGROUND -> when {
            useDark && highContrast -> HcDarkCanvas
            !useDark && highContrast -> HcLightCanvas
            useDark -> DarkCanvas
            else -> LightCanvas
        }
        ColorRole.CARD_SURFACE -> sem.cardSurface
    }
}

fun SemanticColors.withRoleOverrides(overrides: Map<ColorRole, Int>): SemanticColors {
    if (overrides.isEmpty()) return this
    fun resolved(role: ColorRole, fallback: Color): Color =
        overrides[role]?.let { ContrastMath.colorFromArgbInt(it) } ?: fallback

    val cardColor = resolved(ColorRole.CARD_SURFACE, cardSurface)
    val meaningAccent = resolved(ColorRole.MEANINGS, sections.meanings.accent)
    val verbAccent = resolved(ColorRole.VERB_FORMS, sections.verbForms.accent)
    val synAccent = resolved(ColorRole.SYNONYMS, sections.synonyms.accent)
    val antAccent = resolved(ColorRole.ANTONYMS, sections.antonyms.accent)
    val phrasalAccent = resolved(ColorRole.PHRASAL_VERBS, sections.phrasalVerbs.accent)
    val idiomAccent = resolved(ColorRole.IDIOMS, sections.idioms.accent)
    val colAccent = resolved(ColorRole.COLLOCATIONS, sections.collocations.accent)
    val arBlue = resolved(ColorRole.ARABIC_BLUE, arabicText)
    val exAr = resolved(ColorRole.EXAMPLE_AR, exampleTranslation)
    val errRed = resolved(ColorRole.ERROR_RED, wrongRed)
    val okGreen = resolved(ColorRole.CORRECT_GREEN, correctGreen)
    val cautYellow = resolved(ColorRole.CAUTION_YELLOW, cautionHighlight)

    return copy(
        arabicText = arBlue,
        definitionTranslation = arBlue,
        wordSubline = arBlue,
        exampleTranslation = exAr,
        cautionHighlight = cautYellow,
        cautionTextOnHighlight = ContrastMath.readableForegroundOn(cautYellow),
        correctGreen = okGreen,
        wrongRed = errRed,
        formulaPurple = synAccent,
        tipTeal = meaningAccent,
        cardSurface = cardColor,
        sectionAccentList = listOf(
            phrasalAccent,
            verbAccent,
            meaningAccent,
            colAccent,
            synAccent,
            idiomAccent,
            antAccent
        ),
        sections = sections.copy(
            meanings = SectionAccentStyle(accent = meaningAccent, container = cardColor),
            verbForms = SectionAccentStyle(accent = verbAccent, container = cardColor),
            synonyms = SectionAccentStyle(accent = synAccent, container = cardColor),
            antonyms = SectionAccentStyle(accent = antAccent, container = cardColor),
            phrasalVerbs = SectionAccentStyle(accent = phrasalAccent, container = cardColor),
            idioms = SectionAccentStyle(accent = idiomAccent, container = cardColor),
            collocations = SectionAccentStyle(accent = colAccent, container = cardColor),
            confusables = SectionAccentStyle(accent = meaningAccent, container = cardColor),
            wordFamily = SectionAccentStyle(accent = verbAccent, container = cardColor),
            examples = SectionAccentStyle(accent = phrasalAccent, container = cardColor)
        )
    )
}

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }
