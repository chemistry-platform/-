package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R

val MerriweatherFontFamily = FontFamily(
    Font(R.font.merriweather, FontWeight.Normal),
    Font(R.font.merriweather, FontWeight.Medium),
    Font(R.font.merriweather, FontWeight.SemiBold),
    Font(R.font.merriweather, FontWeight.Bold)
)

val SourceSerif4FontFamily = FontFamily(
    Font(R.font.source_serif_4, FontWeight.Normal),
    Font(R.font.source_serif_4, FontWeight.Medium),
    Font(R.font.source_serif_4, FontWeight.SemiBold),
    Font(R.font.source_serif_4, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val NunitoFontFamily = FontFamily(
    Font(R.font.nunito, FontWeight.Normal),
    Font(R.font.nunito, FontWeight.Medium),
    Font(R.font.nunito, FontWeight.SemiBold),
    Font(R.font.nunito, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val NotoNaskhArabicFontFamily = FontFamily(
    Font(R.font.noto_naskh_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_naskh_arabic_regular, FontWeight.Medium),
    Font(R.font.noto_naskh_arabic_bold, FontWeight.SemiBold),
    Font(R.font.noto_naskh_arabic_bold, FontWeight.Bold)
)

private val ArabicPlatformStyle = PlatformTextStyle(includeFontPadding = true)

fun arabicTextStyle(
    fontSize: TextUnit = 21.sp,
    lineHeight: TextUnit = 36.sp,
    fontWeight: FontWeight = FontWeight.Normal
): TextStyle = TextStyle(
    fontFamily = NotoNaskhArabicFontFamily,
    fontWeight = fontWeight,
    fontSize = fontSize,
    lineHeight = lineHeight,
    letterSpacing = 0.sp,
    platformStyle = ArabicPlatformStyle
)

/** Headwords and main translation of a searched word or sentence. */
val ArabicHeadingStyle = arabicTextStyle(
    fontSize = 28.sp,
    lineHeight = 46.sp,
    fontWeight = FontWeight.Bold
)

/** Arabic section titles & greetings. */
val ArabicSectionTitleStyle = arabicTextStyle(
    fontSize = 22.sp,
    lineHeight = 36.sp,
    fontWeight = FontWeight.Bold
)

/** Arabic meanings, translations, examples, and Arabic text/search fields (>= 18.sp). */
val ArabicBodyStyle = arabicTextStyle(
    fontSize = 21.sp,
    lineHeight = 36.sp,
    fontWeight = FontWeight.Normal
)

/** Arabic sublines under English titles, labels, and badges (>= 18.sp). */
val ArabicSublineStyle = arabicTextStyle(
    fontSize = 18.sp,
    lineHeight = 30.sp,
    fontWeight = FontWeight.Normal
)

/** Minimum size for Arabic buttons and action pills. */
val ArabicButtonStyle = arabicTextStyle(
    fontSize = 18.sp,
    lineHeight = 28.sp,
    fontWeight = FontWeight.SemiBold
)

/** Phonetic IPA / code tokens in JetBrains Mono. */
val PhoneticMonoStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 16.sp,
    lineHeight = 22.sp
)

/** Tag & chip pill typography in friendly Nunito. */
val PillChipStyle = TextStyle(
    fontFamily = NunitoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 18.sp
)

fun containsArabicScript(text: String): Boolean {
    for (ch in text) {
        if (ch in '\u0600'..'\u06FF' ||
            ch in '\u0750'..'\u077F' ||
            ch in '\u08A0'..'\u08FF' ||
            ch in '\uFB50'..'\uFDFF' ||
            ch in '\uFE70'..'\uFEFF'
        ) {
            return true
        }
    }
    return false
}

fun adaptiveTextStyle(
    text: String,
    englishStyle: TextStyle,
    arabicStyle: TextStyle = ArabicBodyStyle
): TextStyle = if (containsArabicScript(text)) arabicStyle else englishStyle

fun adaptiveInputTextStyle(
    text: String,
    color: Color,
    englishStyle: TextStyle,
    arabicStyle: TextStyle = ArabicBodyStyle
): TextStyle = (if (containsArabicScript(text)) arabicStyle else englishStyle).copy(color = color)

// Minimum 16.sp English body typography; editorial Merriweather & Source Serif 4 paired with crisp Inter & Nunito.
val AlMakhzanjiTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = MerriweatherFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 42.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = MerriweatherFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 26.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    labelLarge = TextStyle(
        fontFamily = NunitoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NunitoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontFamily = NunitoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 16.sp
    )
)
