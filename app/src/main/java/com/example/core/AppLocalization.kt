package com.example.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    ARABIC("ar");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

@Composable
fun tr(en: String, ar: String): String {
    return if (LocalAppLanguage.current == AppLanguage.ARABIC) ar else en
}

fun tr(language: AppLanguage, en: String, ar: String): String {
    return if (language == AppLanguage.ARABIC) ar else en
}

object LocalizedLabels {

    fun usageLabel(rawLabel: String, language: AppLanguage): String {
        val trimmed = rawLabel.trim()
        if (language == AppLanguage.ARABIC) {
            return when (trimmed.lowercase(Locale.US)) {
                "all" -> "الكل"
                "formal" -> "رسمي"
                "informal" -> "غير رسمي"
                "us" -> "أمريكي"
                "uk" -> "بريطاني"
                "us spelling" -> "إملاء أمريكي"
                "uk spelling" -> "إملاء بريطاني"
                "figurative" -> "مجازي"
                "idiomatic" -> "اصطلاحي"
                "technical" -> "فني"
                "computing" -> "حوسبة"
                "business", "finance", "business & finance" -> "أعمال ومالية"
                "law" -> "قانون"
                "medicine" -> "طب"
                "sports" -> "رياضة"
                "grammar" -> "نحو ولغة"
                "mathematics" -> "رياضيات"
                "nautical" -> "بحري"
                "archaic" -> "قديم"
                "rare" -> "نادر"
                "offensive" -> "مسيء"
                "vulgar" -> "بذيء"
                "derogatory" -> "ازدرائي"
                "profane" -> "نابي"
                "transitive" -> "متعدٍّ"
                "intransitive" -> "لازم"
                "slang" -> "عامية"
                "egyptian" -> "مصري"
                "levantine" -> "شامي"
                "gulf" -> "خليجي"
                "colloquial" -> "عامي"
                "literary" -> "أدبي"
                "zoology" -> "علم الحيوان"
                "botany" -> "علم النبات"
                "chemistry" -> "الكيمياء"
                "physics" -> "الفيزياء"
                "music" -> "موسيقى"
                "symbol" -> "رمز"
                "nonstandard" -> "غير قياسي"
                "alternative form" -> "صيغة بديلة"
                "dialectal" -> "لهجي"
                "regional" -> "إقليمي"
                else -> StaticLabels.arabicFor(trimmed).ifBlank { trimmed }
            }
        }
        return when (trimmed) {
            "الكل" -> "All"
            "رسمي" -> "Formal"
            "غير رسمي" -> "Informal"
            "أمريكي" -> "US"
            "بريطاني" -> "UK"
            "إملاء أمريكي" -> "US Spelling"
            "إملاء بريطاني" -> "UK Spelling"
            "مجازي" -> "Figurative"
            "اصطلاحي" -> "Idiomatic"
            "فني" -> "Technical"
            "حوسبة" -> "Computing"
            "أعمال ومالية" -> "Business & Finance"
            "قانون" -> "Law"
            "طب" -> "Medicine"
            "رياضة" -> "Sports"
            "نحو ولغة" -> "Grammar"
            "رياضيات" -> "Mathematics"
            "بحري" -> "Nautical"
            "قديم" -> "Archaic"
            "نادر" -> "Rare"
            "مسيء" -> "Offensive"
            "بذيء" -> "Vulgar"
            "ازدرائي" -> "Derogatory"
            "مبتذل" -> "Vulgar"
            "نابي" -> "Profane"
            "متعدٍّ" -> "Transitive"
            "لازم" -> "Intransitive"
            "عامية" -> "Slang"
            "مصري / عامي" -> "Egyptian"
            "مصري" -> "Egyptian"
            "شامي" -> "Levantine"
            "خليجي" -> "Gulf"
            "عامي" -> "Colloquial"
            "أدبي" -> "Literary"
            "علم الحيوان" -> "Zoology"
            "علم النبات" -> "Botany"
            "الكيمياء" -> "Chemistry"
            "الفيزياء" -> "Physics"
            "موسيقى" -> "Music"
            "رمز" -> "Symbol"
            else -> trimmed
        }
    }

    fun languageDisplayName(info: LanguagePackInfo, language: AppLanguage): String {
        return if (language == AppLanguage.ARABIC) {
            info.arabicName
        } else {
            val locale = Locale.forLanguageTag(info.code)
            locale.getDisplayName(Locale.ENGLISH)
                .takeIf { it.isNotBlank() && !it.equals(info.code, ignoreCase = true) }
                ?: info.nativeName.takeIf { it.isNotBlank() }
                ?: info.code
        }
    }

    fun phraseBadge(category: String, isIdiom: Boolean, language: AppLanguage): String {
        return if (language == AppLanguage.ARABIC) {
            when {
                category == "COMPOUND" -> "اسم مركب"
                isIdiom || category == "IDIOM" -> "تعبير اصطلاحي"
                else -> "فعل مركب"
            }
        } else {
            when {
                category == "COMPOUND" -> "Compound noun"
                isIdiom || category == "IDIOM" -> "Idiom"
                else -> "Phrasal verb"
            }
        }
    }

    fun formatGrammarStructure(raw: String, language: AppLanguage): String {
        if (language == AppLanguage.ARABIC) return raw
        return raw
            .replace("[اسم / ضمير]", "[noun / pronoun]")
            .replace("[شخص / شيء]", "[person / thing]")
            .replace("(فعل مركب)", "(phrasal verb)")
    }

    fun usageNote(raw: String, language: AppLanguage): String {
        if (language == AppLanguage.ARABIC) return raw
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("استخدام مجازي ضمن مجال:") -> {
                val domains = trimmed.removePrefix("استخدام مجازي ضمن مجال:").trim()
                    .split("،", ",")
                    .joinToString(", ") { usageLabel(it.trim(), language) }
                "Figurative usage in: $domains"
            }
            trimmed.startsWith("مصطلح متخصص (") && trimmed.endsWith(")") -> {
                val inner = trimmed.removePrefix("مصطلح متخصص (").removeSuffix(")")
                    .split("،", ",")
                    .joinToString(", ") { usageLabel(it.trim(), language) }
                "Specialized term ($inner)"
            }
            trimmed == "معنى مجازي أو اصطلاحي يختلف عن المعنى الحرفي" ->
                "Figurative or idiomatic meaning distinct from literal usage"
            trimmed == "استخدام قديم أو قليل الشيوع حالياً" ->
                "Archaic or uncommon modern usage"
            trimmed == "تعبير عامي شائع في المحادثات غير الرسمية" ->
                "Colloquial expression common in informal conversation"
            trimmed == "تعبير بذيء أو مسيء يُنصح بتجنبه في السياقات الرسمية" ->
                "Vulgar or offensive usage; avoid in formal contexts"
            else -> raw
        }
    }
}
