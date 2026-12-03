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
}
