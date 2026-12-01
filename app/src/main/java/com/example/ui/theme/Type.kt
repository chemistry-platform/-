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

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val SourceSerif4FontFamily = FontFamily(
    Font(R.font.source_serif_4, FontWeight.Normal),
    Font(R.font.source_serif_4, FontWeight.Medium),
    Font(R.font.source_serif_4, FontWeight.SemiBold),
    Font(R.font.source_serif_4, FontWeight.Bold)
)

val NotoNaskhArabicFontFamily = FontFamily(
    Font(R.font.noto_naskh_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_naskh_arabic_regular, FontWeight.Medium),
    Font(R.font.noto_naskh_arabic_bold, FontWeight.SemiBold),
    Font(R.font.noto_naskh_arabic_bold, FontWeight.Bold)
)

private val ArabicPlatformStyle = PlatformTextStyle(includeFontPadding = true)

fun arabicTextStyle(
    fontSize: TextUnit = 22.sp,
    lineHeight: TextUnit = 38.sp,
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
    lineHeight = 48.sp,
    fontWeight = FontWeight.Bold
)

/** Arabic meanings, translations, examples, and Arabic text/search fields. */
val ArabicBodyStyle = arabicTextStyle(
    fontSize = 22.sp,
    lineHeight = 38.sp,
    fontWeight = FontWeight.Normal
)

/** Arabic sublines under English titles, labels, and badges. */
val ArabicSublineStyle = arabicTextStyle(
    fontSize = 18.sp,
    lineHeight = 31.sp,
    fontWeight = FontWeight.Normal
)

/** Minimum size for Arabic buttons and action pills. */
val ArabicButtonStyle = arabicTextStyle(
    fontSize = 16.sp,
    lineHeight = 28.sp,
    fontWeight = FontWeight.SemiBold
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

// Editorial serif display/headlines paired with crisp Inter body/labels and Noto Naskh Arabic support.
// Colors are omitted so MaterialTheme.colorScheme / LocalContentColor apply dynamically in Light & Dark modes.
val AlMakhzanjiTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 40.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    titleLarge = TextStyle(
        fontFamily = SourceSerif4FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
)
