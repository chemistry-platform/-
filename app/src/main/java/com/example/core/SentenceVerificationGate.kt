package com.example.core

import java.util.Locale

data class VerificationResult(
    val passed: Boolean,
    val score: Float,
    val reason: String
)

object SentenceVerificationGate {

    private val EN_STOPWORDS = setOf(
        "a", "an", "the", "to", "of", "in", "on", "at", "by", "for", "from", "with",
        "and", "or", "but", "as", "is", "am", "are", "was", "were", "be", "been", "being",
        "it", "its", "this", "that", "these", "those", "he", "she", "they", "we", "you", "i",
        "my", "your", "his", "her", "their", "our", "me", "him", "them", "us",
        "do", "does", "did", "have", "has", "had", "will", "would", "can", "could", "should",
        "very", "just", "so", "than", "then"
    )

    private val AR_STOPWORDS = setOf(
        "في", "من", "الي", "علي", "عن", "مع", "ان", "أن", "إن", "او", "أو", "ثم", "هذا",
        "هذه", "ذلك", "تلك", "هو", "هي", "هم", "نحن", "انا", "انت", "كان", "كانت", "يكون",
        "قد", "لقد", "ما", "لا", "لم", "لن", "كل", "بعض", "بين", "عند", "بعد", "قبل"
    )

    private val EQUIVALENT_EN_GROUPS: List<Set<String>> = listOf(
        setOf("eat", "consum", "dine"),
        setOf("big", "larg", "huge"),
        setOf("small", "littl", "tini"),
        setOf("fast", "quick", "rapid"),
        setOf("hous", "home"),
        setOf("child", "kid"),
        setOf("speak", "talk"),
        setOf("begin", "start"),
        setOf("end", "finish"),
        setOf("buy", "purchas"),
        setOf("look", "watch", "see"),
        setOf("happy", "glad", "joy"),
        setOf("good", "fine", "nice", "well")
    )

    fun hasValidTargetScript(targetText: String, sourceIsArabic: Boolean): Boolean {
        val clean = targetText.trim()
        if (clean.isEmpty()) return false
        val arCount = clean.count { it in '\u0600'..'\u06FF' }
        val enCount = clean.count { it in 'a'..'z' || it in 'A'..'Z' }
        return if (!sourceIsArabic) {
            arCount > 0 && enCount <= (arCount * 0.6f)
        } else {
            enCount > 0 && arCount == 0
        }
    }

    fun verifyRoundTrip(
        sourceText: String,
        candidateTarget: String,
        backTranslatedSource: String?,
        sourceIsArabic: Boolean
    ): VerificationResult {
        val cleanSource = sourceText.trim()
        val cleanTarget = candidateTarget.trim()
        if (cleanSource.isEmpty() || cleanTarget.isEmpty()) {
            return VerificationResult(false, 0f, "empty_text")
        }
        if (!hasValidTargetScript(cleanTarget, sourceIsArabic)) {
            return VerificationResult(false, 0f, "invalid_target_script")
        }

        val srcWordCount = cleanSource.split(Regex("\\s+")).count { it.isNotBlank() }
        val tgtWordCount = cleanTarget.split(Regex("\\s+")).count { it.isNotBlank() }
        if (srcWordCount >= 4 && tgtWordCount <= 1) {
            return VerificationResult(false, 0.05f, "collapsed_translation")
        }
        if (srcWordCount in 1..15 && tgtWordCount > srcWordCount * 4 + 3) {
            return VerificationResult(false, 0.10f, "hallucinated_length")
        }

        val cleanBack = backTranslatedSource?.trim().orEmpty()
        if (cleanBack.isEmpty()) {
            return VerificationResult(true, 0.65f, "script_and_length_ok_no_back_translation")
        }

        val srcTokens = extractContentTokens(cleanSource, isArabic = sourceIsArabic)
        val backTokens = extractContentTokens(cleanBack, isArabic = sourceIsArabic)
        if (srcTokens.isEmpty()) {
            return VerificationResult(true, 0.70f, "short_function_phrase_ok")
        }
        if (backTokens.isEmpty()) {
            return VerificationResult(false, 0f, "back_translation_lost_content")
        }

        val matchedCount = srcTokens.count { sTok ->
            backTokens.any { bTok -> tokensEquivalent(sTok, bTok, isArabic = sourceIsArabic) }
        }
        val coverage = matchedCount.toFloat() / srcTokens.size.toFloat()
        val precision = matchedCount.toFloat() / backTokens.size.toFloat()
        val f1 = if (coverage + precision == 0f) 0f else (2f * coverage * precision) / (coverage + precision)

        val minRequiredF1 = if (srcTokens.size <= 2) 0.25f else 0.28f
        val minRequiredCoverage = if (srcTokens.size == 1) 0.50f else 0.30f
        val passed = f1 >= minRequiredF1 && coverage >= minRequiredCoverage
        val reason = if (passed) "round_trip_verified" else "semantic_mismatch"
        return VerificationResult(passed, f1, reason)
    }

    internal fun extractContentTokens(text: String, isArabic: Boolean): Set<String> {
        val cleaned = if (isArabic) {
            ArabicTextUtils.normalizeArabicForMatching(text)
                .replace(Regex("[^\\u0621-\\u064A0-9\\s]"), " ")
        } else {
            text.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9\\s]"), " ")
        }
        val stop = if (isArabic) AR_STOPWORDS else EN_STOPWORDS
        return cleaned.split(Regex("\\s+"))
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 2 && it !in stop }
            .map { tok ->
                if (isArabic) stripCommonArabicAffixes(tok) else lightEnglishStem(tok)
            }
            .filter { it.length >= 2 }
            .toSet()
    }

    private fun tokensEquivalent(a: String, b: String, isArabic: Boolean): Boolean {
        if (a == b) return true
        if (a.length >= 3 && b.length >= 3 && (a.startsWith(b) || b.startsWith(a))) return true
        if (!isArabic) {
            for (group in EQUIVALENT_EN_GROUPS) {
                if (a in group && b in group) return true
            }
        }
        return false
    }

    private fun lightEnglishStem(token: String): String {
        var t = when (token) {
            "ate", "eaten", "eats", "eating" -> "eat"
            "ran", "runs", "running" -> "run"
            "went", "gone", "goes", "going" -> "go"
            "wrote", "written", "writes", "writing" -> "writ"
            "saw", "seen", "sees", "seeing" -> "see"
            "took", "taken", "takes", "taking" -> "take"
            "gave", "given", "gives", "giving" -> "give"
            "made", "makes", "making" -> "make"
            "came", "comes", "coming" -> "come"
            "children" -> "child"
            "men" -> "man"
            "women" -> "woman"
            else -> token
        }
        if (t.length > 4 && t.endsWith("ing")) t = t.dropLast(3)
        else if (t.length > 4 && t.endsWith("ies")) t = t.dropLast(3) + "y"
        else if (t.length > 3 && t.endsWith("ed")) t = t.dropLast(2)
        else if (t.length > 3 && t.endsWith("es")) t = t.dropLast(2)
        else if (t.length > 3 && t.endsWith("s") && !t.endsWith("ss")) t = t.dropLast(1)
        return t
    }

    private fun stripCommonArabicAffixes(token: String): String {
        var t = token
        if (t.length > 4 && (t.startsWith("وال") || t.startsWith("بال") || t.startsWith("كال") || t.startsWith("فال"))) {
            t = t.substring(3)
        } else if (t.length > 3 && t.startsWith("ال")) {
            t = t.substring(2)
        } else if (t.length > 3 && (t.startsWith("و") || t.startsWith("ب") || t.startsWith("ل") || t.startsWith("ف"))) {
            t = t.substring(1)
        }
        if (t.length > 4 && (t.endsWith("ون") || t.endsWith("ين") || t.endsWith("ات") || t.endsWith("هم") || t.endsWith("ها"))) {
            t = t.dropLast(2)
        }
        return t
    }

    private val GENERIC_TEMPLATE_EXAMPLE_PATTERNS = listOf(
        Regex("^I [a-z]+ every day\\.$", RegexOption.IGNORE_CASE),
        Regex("^He [a-z]+ regularly\\.$", RegexOption.IGNORE_CASE),
        Regex("^She [a-z]+ yesterday\\.$", RegexOption.IGNORE_CASE),
        Regex("^It has been [a-z]+\\.$", RegexOption.IGNORE_CASE),
        Regex("^They are [a-z]+ now\\.$", RegexOption.IGNORE_CASE),
        Regex("^(?:أقوم|يفعل|فعلت|هم يفعلون) ذلك \\(", RegexOption.IGNORE_CASE),
        Regex("^Eat bread\\.?$", RegexOption.IGNORE_CASE),
        Regex("^Example sentence for\\b", RegexOption.IGNORE_CASE)
    )

    private fun normalizeArabicContentStem(rawToken: String): String {
        val norm = ArabicTextUtils.normalizeArabicForMatching(rawToken).trim()
        if (norm.isEmpty() || norm in AR_STOPWORDS) return ""
        for (pref in listOf("وال", "بال", "كال", "فال", "لل", "ال")) {
            if (norm.startsWith(pref) && norm.length - pref.length >= 3) {
                return norm.substring(pref.length)
            }
        }
        if (norm.length >= 4 && norm[0] in charArrayOf('و', 'ل', 'ب', 'ك', 'ف')) {
            return norm.substring(1)
        }
        return norm
    }

    fun hasRepeatedArabicTokens(text: String): Boolean {
        val rawTokens = Regex("[\\u0600-\\u06FF]+")
            .findAll(text)
            .map { it.value }
            .toList()
        if (rawTokens.size < 2) return false
        val stems = rawTokens
            .map { normalizeArabicContentStem(it) }
            .filter { it.length >= 3 }
        for (i in stems.indices) {
            val end = minOf(stems.size, i + 1 + 5)
            for (j in (i + 1) until end) {
                if (stems[i] == stems[j]) return true
            }
        }
        return false
    }

    fun isCleanArabicGloss(text: String, maxWords: Int = 8): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (!ArabicTextUtils.containsArabicLetters(trimmed)) return false
        if (hasRepeatedArabicTokens(trimmed)) return false
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        if (wordCount > maxWords) return false
        return true
    }

    fun isCleanArabicExplanation(text: String, maxWords: Int = 38): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (!ArabicTextUtils.containsArabicLetters(trimmed)) return false
        if (hasRepeatedArabicTokens(trimmed)) return false
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        return wordCount in 1..maxWords
    }

    private fun dedupRepeatedArabicTokensInSegment(segment: String, window: Int = 5): String {
        val tokens = segment.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size < 2) return segment.trim()
        val kept = ArrayList<String>(tokens.size)
        val recentStems = ArrayList<String>(window)
        for (tok in tokens) {
            val stem = normalizeArabicContentStem(tok)
            if (stem.length >= 3 && stem in recentStems) {
                continue
            }
            kept.add(tok)
            if (stem.length >= 3) {
                recentStems.add(stem)
                if (recentStems.size > window) recentStems.removeAt(0)
            }
        }
        return kept.joinToString(" ").trim(' ', '؛', ';', '،', ',')
    }

    fun repairArabicGloss(raw: String, maxItems: Int = 6): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !ArabicTextUtils.containsArabicLetters(trimmed)) return null
        val seen = LinkedHashSet<String>()
        val cleanParts = ArrayList<String>()
        for (seg in trimmed.split('؛', ';')) {
            var s = seg.trim()
                .replace(Regex("\\s*\\([A-Za-z0-9\\s.,'-]+\\)"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (s.isEmpty()) continue
            if (hasRepeatedArabicTokens(s)) {
                s = dedupRepeatedArabicTokensInSegment(s, window = 5)
            }
            if (s.isEmpty() || !isCleanArabicGloss(s, maxWords = 8)) continue
            val norm = ArabicTextUtils.normalizeArabicForMatching(s)
            if (norm.isNotEmpty() && seen.add(norm)) {
                cleanParts.add(s)
                if (cleanParts.size >= maxItems) break
            }
        }
        return cleanParts.takeIf { it.isNotEmpty() }?.joinToString("؛ ")
    }

    fun repairArabicExplanation(raw: String, maxWords: Int = 38): String? {
        var s = raw.trim().replace(Regex("\\s+"), " ")
        if (s.isEmpty() || !ArabicTextUtils.containsArabicLetters(s)) return null
        if (hasRepeatedArabicTokens(s)) {
            s = dedupRepeatedArabicTokensInSegment(s, window = 5)
        }
        return s.takeIf { isCleanArabicExplanation(it, maxWords = maxWords) }
    }

    fun isTemplateExample(example: String): Boolean {
        val clean = example.trim()
        if (clean.length < 6) return true
        return GENERIC_TEMPLATE_EXAMPLE_PATTERNS.any { it.containsMatchIn(clean) }
    }

    fun exampleMatchesWord(example: String, targetWord: String): Boolean {
        val cleanEx = example.trim()
        val cleanTarget = targetWord.trim().lowercase(Locale.US)
        if (cleanEx.isEmpty() || isTemplateExample(cleanEx)) return false
        if (cleanTarget.isEmpty()) return true
        if (ArabicTextUtils.containsArabicLetters(cleanTarget)) {
            val normEx = ArabicTextUtils.normalizeArabicForMatching(cleanEx)
            val normTgt = ArabicTextUtils.normalizeArabicForMatching(cleanTarget)
            return normEx.contains(normTgt)
        }
        val lowerEx = cleanEx.lowercase(Locale.US)
        val stem = if (cleanTarget.length >= 4) cleanTarget.dropLast(1) else cleanTarget
        return lowerEx.contains(cleanTarget) || (stem.length >= 3 && Regex("\\b${Regex.escape(stem)}[a-z'-]*\\b").containsMatchIn(lowerEx))
    }

    fun cleanSynonymList(
        items: List<String>,
        headword: String,
        maxCount: Int = 25
    ): List<String> {
        val headNorm = ArabicTextUtils.normalizeForKey(headword)
        val seen = LinkedHashSet<String>()
        val out = ArrayList<String>(minOf(items.size, maxCount))
        for (raw in items) {
            val cleaned = raw.trim().trim('.', ',', ';', ':', '!', '?', '"', '\'', '(', ')')
            if (cleaned.length < 2 || cleaned.length > 48) continue
            if (cleaned.contains('\n') || cleaned.count { it == ' ' } >= 4) continue
            if (cleaned.startsWith("(") || cleaned.contains("http", ignoreCase = true)) continue
            val norm = ArabicTextUtils.normalizeForKey(cleaned)
            if (norm.isEmpty() || norm == headNorm) continue
            if (seen.add(norm)) {
                out.add(cleaned)
                if (out.size >= maxCount) break
            }
        }
        return out
    }
}
