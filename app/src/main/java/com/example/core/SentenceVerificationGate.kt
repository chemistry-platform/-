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

    private val SAFE_AR_ACRONYMS = setOf(
        "US", "UK", "TV", "PDF", "TXT", "OCR", "AI", "DNA", "HIV", "AIDS",
        "API", "OK", "AWL", "IQ", "IT", "PC", "CD", "DVD", "CEFR"
    )
    private val LATIN_WORD_REGEX = Regex("[A-Za-z]{2,}")

    private val CORRELATIVE_ELLIPSIS_PATTERNS = listOf(
        Regex("\\beither\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\bor\\b", RegexOption.IGNORE_CASE),
        Regex("\\bneither\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\bnor\\b", RegexOption.IGNORE_CASE),
        Regex("\\bfrom\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\bto\\b", RegexOption.IGNORE_CASE),
        Regex("\\bnot\\s+only\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\bbut\\b", RegexOption.IGNORE_CASE),
        Regex("\\bboth\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\band\\b", RegexOption.IGNORE_CASE),
        Regex("\\bwhether\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\bor\\b", RegexOption.IGNORE_CASE),
        Regex("\\bbetween\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\band\\b", RegexOption.IGNORE_CASE),
        Regex("\\bas\\b[^.]{1,30}(?:\\.\\.\\.|\\u2026)[^.]{1,30}\\bas\\b", RegexOption.IGNORE_CASE),
        Regex("\\bso\\b[^.]{1,30}(?:\\.\\.\\.|\\u2026)[^.]{1,30}\\bthat\\b", RegexOption.IGNORE_CASE),
        Regex("\\bsuch\\b[^.]{1,30}(?:\\.\\.\\.|\\u2026)[^.]{1,30}\\bthat\\b", RegexOption.IGNORE_CASE),
        Regex("\\btoo\\b[^.]{1,30}(?:\\.\\.\\.|\\u2026)[^.]{1,30}\\bto\\b", RegexOption.IGNORE_CASE),
        Regex("\\bif\\b[^.]{1,40}(?:\\.\\.\\.|\\u2026)[^.]{1,40}\\bthen\\b", RegexOption.IGNORE_CASE),
        Regex("(?:إما|إمّا|إِمَّا)\\s*[^.]{0,35}(?:\\.\\.\\.|\\u2026)[^.]{0,35}(?:أو|أَوْ)"),
        Regex("(?:لا|لَا)\\s*[^.]{0,35}(?:\\.\\.\\.|\\u2026)[^.]{0,35}(?:ولا|وَلَا)"),
        Regex("(?:من|مِنْ)\\s*[^.]{0,35}(?:\\.\\.\\.|\\u2026)[^.]{0,35}(?:إلى|إِلَى)"),
        Regex("(?:سواء|سَوَاءٌ)\\s*[^.]{0,35}(?:\\.\\.\\.|\\u2026)[^.]{0,35}(?:أم|أَمْ)")
    )

    private val RHETORICAL_TRAILING_CLAUSE_REGEX = Regex(
        "(?i)^(?:i\\s+wonder|well(?:\\s+then)?|oh(?:\\s+(?:well|no|dear))?|wait(?:\\s+until|\\s+and\\s+see|\\s+then)?|" +
            "speak\\s+of\\s+the\\s+devil|once\\s+upon\\s+a\\s+time|" +
            "if\\s+only|you\\s+never\\s+know|what\\s+if|suppose|imagine|let\\s+alone|not\\s+to\\s+mention|" +
            "and\\s+so\\s+on|and\\s+so\\s+forth|etc|to\\s+be\\s+continued|maybe|perhaps|who\\s+knows|" +
            "we(?:'ll|\\s+will)\\s+see|you(?:'ll|\\s+will)\\s+see|or\\s+else|just\\s+in\\s+case|never\\s+mind|so\\s+much\\s+for|" +
            "here\\s+goes|there\\s+goes|after\\s+all|you\\s+know|i\\s+mean|i\\s+guess|i\\s+suppose|i\\s+don't\\s+know|" +
            "don't\\s+tell\\s+me|surely\\s+not|if\\s+you\\s+say\\s+so|now\\s+(?:what|then)|what\\s+now|" +
            "all\\s+of\\s+a\\s+sudden|that's\\s+why|it's\\s+just|if\\s+you\\s+like|as\\s+it\\s+were|" +
            "say\\s+no\\s+more|just\\s+(?:wait|you\\s+wait)|come\\s+to\\s+think\\s+of\\s+it|(?:you|i)\\s+see|" +
            "alright(?:\\s+then)?|all\\s+right(?:\\s+then)?|ok(?:ay)?(?:\\s+then)?|so\\s+then|fine\\s+then|" +
            "anyway(?:s)?|please|sorry|goodbye|farewell|listen|remember|good\\s+luck|be\\s+careful|" +
            "no\\s+matter|one\\s+day|someday|some\\s+day|if\\s+you\\s+ask\\s+me|to\\s+tell\\s+the\\s+truth|" +
            "in\\s+that\\s+case|at\\s+any\\s+rate|in\\s+any\\s+case|more\\s+or\\s+less|sooner\\s+or\\s+later|" +
            "until\\s+next\\s+time|see\\s+you\\s+soon|let(?:'s|\\s+me)\\s+(?:see|think)|i'm\\s+not\\s+sure|" +
            "that\\s+depends|never\\s+again|what\\s+a\\s+(?:pity|shame)|my\\s+word|dear\\s+me|" +
            "god\\s+knows|heaven\\s+knows|time\\s+will\\s+tell|who\\s+would\\s+have\\s+thought|" +
            "actually|honestly|really|hmm+|uh+|um+)$"
    )
    private val TRUNCATION_FRAGMENT_REGEX = Regex(
        "(?i)\\b(?:truncated|incomplete|cut\\s+off|excerpt|continued\\s+on\\s+page)\\b"
    )
    private val INLINE_ENGLISH_PLACEHOLDER_REGEX = Regex(
        "(?<=[A-Za-z0-9.,?!;:'\"-])\\s*(?:\\.\\.\\.|\\u2026)([,;:!?])?\\s+(?=[A-Za-z0-9'\"(\\[])"
    )
    private val DANGLING_PREPOSITION_BEFORE_ELLIPSIS_REGEX = Regex(
        "(?i)\\b(?:the|a|an|of|to|in|on|at|for|with|by|from|and|or|but|that|which|who|whom|whose|this|these|those|is|are|was|were|be|been|as)\\s*(?:\\.\\.\\.|\\u2026)$"
    )
    private val HAS_ARABIC_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    fun hasEllipsisTruncation(text: String): Boolean {
        val raw = text.trim()
        if (raw.isEmpty() || (!raw.contains("...") && !raw.contains('\u2026'))) return false
        if (raw.startsWith("...") || raw.startsWith("\u2026")) return true
        if (TRUNCATION_FRAGMENT_REGEX.containsMatchIn(raw)) return true
        if (raw.endsWith("...") || raw.endsWith("\u2026")) {
            val stem = raw.replace(Regex("(?:\\.\\.\\.|\\u2026)+$"), "").trim()
            if (stem.isEmpty() || HAS_ARABIC_REGEX.containsMatchIn(stem)) return true
            if (DANGLING_PREPOSITION_BEFORE_ELLIPSIS_REGEX.containsMatchIn(raw)) return true
            var maskedStem = stem
            for (pat in CORRELATIVE_ELLIPSIS_PATTERNS) {
                maskedStem = pat.replace(maskedStem) { m -> m.value.replace("...", " ").replace("\u2026", " ") }
            }
            maskedStem = INLINE_ENGLISH_PLACEHOLDER_REGEX.replace(maskedStem) { m -> m.groupValues[1] + " " }
            if (maskedStem.contains("...") || maskedStem.contains('\u2026')) return true
            val fullClean = maskedStem.trim().trim('"', '\'', '(', ')')
            if (RHETORICAL_TRAILING_CLAUSE_REGEX.matches(fullClean)) return false
            val trailingClause = maskedStem.split(Regex("[,;:—–]+")).lastOrNull().orEmpty().trim().trim('"', '\'', '(', ')')
            return trailingClause.isEmpty() || !RHETORICAL_TRAILING_CLAUSE_REGEX.matches(trailingClause)
        }
        var masked = raw
        for (pat in CORRELATIVE_ELLIPSIS_PATTERNS) {
            masked = pat.replace(masked) { m -> m.value.replace("...", " ").replace("\u2026", " ") }
        }
        if (!HAS_ARABIC_REGEX.containsMatchIn(masked)) {
            masked = INLINE_ENGLISH_PLACEHOLDER_REGEX.replace(masked) { m -> m.groupValues[1] + " " }
        }
        return masked.contains("...") || masked.contains('\u2026')
    }

    fun hasEmbeddedLatinWordInArabic(text: String): Boolean {
        return LATIN_WORD_REGEX.findAll(text).any { match ->
            match.value.uppercase(Locale.US) !in SAFE_AR_ACRONYMS
        }
    }

    fun hasValidTargetScript(targetText: String, sourceIsArabic: Boolean): Boolean {
        val clean = targetText.trim()
        if (clean.isEmpty() || hasEllipsisTruncation(clean)) return false
        val arCount = clean.count { it in '\u0600'..'\u06FF' }
        val enCount = clean.count { it in 'a'..'z' || it in 'A'..'Z' }
        return if (!sourceIsArabic) {
            arCount > 0 && enCount <= (arCount * 0.6f) && !hasEmbeddedLatinWordInArabic(clean)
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
        Regex("^Example sentence for\\b", RegexOption.IGNORE_CASE),
        Regex("^run\\s+away[!.]?$", RegexOption.IGNORE_CASE),
        Regex("^(?:he|she|it)\\s+runs?[!.]?$", RegexOption.IGNORE_CASE),
        Regex("^better\\s+run[!.]?$", RegexOption.IGNORE_CASE)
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
        if (hasEllipsisTruncation(trimmed)) return false
        if (!ArabicTextUtils.containsArabicLetters(trimmed)) return false
        if (hasEmbeddedLatinWordInArabic(trimmed)) return false
        if (hasRepeatedArabicTokens(trimmed)) return false
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        if (wordCount > maxWords) return false
        return true
    }

    fun isCleanArabicExplanation(text: String, maxWords: Int = 38): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (hasEllipsisTruncation(trimmed)) return false
        if (!ArabicTextUtils.containsArabicLetters(trimmed)) return false
        if (hasEmbeddedLatinWordInArabic(trimmed)) return false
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
        if (hasEllipsisTruncation(clean)) return true
        if (!ArabicTextUtils.containsArabicLetters(clean)) {
            val words = clean.split(Regex("\\s+")).count { it.isNotBlank() }
            if (words < 2) return true
        }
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

    private val SPECIALIZED_PHRASAL_PARTICLES = setOf(
        "away", "off", "out", "over", "into", "down", "back", "up", "through", "across"
    )

    private val AR_TRANSLIT_AFTER_ARABIC_REGEX = Regex("([\\u0600-\\u06FF])\\s*\\([^)]{1,48}\\)")
    private val AR_PHONETIC_PAREN_REGEX = Regex("\\s*\\([^)]*[ʔʕḥḫḍṣṭẓġšžāīūēōʸʷ][^)]*\\)")
    private val AR_IPA_SLASH_REGEX = Regex("\\s*/[^/\\n]{2,40}/")
    private val RAW_WIKTIONARY_INFLECTION_REGEX = Regex(
        "^(?:inflection|plural|dual|feminine|masculine|past|non-past|imperfect|imperative|jussive|subjunctive|passive|active|verbal noun|participle|form|alternative form|alternative spelling)\\s+of\\b",
        RegexOption.IGNORE_CASE
    )
    private val AR_WEAK_VOWELS_REGEX = Regex("[اوي]")

    private fun extractArabicAffixStems(text: String): Set<String> {
        val out = LinkedHashSet<String>()
        Regex("[\\u0600-\\u06FF]+").findAll(text).forEach { m ->
            var nk = ArabicTextUtils.normalizeArabicForMatching(m.value).trim()
            if (nk.isEmpty() || nk in AR_STOPWORDS) return@forEach
            if (nk.length == 3 && nk[0] in charArrayOf('ي', 'ت', 'ن')) {
                out.add(nk.substring(1))
            }
            for (pref in listOf("وال", "بال", "كال", "فال", "ولل", "وست", "وسي", "وسن", "لي", "لن", "لت", "وي", "ون", "وت", "في", "فن", "فت", "فس", "ست", "سي", "سن", "سا", "ال", "و", "ف", "ب", "ل", "ك", "س", "ي", "ت", "ن")) {
                val minRootLen = if (pref.length >= 2) 2 else 3
                if (nk.startsWith(pref) && nk.length - pref.length >= minRootLen) {
                    nk = nk.substring(pref.length)
                    break
                }
            }
            for (suf in listOf("تما", "تم", "تن", "ون", "ين", "ات", "ان", "وا", "هم", "هن", "كم", "نا", "ها", "ت", "ه", "ة", "ي")) {
                val minRem = if (suf.length >= 2) 2 else 3
                if (nk.endsWith(suf) && nk.length - suf.length >= minRem) {
                    nk = nk.substring(0, nk.length - suf.length)
                    break
                }
            }
            if (nk.length >= 2) {
                out.add(nk)
                val cons = AR_WEAK_VOWELS_REGEX.replace(nk, "")
                if (cons.length >= 2) out.add(cons)
            }
        }
        return out
    }

    private fun headwordSurfaceForms(headword: String): Set<String> {
        val h = headword.trim().lowercase(Locale.US)
        if (h.isEmpty()) return emptySet()
        val out = LinkedHashSet<String>()
        out.add(h)
        out.add("${h}s")
        out.add("${h}es")
        out.add("${h}ed")
        out.add("${h}d")
        out.add("${h}ing")
        if (h.endsWith("e") && h.length > 2) out.add("${h.dropLast(1)}ing")
        when (h) {
            "run" -> out.addAll(listOf("ran", "runs", "running"))
            "eat" -> out.addAll(listOf("ate", "eaten", "eats", "eating"))
            "go" -> out.addAll(listOf("went", "gone", "goes", "going"))
            "take" -> out.addAll(listOf("took", "taken", "takes", "taking"))
            "get" -> out.addAll(listOf("got", "gotten", "gets", "getting"))
            "make" -> out.addAll(listOf("made", "makes", "making"))
            "see" -> out.addAll(listOf("saw", "seen", "sees", "seeing"))
            "come" -> out.addAll(listOf("came", "comes", "coming"))
            "give" -> out.addAll(listOf("gave", "given", "gives", "giving"))
            "write" -> out.addAll(listOf("wrote", "written", "writes", "writing"))
            "break" -> out.addAll(listOf("broke", "broken", "breaks", "breaking"))
            "hold" -> out.addAll(listOf("held", "holds", "holding"))
            "bring" -> out.addAll(listOf("brought", "brings", "bringing"))
            "keep" -> out.addAll(listOf("kept", "keeps", "keeping"))
            "set" -> out.addAll(listOf("sets", "setting"))
            "put" -> out.addAll(listOf("puts", "putting"))
        }
        return out
    }

    private fun looksVerbOnlyInSentence(sentenceEn: String, headLow: String): Boolean {
        val toks = Regex("[a-z'-]+").findAll(sentenceEn.lowercase(Locale.US)).map { it.value }.toList()
        val surf = headwordSurfaceForms(headLow)
        for (i in toks.indices) {
            val t = toks[i]
            if (t == "${headLow}s" && i > 0 && toks[i - 1] in setOf("he", "she", "it", "who", "that", "which")) {
                return true
            }
            if ((t.endsWith("ed") || t.endsWith("ing")) && t in surf && i > 0 &&
                toks[i - 1] in setOf("is", "are", "was", "were", "will", "can", "could", "to", "did", "didn't")
            ) {
                return true
            }
        }
        return false
    }

    private fun looksNounContextInSentence(sentenceEn: String, headLow: String): Boolean {
        val pat = Regex("\\b(?:a|an|the|his|her|my|our|your|their|this|that|good|quick|long|short|morning|daily)\\s+${Regex.escape(headLow)}s?\\b", RegexOption.IGNORE_CASE)
        return pat.containsMatchIn(sentenceEn)
    }

    /**
     * Strict deterministic 3-check verifier for external / Tatoeba examples (EN <-> AR symmetric):
     *  (a) >= 1 shared content stem between sentence & sense definition/synonyms (excluding headword & stopwords)
     *  (b) Headword matches allowed POS morphology and does not contain an unrelated phrasal particle
     *  (c) Target translation contains the normalized stem/root of >= 1 verified sense equivalent
     */
    fun strictExampleMatchesSense(
        exampleEn: String,
        exampleAr: String,
        headword: String,
        partOfSpeech: String,
        engDef: String,
        arGloss: String = "",
        synonyms: List<String> = emptyList(),
        isArabicEntry: Boolean = false
    ): Boolean {
        val cleanExEn = exampleEn.trim()
        val cleanExAr = exampleAr.trim()
        val hTrim = headword.trim()
        if (cleanExEn.isEmpty() || hTrim.isEmpty()) return false
        if (isTemplateExample(cleanExEn)) return false

        val posLow = partOfSpeech.trim().lowercase(Locale.US)
        if (!isArabicEntry) {
            val hLow = hTrim.lowercase(Locale.US)
            val surf = headwordSurfaceForms(hLow)
            val enTokens = Regex("[a-z'-]+").findAll(cleanExEn.lowercase(Locale.US)).map { it.value }.toSet()
            if (surf.none { it in enTokens } && !exampleMatchesWord(cleanExEn, hLow)) return false

            val defLow = engDef.lowercase(Locale.US)
            val exLow = cleanExEn.lowercase(Locale.US)
            Regex("\\b${Regex.escape(hLow)}(?:s|ed|ing)?\\s+([a-z]+)\\b").findAll(exLow).forEach { pm ->
                val part = pm.groupValues[1]
                if (part in SPECIALIZED_PHRASAL_PARTICLES && !Regex("\\b${Regex.escape(part)}\\b").containsMatchIn(defLow)) {
                    return false
                }
            }

            if (posLow == "noun" && looksVerbOnlyInSentence(cleanExEn, hLow)) return false
            if (posLow == "verb" && looksNounContextInSentence(cleanExEn, hLow)) return false

            val excluded = surf
            val defSource = buildString {
                append(engDef)
                if (synonyms.isNotEmpty()) {
                    append(' ')
                    append(synonyms.joinToString(" "))
                }
            }
            val defTokens = extractContentTokens(defSource, isArabic = false) - excluded
            val exTokens = extractContentTokens(cleanExEn, isArabic = false) - excluded
            if (defTokens.isEmpty() || exTokens.isEmpty()) return false

            var overlap = defTokens.count { it in exTokens }
            if (overlap == 0) {
                overlap = if (defTokens.any { dt ->
                        dt.length >= 4 && exTokens.any { et -> et.length >= 4 && (dt.startsWith(et) || et.startsWith(dt)) }
                    }
                ) 1 else 0
            }
            if (overlap == 0) return false

            if (cleanExAr.isNotEmpty() && arGloss.isNotBlank()) {
                val glossStems = extractArabicAffixStems(arGloss)
                val exArStems = extractArabicAffixStems(cleanExAr)
                if (glossStems.isNotEmpty() && exArStems.isNotEmpty() && glossStems.none { it in exArStems }) {
                    return false
                }
            }
            return true
        } else {
            val hwStems = extractArabicAffixStems(hTrim)
            val exArStems = extractArabicAffixStems(cleanExAr)
            if (cleanExAr.isEmpty() || hwStems.none { it in exArStems }) return false

            val eqTokens = extractContentTokens(engDef, isArabic = false)
            val exEnTokens = extractContentTokens(cleanExEn, isArabic = false)
            if (eqTokens.isEmpty() || exEnTokens.isEmpty()) return false
            val matchesEn = eqTokens.any { dt ->
                dt in exEnTokens || (dt.length >= 4 && exEnTokens.any { et -> et.length >= 4 && (dt.startsWith(et) || et.startsWith(dt)) })
            }
            return matchesEn
        }
    }

    /**
     * Rejects raw Wiktionary Arabic inflection prose, romanization parens `(ʔakala)`, and IPA `/jaʔ.ku.lu/`.
     */
    fun sanitizeWiktionaryArabicInflectionText(raw: String): String? {
        val step1 = AR_TRANSLIT_AFTER_ARABIC_REGEX.replace(raw.trim(), "$1")
        val step2 = AR_PHONETIC_PAREN_REGEX.replace(step1, "")
        val cleaned = AR_IPA_SLASH_REGEX.replace(step2, "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', ':', ';', '؛')
        if (cleaned.isEmpty()) return null
        if (hasEllipsisTruncation(cleaned)) return null
        if (RAW_WIKTIONARY_INFLECTION_REGEX.containsMatchIn(cleaned)) return null
        if (cleaned.contains('ʔ') || cleaned.contains('ʕ')) return null
        if (cleaned.contains(':')) {
            val low = cleaned.lowercase(Locale.US)
            if ("singular" in low || "plural" in low || "indicative" in low || "subjunctive" in low || "jussive" in low || "non-past" in low) {
                return null
            }
        }
        return cleaned
    }

    fun isBareInflectedSenseGloss(defText: String, headword: String): Boolean {
        val clean = defText.trim().replace(Regex("^\\([^)]*\\)\\s*"), "").trim()
        if (clean.isEmpty()) return false
        val body = clean.trimEnd('.', '!', '?', ' ')
        if (body.contains(' ')) return false
        val token = body.lowercase(Locale.US).replace(Regex("[^a-z'-]"), "")
        val hw = headword.trim().lowercase(Locale.US)
        if (token.isEmpty() || hw.isEmpty() || token == hw) return false
        if (token in (headwordSurfaceForms(hw) - hw)) return true
        val detected = InflectionFormHelper.detectKnownInflection(token)
        return detected != null && detected.baseWord.equals(hw, ignoreCase = true)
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
