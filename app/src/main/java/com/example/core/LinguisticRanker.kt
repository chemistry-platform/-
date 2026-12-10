package com.example.core

import com.example.domain.model.PosSenseGroup
import com.example.domain.model.SenseItem
import com.example.domain.model.SenseSource
import com.example.domain.model.WordEntry
import java.util.Locale

data class PosHeadwordMeanings(
    val partOfSpeech: String,
    val partOfSpeechArabic: String,
    val posBadgeLabel: String,
    val meanings: List<String>,
    val isMachineOnly: Boolean
)

/**
 * Prioritizes, deduplicates, classifies, and enriches dictionary senses and related expressions
 * according to linguistic usefulness:
 *  1. Core/fundamental everyday meanings
 *  2. Common contextual meanings
 *  3. Figurative / idiomatic meanings
 *  4. Specialized / technical meanings
 *  5. Archaic / obsolete / rare meanings
 */
object LinguisticRanker {

    private val POS_PRIORITY = mapOf(
        "verb" to 1,
        "noun" to 2,
        "adjective" to 3,
        "adverb" to 4,
        "preposition" to 5,
        "pronoun" to 6,
        "conjunction" to 7,
        "interjection" to 8,
        "determiner" to 9,
        "particle" to 10,
        "numeral" to 11,
        "idiom" to 12,
        "phrase" to 13,
        "proverb" to 14
    )

    private val STOP_WORDS_FOR_SIMILARITY = setOf(
        "a", "an", "the", "to", "of", "in", "on", "at", "for", "with", "by", "from",
        "as", "or", "and", "something", "someone", "somebody", "anything", "one"
    )

    private val PHRASAL_PARTICLES = setOf(
        "at", "after", "for", "up", "down", "out", "in", "on", "off", "over",
        "into", "with", "about", "through", "back", "away", "around", "by", "to",
        "from", "of", "against", "along", "across", "behind", "between", "beyond",
        "under", "onto", "towards", "within", "without", "ahead", "apart", "aside"
    )

    private val TECHNICAL_LABELS = setOf(
        "فني", "حوسبة", "أعمال ومالية", "قانون", "طب", "رياضة", "نحو ولغة", "رياضيات", "بحري", "سياسة", "عامية", "لهجة"
    )

    private val SPECIALIZED_DOMAIN_DEF_CLUES = listOf(
        "computer program", "execute a computer", "computing", "software", "algorithm",
        "database", "programming", "candidate in an election", "in an election",
        "baseball", "cricket", "inning", "wicket", "touchdown", "basketball",
        "stocking", "hosiery", "pantyhose", "nautical", "heraldry", "lawsuit",
        "plaintiff", "defendant", "anatomy", "chromosome", "grammar", "linguistics"
    )

    private val FIGURATIVE_LABELS = setOf("مجازي", "اصطلاحي")
    private val ARCHAIC_OR_RARE_LABELS = setOf("قديم", "نادر")
    private val VULGAR_OFFENSIVE_LABELS = setOf(
        "بذيء", "مبتذل", "مسيء", "ازدرائي", "نابي", "تحقيري",
        "vulgar", "offensive", "derogatory", "pejorative", "slur", "profanity"
    )
    private val VULGAR_DEF_REGEX = Regex(
        "\\((?:vulgar|offensive|derogatory|pejorative|slang,\\s*vulgar|taboo|profanity)\\)|\\b(?:ethnic slur|vulgar slang|offensive slang)\\b",
        RegexOption.IGNORE_CASE
    )

    fun isVulgarOrOffensive(sense: SenseItem): Boolean {
        if (sense.usageLabels.any { it.trim().lowercase(Locale.US) in VULGAR_OFFENSIVE_LABELS || it.trim() in VULGAR_OFFENSIVE_LABELS }) {
            return true
        }
        return VULGAR_DEF_REGEX.containsMatchIn(sense.definition)
    }

    fun isSpecializedDomainSense(sense: SenseItem): Boolean {
        if (sense.isTechnical) return true
        if (sense.usageLabels.any { it in TECHNICAL_LABELS || it == "عامية" }) return true
        val lower = sense.definition.lowercase(Locale.US)
        if (SPECIALIZED_DOMAIN_DEF_CLUES.any { it in lower }) return true
        return false
    }

    fun posPriority(pos: String): Int =
        POS_PRIORITY[pos.trim().lowercase(Locale.US)] ?: 50

    private val LEADING_PAREN_REGEX = Regex("^\\(([^)]{1,64})\\)\\s+")

    /**
     * Deduplicates similar definitions within the same POS while merging examples, synonyms,
     * antonyms, labels, and curated Arabic meanings, then ranks senses by practical utility.
     */
    fun dedupAndRankSenses(raw: List<SenseItem>): List<SenseItem> {
        if (raw.isEmpty()) return emptyList()

        val groupedByPos = LinkedHashMap<String, MutableList<SenseItem>>()
        val exactNormIndexByPos = LinkedHashMap<String, HashMap<String, Int>>()
        val tokensByPos = LinkedHashMap<String, MutableList<Set<String>>>()
        val tokenPostingsByPos = LinkedHashMap<String, HashMap<String, MutableList<Int>>>()

        for (sense in raw) {
            val cleanDef = collapseWhitespaceFast(sense.definition)
            if (cleanDef.length < 3) continue
            if (InflectionFormHelper.isFormOfGloss(cleanDef)) continue
            val baseSense = if (cleanDef === sense.definition) sense else sense.copy(definition = cleanDef)
            val enriched = enrichSenseMetadata(baseSense)
            val posKey = enriched.partOfSpeech.lowercase(Locale.US).ifBlank { "word" }
            val bucket = groupedByPos.getOrPut(posKey) { ArrayList() }
            val exactIndex = exactNormIndexByPos.getOrPut(posKey) { HashMap() }
            val bucketTokens = tokensByPos.getOrPut(posKey) { ArrayList() }
            val postings = tokenPostingsByPos.getOrPut(posKey) { HashMap() }

            val (candNorm, candTokens) = normalizeAndTokenizeFast(enriched.definition)

            val matchIdx = findDuplicateIndexFast(
                existing = bucket,
                exactIndex = exactIndex,
                existingTokens = bucketTokens,
                postings = postings,
                candidate = enriched,
                candNorm = candNorm,
                candTokens = candTokens
            )
            if (matchIdx >= 0) {
                bucket[matchIdx] = mergeTwoSenses(bucket[matchIdx], enriched)
            } else {
                val newIdx = bucket.size
                bucket.add(enriched)
                bucketTokens.add(candTokens)
                if (enriched.headwordVariant.isNullOrBlank()) {
                    exactIndex.putIfAbsent(candNorm, newIdx)
                }
                for (tok in candTokens) {
                    val list = postings.getOrPut(tok) { ArrayList(2) }
                    if (list.size < 16) list.add(newIdx)
                }
            }
        }

        val sortedGroups = groupedByPos.entries.sortedBy { posPriority(it.key) }
        val result = ArrayList<SenseItem>(raw.size)
        for ((_, list) in sortedGroups) {
            val ranked = list.sortedByDescending { scoreSense(it) }
            result.addAll(ranked)
        }
        return result
    }

    fun groupAndNumberPosGroups(
        senses: List<SenseItem>,
        posArabicMapper: (String) -> String
    ): List<PosSenseGroup> {
        if (senses.isEmpty()) return emptyList()
        return senses
            .groupBy { it.partOfSpeech.lowercase(Locale.US).ifBlank { "word" } }
            .entries
            .sortedWith(Comparator { a, b ->
                val aIsVerb = a.key.contains("verb")
                val bIsVerb = b.key.contains("verb")
                if (aIsVerb && !bIsVerb) -1
                else if (!aIsVerb && bIsVerb) 1
                else posPriority(a.key).compareTo(posPriority(b.key))
            })
            .map { (posKey, list) ->
                val renumbered = list.mapIndexed { idx, s -> s.copy(index = idx + 1) }
                PosSenseGroup(
                    partOfSpeech = posKey,
                    partOfSpeechArabic = posArabicMapper(posKey),
                    senses = renumbered
                )
            }
    }

    private fun enrichSenseMetadata(sense: SenseItem): SenseItem {
        val startsWithParen = sense.definition.startsWith('(')
        if (!startsWithParen && sense.usageLabels.isEmpty()) {
            val note = sense.usageNote?.takeIf { it.isNotBlank() } ?: when {
                sense.isFigurative -> "معنى مجازي أو اصطلاحي يختلف عن المعنى الحرفي"
                else -> null
            }
            return if (note == sense.usageNote) sense else sense.copy(usageNote = note)
        }

        val labels = LinkedHashSet(sense.usageLabels)
        val defLower = if (startsWithParen) sense.definition.lowercase(Locale.US) else ""

        // Check explicit parenthetical qualifiers inside the definition itself (not guessing prose)
        val leadingParen = if (startsWithParen) {
            LEADING_PAREN_REGEX.find(sense.definition)
        } else null
        if (leadingParen != null) {
            val inner = leadingParen.groupValues[1].lowercase(Locale.US)
            if (inner.contains("figurative")) labels.add("مجازي")
            if (inner.contains("idiomatic")) labels.add("اصطلاحي")
            if (inner.contains("vulgar")) labels.add("بذيء")
            if (inner.contains("offensive") || inner.contains("derogatory") || inner.contains("pejorative") || inner.contains("slur")) labels.add("مسيء")
            if (inner.contains("slang")) labels.add("عامية")
            if (inner.contains("comput") || inner.contains("software") || inner.contains("programming")) labels.add("حوسبة")
            if (inner.contains("finance") || inner.contains("business") || inner.contains("economics")) labels.add("أعمال ومالية")
            if (inner.contains("law") || inner.contains("legal")) labels.add("قانون")
            if (inner.contains("med") || inner.contains("anatomy")) labels.add("طب")
            if (inner.contains("sport") || inner.contains("baseball") || inner.contains("cricket")) labels.add("رياضة")
            if (inner.contains("grammar")) labels.add("نحو ولغة")
            if (inner.contains("archaic") || inner.contains("obsolete") || inner.contains("dated")) labels.add("قديم")
        }

        val isFig = sense.isFigurative || labels.any { it in FIGURATIVE_LABELS } ||
            defLower.startsWith("(figuratively)") || defLower.startsWith("(figurative)")
        val defLowerAll = sense.definition.lowercase(Locale.US)
        val isTech = sense.isTechnical || labels.any { it in TECHNICAL_LABELS } ||
            SPECIALIZED_DOMAIN_DEF_CLUES.any { it in defLowerAll }

        val note = sense.usageNote?.takeIf { it.isNotBlank() } ?: buildUsageNoteFromLabels(
            labels = labels,
            isFigurative = isFig,
            isTechnical = isTech
        )

        return sense.copy(
            usageLabels = labels.toList(),
            isFigurative = isFig,
            isTechnical = isTech,
            usageNote = note
        )
    }

    private fun buildUsageNoteFromLabels(
        labels: Set<String>,
        isFigurative: Boolean,
        isTechnical: Boolean
    ): String? {
        val techDomains = labels.filter { it in TECHNICAL_LABELS }
        return when {
            labels.any { it in VULGAR_OFFENSIVE_LABELS } -> "تعبير بذيء أو مسيء يُنصح بتجنبه في السياقات الرسمية"
            isFigurative && techDomains.isNotEmpty() -> "استخدام مجازي ضمن مجال: ${techDomains.joinToString("، ")}"
            techDomains.isNotEmpty() -> "مصطلح متخصص (${techDomains.joinToString("، ")})"
            isFigurative -> "معنى مجازي أو اصطلاحي يختلف عن المعنى الحرفي"
            "قديم" in labels -> "استخدام قديم أو قليل الشيوع حالياً"
            "عامية" in labels -> "تعبير عامي شائع في المحادثات غير الرسمية"
            else -> null
        }
    }

    private fun findDuplicateIndexFast(
        existing: List<SenseItem>,
        exactIndex: HashMap<String, Int>,
        existingTokens: List<Set<String>>,
        postings: HashMap<String, MutableList<Int>>,
        candidate: SenseItem,
        candNorm: String,
        candTokens: Set<String>
    ): Int {
        if (candidate.headwordVariant.isNullOrBlank()) {
            exactIndex[candNorm]?.let { idx ->
                val prev = existing[idx]
                if (prev.headwordVariant.isNullOrBlank()) return idx
            }
        }
        if (candTokens.size < 3 || candNorm.isBlank()) {
            if (!candidate.headwordVariant.isNullOrBlank()) {
                for (i in existing.indices) {
                    val prev = existing[i]
                    if (!prev.headwordVariant.isNullOrBlank() && prev.headwordVariant != candidate.headwordVariant) continue
                    if (normalizeDefForDedup(prev.definition) == candNorm) return i
                }
            }
            return -1
        }
        val candSize = candTokens.size
        // Pigeonhole principle: for |A ∩ B| / |A ∪ B| >= 0.80, at least 1 out of floor(0.2 * |A|) + 1 tokens must match.
        val probeCount = (candSize / 5) + 1
        val seenCandidates = HashSet<Int>(8)
        var probesLeft = probeCount
        // Pick rarest tokens via linear scan without sorting allocations
        val picked = HashSet<String>(probeCount)
        while (probesLeft > 0) {
            var bestTok: String? = null
            var bestSize = Int.MAX_VALUE
            for (tok in candTokens) {
                if (tok in picked) continue
                val sz = postings[tok]?.size ?: 0
                if (sz < bestSize) {
                    bestSize = sz
                    bestTok = tok
                    if (sz == 0) break
                }
            }
            if (bestTok == null) break
            picked.add(bestTok)
            probesLeft--
            val postingList = postings[bestTok] ?: continue
            for (idx in postingList) {
                if (!seenCandidates.add(idx)) continue
                val prev = existing[idx]
                if (!prev.headwordVariant.isNullOrBlank() &&
                    !candidate.headwordVariant.isNullOrBlank() &&
                    prev.headwordVariant != candidate.headwordVariant
                ) {
                    continue
                }
                val prevTokens = existingTokens[idx]
                val prevSize = prevTokens.size
                if (prevSize < 3) continue
                val minSize = if (candSize < prevSize) candSize else prevSize
                val maxSize = if (candSize > prevSize) candSize else prevSize
                if (minSize.toFloat() / maxSize.toFloat() < 0.80f) continue

                var intersection = 0
                val (smaller, larger) = if (candSize <= prevSize) candTokens to prevTokens else prevTokens to candTokens
                for (tok in smaller) {
                    if (tok in larger) intersection++
                }
                val union = candSize + prevSize - intersection
                if (union > 0 && intersection.toFloat() / union.toFloat() >= 0.80f) {
                    return idx
                }
            }
        }
        return -1
    }

    private fun mergeTwoSenses(primary: SenseItem, secondary: SenseItem): SenseItem {
        val keepPrimaryDef = sourcePreference(primary.source) >= sourcePreference(secondary.source)
        val primaryAr = primary.definitionArabic?.trim().orEmpty()
        val secondaryAr = secondary.definitionArabic?.trim().orEmpty()
        val bestArabic = when {
            primaryAr.isNotEmpty() && !primary.definitionArabicIsMachine &&
                secondaryAr.isNotEmpty() && !secondary.definitionArabicIsMachine ->
                mergeDistinctArabicMeanings(primaryAr, secondaryAr)
            primaryAr.isNotEmpty() && !primary.definitionArabicIsMachine -> primaryAr
            secondaryAr.isNotEmpty() && !secondary.definitionArabicIsMachine -> secondaryAr
            primaryAr.isNotEmpty() && secondaryAr.isNotEmpty() ->
                mergeDistinctArabicMeanings(primaryAr, secondaryAr)
            primaryAr.isNotEmpty() -> primaryAr
            else -> secondary.definitionArabic
        }
        val bestArabicIsMachine = when {
            primaryAr.isNotEmpty() && !primary.definitionArabicIsMachine -> false
            secondaryAr.isNotEmpty() && !secondary.definitionArabicIsMachine -> false
            bestArabic.isNullOrBlank() -> false
            else -> primary.definitionArabicIsMachine && secondary.definitionArabicIsMachine
        }

        val mergedExamples = (primary.examples + secondary.examples).distinct().take(3)
        val mergedExTrans = primary.exampleTranslations + secondary.exampleTranslations
        val mergedExIsMachine = primary.exampleIsMachine + secondary.exampleIsMachine
        val mergedExAudio = primary.exampleAudioUrls + secondary.exampleAudioUrls
        val mergedSyns = (primary.synonyms + secondary.synonyms).distinct().take(50)
        val mergedAnts = (primary.antonyms + secondary.antonyms).distinct().take(50)
        val mergedLabels = (primary.usageLabels + secondary.usageLabels).distinct()
        val bestExpAr = primary.explanationArabic?.takeIf { it.isNotBlank() }
            ?: secondary.explanationArabic?.takeIf { it.isNotBlank() }

        return primary.copy(
            definition = if (keepPrimaryDef) primary.definition else secondary.definition,
            definitionArabic = bestArabic,
            explanationArabic = bestExpAr,
            definitionArabicIsMachine = bestArabicIsMachine,
            examples = mergedExamples,
            exampleTranslations = mergedExTrans,
            exampleIsMachine = mergedExIsMachine,
            exampleAudioUrls = mergedExAudio,
            synonyms = mergedSyns,
            antonyms = mergedAnts,
            usageLabels = mergedLabels,
            spellingVariantLabel = primary.spellingVariantLabel ?: secondary.spellingVariantLabel,
            otherSpellingWord = primary.otherSpellingWord ?: secondary.otherSpellingWord,
            usageNote = primary.usageNote ?: secondary.usageNote,
            headwordVariant = primary.headwordVariant ?: secondary.headwordVariant,
            isFigurative = primary.isFigurative || secondary.isFigurative,
            isTechnical = primary.isTechnical || secondary.isTechnical
        )
    }

    private fun scoreSense(sense: SenseItem): Int {
        var score = 100
        // Source weight: curated human-backed dictionary sources score higher
        score += when (sense.source) {
            SenseSource.OFFLINE_PACK -> 35
            SenseSource.FREE_DICTIONARY -> 28
            SenseSource.WIKTIONARY -> 24
            SenseSource.WORDNET -> 16
        }
        // Curated Arabic translation boosts fundamental/core senses
        if (!sense.definitionArabic.isNullOrBlank() && !sense.definitionArabicIsMachine) {
            score += 22
        }
        // Everyday senses get a strong priority boost over specialized domain senses (computing, politics, baseball...) and archaic/rare senses
        if (!isSpecializedDomainSense(sense) &&
            !sense.isRareOrArchaic &&
            sense.usageLabels.none { it in ARCHAIC_OR_RARE_LABELS } &&
            !isVulgarOrOffensive(sense)
        ) {
            score += 45
        }
        // Preserve early dictionary order bonus (first core Wiktionary/FreeDict senses stay ahead)
        score += maxOf(0, 14 - sense.index)

        // Examples and synonyms indicate well-established everyday senses
        if (sense.examples.isNotEmpty()) score += 10
        if (sense.synonyms.isNotEmpty()) score += 6

        // Ranking order: everyday (0 penalty) > figurative (-18) > specialized/technical (-60) > archaic/rare (-90) > vulgar/offensive (-500)
        if (sense.isFigurative) score -= 18
        if (sense.isTechnical || isSpecializedDomainSense(sense)) score -= 60
        if (sense.usageLabels.any { it in ARCHAIC_OR_RARE_LABELS } || sense.isRareOrArchaic) score -= 90
        if (isVulgarOrOffensive(sense)) score -= 500
        if (sense.spellingVariantLabel != null) score -= 50

        // Penalize very long esoteric glosses or cross-references ("Alternative form of...")
        val lower = sense.definition.lowercase(Locale.US)
        if (lower.startsWith("alternative form of") ||
            lower.startsWith("alternative spelling of") ||
            lower.startsWith("archaic ") ||
            lower.startsWith("obsolete ") ||
            lower.startsWith("eye dialect")
        ) {
            score -= 65
        }
        if (sense.definition.length in 10..110) score += 6
        return score
    }

    private fun sourcePreference(src: SenseSource): Int = when (src) {
        SenseSource.FREE_DICTIONARY -> 4
        SenseSource.OFFLINE_PACK -> 3
        SenseSource.WIKTIONARY -> 2
        SenseSource.WORDNET -> 1
    }

    private fun collapseWhitespaceFast(input: String): String {
        val len = input.length
        if (len == 0) return ""
        var start = 0
        while (start < len && input[start].isWhitespace()) start++
        var end = len
        while (end > start && input[end - 1].isWhitespace()) end--
        if (start >= end) return ""

        // Fast scan: check if trimming alone suffices (no double/non-space whitespace)
        var needsCollapse = false
        var prevSpace = false
        var i = start
        while (i < end) {
            val ch = input[i]
            if (ch.isWhitespace()) {
                if (ch != ' ' || prevSpace) {
                    needsCollapse = true
                    break
                }
                prevSpace = true
            } else {
                prevSpace = false
            }
            i++
        }
        if (!needsCollapse) {
            return if (start == 0 && end == len) input else input.substring(start, end)
        }
        val sb = StringBuilder(end - start)
        prevSpace = false
        i = start
        while (i < end) {
            val ch = input[i]
            if (ch.isWhitespace()) {
                if (!prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                sb.append(ch)
                prevSpace = false
            }
            i++
        }
        return sb.toString()
    }

    private fun normalizeDefForDedup(def: String): String {
        val startOffset = skipLeadingParenIndex(def)
        val sb = StringBuilder(def.length - startOffset)
        var prevSpace = true
        for (i in startOffset until def.length) {
            val ch = def[i]
            val normCh = when (ch) {
                in 'A'..'Z' -> (ch.code + 32).toChar()
                in 'a'..'z', in '0'..'9', in '\u0621'..'\u064A' -> ch
                else -> ' '
            }
            if (normCh == ' ') {
                if (!prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                sb.append(normCh)
                prevSpace = false
            }
        }
        val n = sb.length
        if (n > 0 && sb[n - 1] == ' ') sb.setLength(n - 1)
        return sb.toString()
    }

    private fun normalizeAndTokenizeFast(def: String): Pair<String, Set<String>> {
        val startOffset = skipLeadingParenIndex(def)
        val normSb = StringBuilder(def.length - startOffset)
        val tokSb = StringBuilder(16)
        val tokens = HashSet<String>(8)
        var prevSpace = true

        for (i in startOffset until def.length) {
            val ch = def[i]
            val normCh = when (ch) {
                in 'A'..'Z' -> (ch.code + 32).toChar()
                in 'a'..'z', in '0'..'9', in '\u0621'..'\u064A' -> ch
                else -> ' '
            }
            if (normCh == ' ') {
                if (!prevSpace) {
                    normSb.append(' ')
                    prevSpace = true
                }
                if (tokSb.length >= 3 || hasAsciiDigit(tokSb)) {
                    val tok = tokSb.toString()
                    if (tok !in STOP_WORDS_FOR_SIMILARITY) tokens.add(tok)
                }
                tokSb.setLength(0)
            } else {
                normSb.append(normCh)
                tokSb.append(normCh)
                prevSpace = false
            }
        }
        if (tokSb.length >= 3 || hasAsciiDigit(tokSb)) {
            val tok = tokSb.toString()
            if (tok !in STOP_WORDS_FOR_SIMILARITY) tokens.add(tok)
        }
        val n = normSb.length
        if (n > 0 && normSb[n - 1] == ' ') normSb.setLength(n - 1)
        return normSb.toString() to tokens
    }

    private fun hasAsciiDigit(sb: StringBuilder): Boolean {
        for (i in 0 until sb.length) {
            if (sb[i] in '0'..'9') return true
        }
        return false
    }

    private fun skipLeadingParenIndex(def: String): Int {
        if (!def.startsWith('(')) return 0
        val close = def.indexOf(')')
        if (close in 1..49) {
            var idx = close + 1
            while (idx < def.length && def[idx].isWhitespace()) idx++
            return idx
        }
        return 0
    }

    /**
     * Classifies a multi-word English phrase as PHRASAL_VERB, IDIOM, or COMPOUND.
     */
    fun classifyEnglishPhrase(
        phrase: String,
        headword: String,
        explicitPhrasals: Set<String> = emptySet(),
        explicitIdioms: Set<String> = emptySet()
    ): String {
        val lower = phrase.trim().lowercase(Locale.US)
        val headLower = headword.trim().lowercase(Locale.US)
        if (lower in explicitIdioms) return "IDIOM"
        if (lower in explicitPhrasals) return "PHRASAL_VERB"

        val words = lower.split(Regex("\\s+"))
        if (words.size in 2..3 && words.first() == headLower && words.drop(1).all { it in PHRASAL_PARTICLES }) {
            return "PHRASAL_VERB"
        }
        if (words.size >= 3 && words.first() == headLower && words.getOrNull(1) in PHRASAL_PARTICLES) {
            return "PHRASAL_VERB"
        }
        // Verb + particle pattern even when headword differs slightly (or adverb + particle)
        if (words.size in 2..3 && words.last() in PHRASAL_PARTICLES && words.size == 2) {
            return "PHRASAL_VERB"
        }
        // Longer figurative phrases/sayings are idioms
        if (words.size >= 4) return "IDIOM"
        return "COMPOUND"
    }

    /**
     * Produces a clear grammatical structure hint for phrasal verbs (e.g., "run out of + [noun]").
     */
    fun inferGrammarStructure(phrase: String, category: String): String? {
        if (category != "PHRASAL_VERB") return null
        val lower = phrase.trim().lowercase(Locale.US)
        val words = lower.split(Regex("\\s+"))
        if (words.size < 2) return null
        return when {
            words.size >= 3 && words.last() in setOf("of", "to", "with", "for", "from", "on", "in", "into", "about") ->
                "$lower + [اسم / ضمير]"
            words.last() in setOf("into", "across", "after", "against", "through") ->
                "$lower + [شخص / شيء]"
            else -> "$lower (فعل مركب)"
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun formatPosBadgeLabel(
        partOfSpeech: String,
        partOfSpeechArabic: String,
        language: AppLanguage = AppLanguage.ENGLISH
    ): String {
        val rawKey = partOfSpeech.trim().lowercase(Locale.US)
        val posKey = when (rawKey) {
            "فعل" -> "verb"
            "اسم" -> "noun"
            "صفة" -> "adjective"
            "ظرف" -> "adverb"
            "حرف جر" -> "preposition"
            "ضمير" -> "pronoun"
            "أداة ربط" -> "conjunction"
            "صيغة تعجب" -> "interjection"
            "محدد" -> "determiner"
            "أداة" -> "particle"
            "عدد" -> "numeral"
            "تعبير اصطلاحي" -> "idiom"
            "تعبير مركب", "صفة مركبة" -> "compound adjective"
            "اسم مركب" -> "compound noun"
            "فعل مركب" -> "phrasal verb"
            "عبارة" -> "phrase"
            "مَثَل", "مثل" -> "proverb"
            "كلمة" -> "word"
            else -> rawKey
        }
        return when (posKey) {
            "verb" -> "Verb"
            "noun" -> "Noun"
            "adjective" -> "Adjective"
            "adverb" -> "Adverb"
            "preposition" -> "Preposition"
            "pronoun" -> "Pronoun"
            "conjunction" -> "Conjunction"
            "interjection", "exclamation" -> "Interjection"
            "determiner" -> "Determiner"
            "particle" -> "Particle"
            "numeral" -> "Numeral"
            "compound adjective", "compound_adjective" -> "Compound adjective"
            "compound noun", "compound_noun" -> "Compound noun"
            "phrasal verb", "phrasal_verb" -> "Phrasal verb"
            "idiom" -> "Idiom"
            "phrase" -> "Phrase"
            "proverb" -> "Proverb"
            "word" -> "Word"
            else -> posKey.replaceFirstChar { it.titlecase(Locale.US) }.ifBlank { "Word" }
        }
    }

    /**
     * Builds POS-grouped quick meanings for the top HeadwordCard (both EN->AR and AR->EN).
     * Combines sense meanings per grammatical role and merges unique machine translations
     * into the primary POS group without disturbing lower PosGroupCard sections.
     */
    fun extractPosHeadwordMeanings(
        entry: WordEntry,
        maxPerPos: Int = Int.MAX_VALUE,
        language: AppLanguage = AppLanguage.ENGLISH
    ): List<PosHeadwordMeanings> {
        if (entry.isArabicWord && entry.shortEnglishEquivalents.isNotEmpty()) {
            val primaryPos = entry.posGroups.firstOrNull()?.partOfSpeech?.ifBlank { "verb" } ?: "verb"
            val primaryPosAr = entry.posGroups.firstOrNull()?.partOfSpeechArabic?.ifBlank { "فعل" } ?: "فعل"
            val cleanEquivs = entry.shortEnglishEquivalents
                .mapNotNull { SentenceVerificationGate.sanitizeWiktionaryArabicInflectionText(it) }
                .distinctBy { it.lowercase(Locale.US) }
                .take(minOf(6, maxPerPos))
            if (cleanEquivs.isNotEmpty()) {
                return listOf(
                    PosHeadwordMeanings(
                        partOfSpeech = primaryPos,
                        partOfSpeechArabic = primaryPosAr,
                        posBadgeLabel = formatPosBadgeLabel(primaryPos, primaryPosAr, language),
                        meanings = cleanEquivs,
                        isMachineOnly = false
                    )
                )
            }
        }
        if (entry.posGroups.isEmpty() || maxPerPos <= 0) return emptyList()
        val isTargetArabic = !entry.isArabicWord

        data class MutablePosBucket(
            val partOfSpeech: String,
            val partOfSpeechArabic: String,
            val keyToValue: LinkedHashMap<String, String> = LinkedHashMap(),
            var hasHuman: Boolean = false,
            var hasMachine: Boolean = false
        )

        val buckets = ArrayList<MutablePosBucket>(entry.posGroups.size)

        for (group in entry.posGroups) {
            val bucket = MutablePosBucket(
                partOfSpeech = group.partOfSpeech,
                partOfSpeechArabic = group.partOfSpeechArabic
            )
            // First pass: human/dictionary meanings, second pass: machine-translated sense meanings
            val orderedSenses = group.senses.sortedBy { if (it.definitionArabicIsMachine) 1 else 0 }
            for (sense in orderedSenses) {
                val rawGloss = sense.definitionArabic?.trim().orEmpty()
                if (rawGloss.isEmpty()) continue
                val pieces = splitConciseGlosses(rawGloss, isTargetArabic)
                for (piece in pieces) {
                    val sanitized = if (entry.isArabicWord) {
                        SentenceVerificationGate.sanitizeWiktionaryArabicInflectionText(piece) ?: continue
                    } else {
                        piece
                    }
                    val key = meaningDedupKey(sanitized, isTargetArabic)
                    if (key.isEmpty()) continue
                    val existing = bucket.keyToValue[key]
                    if (existing == null) {
                        if (bucket.keyToValue.size >= maxPerPos) break
                        bucket.keyToValue[key] = sanitized
                    } else if (isTargetArabic &&
                        !ArabicTextUtils.hasArabicDiacritics(existing) &&
                        ArabicTextUtils.hasArabicDiacritics(sanitized)
                    ) {
                        bucket.keyToValue[key] = sanitized
                    }
                    if (sense.definitionArabicIsMachine) {
                        bucket.hasMachine = true
                    } else {
                        bucket.hasHuman = true
                    }
                }
                if (bucket.keyToValue.size >= maxPerPos) break
            }
            buckets.add(bucket)
        }

        // Merge machine translations into primary POS group (preserving exact translation if not already present)
        val primaryBucket = buckets.firstOrNull { it.keyToValue.isNotEmpty() } ?: buckets.firstOrNull()
        if (primaryBucket != null && entry.machineTranslations.isNotEmpty()) {
            val allExistingKeys = buckets.flatMapTo(HashSet()) { it.keyToValue.keys }
            for (mt in entry.machineTranslations) {
                val pieces = splitConciseGlosses(mt, isTargetArabic)
                for (piece in pieces) {
                    val sanitized = if (entry.isArabicWord) {
                        SentenceVerificationGate.sanitizeWiktionaryArabicInflectionText(piece) ?: continue
                    } else {
                        piece
                    }
                    val key = meaningDedupKey(sanitized, isTargetArabic)
                    if (key.isNotEmpty() && key !in allExistingKeys && primaryBucket.keyToValue.size < maxPerPos) {
                        primaryBucket.keyToValue[key] = sanitized
                        allExistingKeys.add(key)
                        primaryBucket.hasMachine = true
                    }
                }
            }
        }

        return buckets.mapNotNull { b ->
            if (b.keyToValue.isEmpty()) return@mapNotNull null
            PosHeadwordMeanings(
                partOfSpeech = b.partOfSpeech,
                partOfSpeechArabic = b.partOfSpeechArabic,
                posBadgeLabel = formatPosBadgeLabel(b.partOfSpeech, b.partOfSpeechArabic, language),
                meanings = b.keyToValue.values.toList(),
                isMachineOnly = !b.hasHuman && b.hasMachine
            )
        }
    }

    private fun splitConciseGlosses(raw: String, isTargetArabic: Boolean): List<String> {
        val trimmed = collapseWhitespaceFast(raw)
        if (trimmed.isEmpty()) return emptyList()
        val parts = ArrayList<String>()
        val current = StringBuilder()
        var parenDepth = 0
        for (ch in trimmed) {
            when (ch) {
                '(', '（', '[' -> {
                    parenDepth++
                    current.append(ch)
                }
                ')', '）', ']' -> {
                    if (parenDepth > 0) parenDepth--
                    current.append(ch)
                }
                ';', '؛' -> {
                    if (parenDepth == 0) {
                        val candidate = current.toString().trim().trim('.', ',', '،', ';', '؛')
                        if (candidate.length >= 2) parts.add(candidate)
                        current.setLength(0)
                    } else {
                        current.append(ch)
                    }
                }
                ',', '،' -> {
                    if (parenDepth == 0 && !isTargetArabic) {
                        val candidate = current.toString().trim().trim('.', ',', '،', ';', '؛')
                        if (candidate.length >= 2) parts.add(candidate)
                        current.setLength(0)
                    } else {
                        current.append(ch)
                    }
                }
                else -> current.append(ch)
            }
        }
        val tail = current.toString().trim().trim('.', ',', '،', ';', '؛')
        if (tail.length >= 2) parts.add(tail)
        return parts
    }

    private fun meaningDedupKey(text: String, isTargetArabic: Boolean): String {
        val cleaned = collapseWhitespaceFast(text)
        if (cleaned.isEmpty()) return ""
        return if (isTargetArabic) {
            ArabicTextUtils.normalizeArabicForMatching(cleaned).lowercase(Locale.US)
        } else {
            cleaned.lowercase(Locale.US)
        }
    }

    fun abbreviatePosTag(pos: String): String {
        return when (pos.trim().lowercase(Locale.US)) {
            "verb", "فعل" -> "v."
            "noun", "اسم" -> "n."
            "adjective", "صفة" -> "adj."
            "adverb", "ظرف" -> "adv."
            "preposition", "حرف جر" -> "prep."
            "conjunction", "أداة ربط" -> "conj."
            "pronoun", "ضمير" -> "pron."
            "interjection", "exclamation", "صيغة تعجب" -> "interj."
            "determiner", "محدد" -> "det."
            "particle", "أداة" -> "part."
            "numeral", "عدد" -> "num."
            "idiom", "تعبير اصطلاحي" -> "idiom"
            "phrase", "عبارة" -> "phr."
            "proverb", "مَثَل", "مثل" -> "prov."
            "", "word", "كلمة" -> ""
            else -> pos.trim().lowercase(Locale.US).take(4) + "."
        }
    }

    /**
     * Formats meanings grouped by part of speech separated by "؛"
     * preserving all meanings unless an explicit maxLength cap is requested.
     */
    fun buildPosPreviewString(
        posGroups: List<PosSenseGroup>,
        isArabicHeadword: Boolean = false,
        maxLength: Int = Int.MAX_VALUE
    ): String {
        if (posGroups.isEmpty()) return ""
        val isTargetArabic = !isArabicHeadword
        val sections = ArrayList<String>(posGroups.size)

        for (group in posGroups) {
            val abbr = abbreviatePosTag(group.partOfSpeech)
            val seenKeys = HashSet<String>()
            val glosses = ArrayList<String>()
            val orderedSenses = group.senses.sortedBy { if (it.definitionArabicIsMachine) 1 else 0 }
            for (sense in orderedSenses) {
                val rawGloss = sense.definitionArabic?.takeIf { it.isNotBlank() }
                    ?: if (isArabicHeadword) sense.definition else ""
                if (rawGloss.isBlank()) continue
                val parts = splitConciseGlosses(rawGloss, isTargetArabic)
                for (p in parts) {
                    val k = meaningDedupKey(p, isTargetArabic)
                    if (k.isNotEmpty() && seenKeys.add(k)) {
                        glosses.add(p)
                    }
                }
            }
            if (glosses.isNotEmpty()) {
                val joined = glosses.joinToString("؛ ")
                sections.add(if (abbr.isNotEmpty()) "$abbr $joined" else joined)
            }
            if (maxLength < Int.MAX_VALUE && sections.sumOf { it.length } >= maxLength) break
        }
        val combined = sections.joinToString("؛ ")
        return if (maxLength < Int.MAX_VALUE) combined.take(maxLength) else combined
    }

    fun buildPosPreviewFromEntry(entry: WordEntry, maxLength: Int = Int.MAX_VALUE): String {
        val fromGroups = buildPosPreviewString(entry.posGroups, entry.isArabicWord, maxLength)
        if (fromGroups.isNotBlank()) return fromGroups
        if (entry.machineTranslations.isNotEmpty()) {
            val combined = entry.machineTranslations.joinToString("؛ ")
            return if (maxLength < Int.MAX_VALUE) combined.take(maxLength) else combined
        }
        val fallback = entry.posGroups.firstOrNull()?.senses?.firstOrNull()?.definition.orEmpty()
        return if (maxLength < Int.MAX_VALUE) fallback.take(maxLength) else fallback
    }

    /**
     * Caps a POS-grouped preview string to at most [maxMeanings] glosses separated by "؛",
     * appending "..." when truncated.
     */
    fun capPosPreviewMeanings(preview: String, maxMeanings: Int = 6): String {
        val trimmed = preview.trim()
        if (trimmed.isEmpty() || maxMeanings <= 0) return ""
        val splitRegex = Regex("؛\\s+(?=(?:v\\.|n\\.|adj\\.|adv\\.|prep\\.|conj\\.|pron\\.|interj\\.|det\\.|part\\.|num\\.|idiom\\s|phr\\.|prov\\.))")
        val leadTagRegex = Regex("^((?:v\\.|n\\.|adj\\.|adv\\.|prep\\.|conj\\.|pron\\.|interj\\.|det\\.|part\\.|num\\.|idiom|phr\\.|prov\\.)\\s*)(.*)$")

        val segments = trimmed.split(splitRegex).map { it.trim() }.filter { it.isNotEmpty() }
        val resultSegments = ArrayList<String>(segments.size)
        var usedCount = 0
        var wasTruncated = false

        for (seg in segments) {
            if (usedCount >= maxMeanings) {
                wasTruncated = true
                break
            }
            val match = leadTagRegex.find(seg)
            val tag = match?.groupValues?.get(1)?.trim().orEmpty()
            val body = match?.groupValues?.get(2)?.trim() ?: seg
            val glosses = body.split('؛', ';').map { it.trim() }.filter { it.isNotEmpty() }
            if (glosses.isEmpty()) continue

            val remainingBudget = maxMeanings - usedCount
            val kept = if (glosses.size > remainingBudget) {
                wasTruncated = true
                glosses.take(remainingBudget)
            } else {
                glosses
            }
            usedCount += kept.size
            val joined = kept.joinToString("؛ ")
            resultSegments.add(if (tag.isNotEmpty()) "$tag $joined" else joined)
        }

        val combined = resultSegments.joinToString("؛ ")
        return if (wasTruncated && combined.isNotEmpty() && !combined.endsWith("...")) {
            "$combined..."
        } else {
            combined
        }
    }

    private fun mergeDistinctArabicMeanings(first: String, second: String): String {
        val maxGlosses = 24
        val seen = LinkedHashMap<String, String>()
        for (raw in listOf(first, second)) {
            for (part in splitConciseGlosses(raw, isTargetArabic = true)) {
                val key = meaningDedupKey(part, isTargetArabic = true)
                if (key.isEmpty()) continue
                val existing = seen[key]
                if (existing == null) {
                    if (seen.size >= maxGlosses) break
                    seen[key] = part
                } else if (!ArabicTextUtils.hasArabicDiacritics(existing) &&
                    ArabicTextUtils.hasArabicDiacritics(part)
                ) {
                    seen[key] = part
                }
            }
            if (seen.size >= maxGlosses) break
        }
        return if (seen.isEmpty()) first else seen.values.joinToString("؛ ")
    }
}
