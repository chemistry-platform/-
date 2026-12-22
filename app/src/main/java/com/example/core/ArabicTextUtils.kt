package com.example.core

import androidx.core.text.HtmlCompat
import java.util.Locale

data class ExtractedUsageInfo(
    val usageLabels: List<String> = emptyList(),
    val spellingVariantLabel: String? = null,
    val otherSpellingWord: String? = null
)

object ArabicTextUtils {

    private val ARABIC_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val ARABIC_HARAKAT_ONLY_REGEX = Regex("[\\u064B-\\u065F\\u0670]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val USAGE_SPAN_REGEX = Regex(
        "<span[^>]*class=\"[^\"]*(?:usage-label-sense|usage-label-term|ib-content|label-content)[^\"]*\"[^>]*>(.*?)</span>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val LEADING_PARENS_REGEX = Regex("^\\(([^)]{1,64})\\)\\s+")

    private val US_SPELLING_REGEX = Regex(
        "\\b(?:US|U\\.S\\.|American)(?:\\s+standard)?\\s+spelling\\s+of\\s+([A-Za-z][A-Za-z-]{1,40})\\b",
        RegexOption.IGNORE_CASE
    )
    private val UK_SPELLING_REGEX = Regex(
        "\\b(?:UK|U\\.K\\.|British|Commonwealth)(?:\\s+standard)?\\s+spelling\\s+of\\s+([A-Za-z][A-Za-z-]{1,40})\\b",
        RegexOption.IGNORE_CASE
    )

    fun containsArabicLetters(text: String): Boolean {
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

    fun hasArabicDiacritics(text: String): Boolean =
        ARABIC_HARAKAT_ONLY_REGEX.containsMatchIn(text)

    private val BIDI_LATIN_RUN_REGEX = Regex("[A-Za-z0-9][A-Za-z0-9\\s.,:;+\\-/%&'\"()]*[A-Za-z0-9%]|[A-Za-z]")

    /**
     * Wraps embedded Latin letters / numbers / music-note tokens (e.g. "A, C, E, G", "50%", "HTML")
     * inside Arabic strings with Unicode First Strong Isolate marks (\u2068...\u2069) idempotently,
     * so RTL paragraphs never jumble LTR tokens.
     */
    fun isolateBidiTokens(text: String): String {
        if (text.isBlank() || !containsArabicLetters(text)) return text
        if (!text.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }) return text
        // Strip existing FSI/PDI to stay strictly idempotent
        val clean = text.replace("\u2068", "").replace("\u2069", "")
        return BIDI_LATIN_RUN_REGEX.replace(clean) { match ->
            val token = match.value
            val trimmed = token.trim()
            if (trimmed.isEmpty()) {
                token
            } else {
                val leadLen = token.indexOf(trimmed.first())
                val trailStart = token.lastIndexOf(trimmed.last()) + 1
                val lead = if (leadLen > 0) token.substring(0, leadLen) else ""
                val trail = if (trailStart < token.length) token.substring(trailStart) else ""
                "$lead\u2068$trimmed\u2069$trail"
            }
        }
    }

    /**
     * Canonicalizes tashkeel order (shadda before vowel mark) and strips tatweel so
     * two differently ordered vocalizations like "مَرَّ" and "مَرَّ" match identically
     * while preserving distinct vocalizations ("مُرّ" != "مَرَّ").
     */
    fun canonicalizeArabicWithDiacritics(text: String): String {
        val noTatweel = text.trim().replace("\u0640", "").replace(MULTI_SPACE_REGEX, " ")
        val out = StringBuilder(noTatweel.length)
        var i = 0
        while (i < noTatweel.length) {
            val ch = noTatweel[i]
            out.append(ch)
            if (i + 1 < noTatweel.length && isArabicVowelMark(ch) && noTatweel[i + 1] == '\u0651') {
                // Swap vowel mark + shadda -> shadda + vowel mark
                out.setCharAt(out.length - 1, '\u0651')
                out.append(ch)
                i += 2
            } else {
                i++
            }
        }
        return out.toString().trim()
    }

    private fun isArabicVowelMark(ch: Char): Boolean =
        ch in '\u064B'..'\u0650' || ch == '\u0652' || ch == '\u0670'

    /**
     * Section 15.2: Strip tashkeel (diacritics) and tatweel, preserve أ/إ/آ for initial Wiktionary lookup.
     */
    fun stripArabicDiacriticsKeepHamza(text: String): String {
        return ARABIC_DIACRITICS_REGEX.replace(text.trim(), "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Section 15.2: Normalize Arabic for matching only (never display):
     * remove tashkeel & tatweel, unify أ إ آ ٱ -> ا, ى -> ي, ة -> ه, ؤ -> و, ئ -> ي.
     */
    fun normalizeArabicForMatching(text: String): String {
        val stripped = stripArabicDiacriticsKeepHamza(text)
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(MULTI_SPACE_REGEX, " ").trim()
    }

    /**
     * Computes exclusive upper bound string for SQLite B-tree prefix range scans:
     * WHERE normalizedWord >= prefix AND normalizedWord < prefixEnd.
     */
    fun computePrefixUpperBound(prefix: String): String {
        if (prefix.isEmpty()) return "\uFFFF"
        val last = prefix.last()
        return if (last == Char.MAX_VALUE) {
            prefix + "\uFFFF"
        } else {
            prefix.dropLast(1) + (last.code + 1).toChar()
        }
    }

    fun normalizeForKey(text: String): String {
        val trimmed = text.trim().replace(MULTI_SPACE_REGEX, " ")
        return if (containsArabicLetters(trimmed)) {
            normalizeArabicForMatching(trimmed)
        } else {
            trimmed.lowercase(Locale.US)
        }
    }

    fun isMultiWordQuery(text: String): Boolean {
        val words = text.trim().split(MULTI_SPACE_REGEX).filter { it.isNotBlank() }
        return words.size > 1
    }

    /**
     * Section 14.1: Split a sentence into tappable word tokens (preserving order & stripping outer punctuation).
     */
    fun extractWordTokens(sentence: String): List<String> {
        val trimChars = charArrayOf(
            '.', ',', '!', '?', '؟', '؛', '،', ':', ';', '"', '\'', '«', '»',
            '(', ')', '[', ']', '{', '}', '“', '”', '‘', '’', '…', '—', '–'
        )
        return sentence.trim()
            .split(MULTI_SPACE_REGEX)
            .map { raw -> raw.trim(*trimChars) }
            .filter { token -> token.any { it.isLetterOrDigit() } }
            .distinctBy { normalizeForKey(it) }
    }

    fun stripHtmlPlain(html: String): String {
        if (html.isBlank()) return ""
        return HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
            .toString()
            .replace('\uFFFC', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Section 13: Extract ONLY explicit usage labels from Wiktionary HTML usage-label spans.
     * Never guesses from definition prose.
     */
    fun extractUsageFromWiktionaryHtml(defHtml: String, cleanPlainDef: String): ExtractedUsageInfo {
        val labels = LinkedHashSet<String>()

        USAGE_SPAN_REGEX.findAll(defHtml).forEach { match ->
            val rawSpan = stripHtmlPlain(match.groupValues[1])
            collectKnownLabels(rawSpan, labels)
        }

        // Also check explicit spelling variant text stated directly by the source
        var spellingLabel: String? = null
        var otherSpelling: String? = null
        val usMatch = US_SPELLING_REGEX.find(cleanPlainDef)
        val ukMatch = UK_SPELLING_REGEX.find(cleanPlainDef)
        if (usMatch != null) {
            spellingLabel = "إملاء أمريكي"
            otherSpelling = usMatch.groupValues[1].trim()
        } else if (ukMatch != null) {
            spellingLabel = "إملاء بريطاني"
            otherSpelling = ukMatch.groupValues[1].trim()
        }

        return ExtractedUsageInfo(
            usageLabels = labels.toList(),
            spellingVariantLabel = spellingLabel,
            otherSpellingWord = otherSpelling
        )
    }

    /**
     * Section 13: Extract explicit leading parenthetical labels or spelling variants from Free Dictionary text
     * ONLY when the source explicitly wrote them. Never guesses.
     */
    fun extractUsageFromPlainDefinition(plainDef: String): ExtractedUsageInfo {
        val labels = LinkedHashSet<String>()
        val leadingMatch = LEADING_PARENS_REGEX.find(plainDef.trim())
        if (leadingMatch != null) {
            val inner = leadingMatch.groupValues[1]
            val parts = inner.split(Regex("[,;/]")).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isNotEmpty()) {
                val mapped = parts.mapNotNull { mapTokenToArabicLabel(it) }
                // Only treat parenthetical as usage labels if EVERY part inside parentheses is a recognized label
                if (mapped.size == parts.size) {
                    labels.addAll(mapped)
                }
            }
        }

        var spellingLabel: String? = null
        var otherSpelling: String? = null
        val usMatch = US_SPELLING_REGEX.find(plainDef)
        val ukMatch = UK_SPELLING_REGEX.find(plainDef)
        if (usMatch != null) {
            spellingLabel = "إملاء أمريكي"
            otherSpelling = usMatch.groupValues[1].trim()
        } else if (ukMatch != null) {
            spellingLabel = "إملاء بريطاني"
            otherSpelling = ukMatch.groupValues[1].trim()
        }

        return ExtractedUsageInfo(
            usageLabels = labels.toList(),
            spellingVariantLabel = spellingLabel,
            otherSpellingWord = otherSpelling
        )
    }

    private fun collectKnownLabels(rawText: String, out: MutableSet<String>) {
        val cleaned = rawText
            .replace("(", "")
            .replace(")", "")
            .trim()
        if (cleaned.isEmpty()) return
        val parts = cleaned.split(Regex("[,;/]|\\band\\b|\\bor\\b", RegexOption.IGNORE_CASE))
        for (part in parts) {
            val token = part.trim()
                .removePrefix("chiefly ")
                .removePrefix("mainly ")
                .removePrefix("usually ")
                .removePrefix("especially ")
                .trim()
            mapTokenToArabicLabel(token)?.let { out.add(it) }
        }
    }

    internal fun mapTokenToArabicLabel(token: String): String? {
        return when (token.lowercase(Locale.US).trim()) {
            "formal" -> "رسمي"
            "informal", "colloquial" -> "غير رسمي"
            "slang" -> "عامية"
            "dialectal", "egyptian" -> "مصري / عامي"
            "levantine" -> "شامي"
            "gulf" -> "خليجي"
            "literary", "poetic" -> "أدبي"
            "archaic", "dated", "obsolete" -> "قديم"
            "rare" -> "نادر"
            "offensive", "derogatory", "pejorative" -> "مسيء"
            "vulgar" -> "بذيء"
            "technical" -> "فني"
            "figurative", "figuratively", "metaphorical" -> "مجازي"
            "idiomatic" -> "اصطلاحي"
            "transitive" -> "متعدٍّ"
            "intransitive" -> "لازم"
            "computing", "software", "programming", "computer science" -> "حوسبة"
            "finance", "banking", "economics", "business", "commerce" -> "أعمال ومالية"
            "law", "legal" -> "قانون"
            "medicine", "medical", "anatomy" -> "طب"
            "sports", "baseball", "cricket", "football", "athletics" -> "رياضة"
            "grammar", "linguistics" -> "نحو ولغة"
            "mathematics", "math" -> "رياضيات"
            "nautical", "maritime" -> "بحري"
            "zoology" -> "علم الحيوان"
            "botany" -> "علم النبات"
            "chemistry" -> "الكيمياء"
            "physics" -> "الفيزياء"
            "music" -> "موسيقى"
            "us", "u.s.", "american", "north american", "us spelling" -> "أمريكي"
            "uk", "u.k.", "british", "uk spelling", "british spelling" -> "بريطاني"
            "australian", "australia" -> "أسترالي"
            else -> null
        }
    }

    private val HTML_TAG_CLEANUP_REGEX = Regex("<[^>]+>")
    private val HEADING_MARKER_REGEX = Regex("\\(heading\\)|\\[heading\\]", RegexOption.IGNORE_CASE)
    private val TRAILING_PARENS_REGEX = Regex("\\s*\\(([^)]{1,64})\\)\\s*$")

    /**
     * Rule A6: Cleans IPA strings to valid single-slash phonemic notation `/.../`,
     * rejecting HTML artifacts or malformed brackets.
     */
    fun cleanIpaPhonemic(raw: String): String {
        val noHtml = HTML_TAG_CLEANUP_REGEX.replace(raw, "").trim()
        if (noHtml.isBlank()) return ""
        val collapsed = noHtml
            .replace("///", "/")
            .replace("//", "/")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        val inner = collapsed.trim('/', '[', ']', ' ')
        if (inner.length < 2 || inner.length > 64) return ""
        if (inner.any { it == '<' || it == '>' || it == '{' || it == '}' }) return ""
        if (inner.contains("http", ignoreCase = true) || inner.contains("wiki", ignoreCase = true)) return ""
        return "/$inner/"
    }

    private val OF_A_TAG_REGEX = Regex("\\(\\s*of\\s+a\\s+([A-Za-z][A-Za-z\\s-]{1,32})\\s*\\)", RegexOption.IGNORE_CASE)
    private val STRAY_PUNCT_SPACE_REGEX = Regex("\\s+([.,;:!?])")

    /**
     * Rule A5: Strips `(heading)` markers and pure-label leading/trailing parenthetical tags from definitions,
     * normalizes `(of a zoology)` -> `(zoology)`, removes stray spaces before punctuation,
     * and returns the cleaned definition alongside extracted Arabic labels.
     */
    fun stripDefinitionMarkers(rawDef: String): Pair<String, List<String>> {
        var def = HEADING_MARKER_REGEX.replace(rawDef, "")
        def = OF_A_TAG_REGEX.replace(def) { m -> "(${m.groupValues[1].trim()})" }
        def = def.replace(MULTI_SPACE_REGEX, " ").trim()
        val extracted = LinkedHashSet<String>()

        var changed = true
        while (changed) {
            changed = false
            val lead = LEADING_PARENS_REGEX.find(def)
            if (lead != null) {
                val parts = lead.groupValues[1].split(Regex("[,;/]")).map { it.trim() }.filter { it.isNotEmpty() }
                val mapped = parts.mapNotNull { mapTokenToArabicLabel(it) }
                if (parts.isNotEmpty() && mapped.size == parts.size) {
                    extracted.addAll(mapped)
                    def = def.removeRange(lead.range).trim()
                    changed = true
                }
            }
            val trail = TRAILING_PARENS_REGEX.find(def)
            if (trail != null) {
                val parts = trail.groupValues[1].split(Regex("[,;/]")).map { it.trim() }.filter { it.isNotEmpty() }
                val mapped = parts.mapNotNull { mapTokenToArabicLabel(it) }
                if (parts.isNotEmpty() && mapped.size == parts.size) {
                    extracted.addAll(mapped)
                    def = def.removeRange(trail.range).trim()
                    changed = true
                }
            }
        }
        val cleaned = STRAY_PUNCT_SPACE_REGEX.replace(def.replace(MULTI_SPACE_REGEX, " "), "$1").trim()
        return cleaned to extracted.toList()
    }

    private val BARE_GRAMMAR_AR_LABELS = setOf(
        "لازم", "متعد", "متعدي", "فعل لازم", "فعل متعد", "فعل متعدي",
        "اسم", "فعل", "صفه", "ظرف", "حال", "حرف", "حرف جر", "ضمير",
        "اداه", "مفرد", "جمع", "مثني", "مذكر", "مؤنث", "مبني للمجهول",
        "مبني للمعلوم", "مصدر", "غير قابل للعد", "قابل للعد", "عامي",
        "عاميه", "رسمي", "مهجور", "ادبي", "مجازي", "تعبير"
    )

    fun isBareGrammarLabelAr(text: String): Boolean {
        val clean = normalizeArabicForMatching(text)
            .trim('.', ',', '؛', ';', ':', '(', ')', '[', ']', ' ')
        return clean.isNotEmpty() && clean in BARE_GRAMMAR_AR_LABELS
    }

    /**
     * Rule A9: Isolates `#Top N` rank badge with LTR directional isolates so it never reverses in RTL.
     */
    fun formatTopRankBadge(rank: Int): String {
        return "\u2066#Top $rank\u2069"
    }
}
