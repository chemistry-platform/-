package com.example.core

import com.example.domain.model.DictionaryDomain
import com.example.domain.model.ExpressionRow
import com.example.domain.model.SenseItem
import com.example.domain.model.TatoebaSentence
import com.example.domain.model.WordEntry
import java.util.Locale

/**
 * Deterministic domain mapping, counting, reliable target-equivalent alignment,
 * and sentence splitting helpers. Never invents domains or unverified alignments.
 */
object DomainCatalog {

    private val TAG_TO_DOMAIN: Map<String, DictionaryDomain> = mapOf(
        "general" to DictionaryDomain.GENERAL,
        "common" to DictionaryDomain.GENERAL,
        "medical" to DictionaryDomain.MEDICAL,
        "medicine" to DictionaryDomain.MEDICAL,
        "anatomy" to DictionaryDomain.MEDICAL,
        "pharmacology" to DictionaryDomain.MEDICAL,
        "pathology" to DictionaryDomain.MEDICAL,
        "surgery" to DictionaryDomain.MEDICAL,
        "clinical" to DictionaryDomain.MEDICAL,
        "physiology" to DictionaryDomain.MEDICAL,
        "cardiology" to DictionaryDomain.MEDICAL,
        "neurology" to DictionaryDomain.MEDICAL,
        "health" to DictionaryDomain.MEDICAL,
        "legal" to DictionaryDomain.LEGAL,
        "law" to DictionaryDomain.LEGAL,
        "jurisprudence" to DictionaryDomain.LEGAL,
        "court" to DictionaryDomain.LEGAL,
        "constitutional" to DictionaryDomain.LEGAL,
        "contract" to DictionaryDomain.LEGAL,
        "politics" to DictionaryDomain.POLITICAL,
        "political" to DictionaryDomain.POLITICAL,
        "diplomacy" to DictionaryDomain.POLITICAL,
        "government" to DictionaryDomain.POLITICAL,
        "parliament" to DictionaryDomain.POLITICAL,
        "election" to DictionaryDomain.POLITICAL,
        "military" to DictionaryDomain.POLITICAL,
        "media" to DictionaryDomain.MEDIA,
        "journalism" to DictionaryDomain.MEDIA,
        "press" to DictionaryDomain.MEDIA,
        "broadcasting" to DictionaryDomain.MEDIA,
        "news" to DictionaryDomain.MEDIA,
        "television" to DictionaryDomain.MEDIA,
        "psychology" to DictionaryDomain.PSYCHOLOGY,
        "psychiatry" to DictionaryDomain.PSYCHOLOGY,
        "cognitive" to DictionaryDomain.PSYCHOLOGY,
        "mental health" to DictionaryDomain.PSYCHOLOGY,
        "behavioral" to DictionaryDomain.PSYCHOLOGY
    )

    private val AR_WORD_SPAN_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+")
    private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?؟؛\\n])\\s+")

    fun domainFromTag(rawTag: String?): DictionaryDomain? {
        val key = rawTag?.trim()?.lowercase(Locale.US)?.removePrefix("#").orEmpty()
        return TAG_TO_DOMAIN[key]
    }

    fun domainsForSense(sense: SenseItem): Set<DictionaryDomain> {
        val out = LinkedHashSet<DictionaryDomain>()
        sense.domains.forEach { raw -> DictionaryDomain.fromKey(raw)?.let(out::add) }
        sense.usageLabels.forEach { raw -> domainFromTag(raw)?.let(out::add) }
        return out
    }

    fun domainForExpression(row: ExpressionRow): DictionaryDomain? {
        return DictionaryDomain.fromKey(row.domain) ?: domainFromTag(row.domain)
    }

    fun domainForExample(ex: TatoebaSentence): DictionaryDomain? {
        return DictionaryDomain.fromKey(ex.domain) ?: domainFromTag(ex.domain)
    }

    /**
     * Computes real counts per canonical domain across senses, expressions, and examples.
     * Returns ONLY domains with count > 0 in canonical display order.
     */
    fun computeNonEmptyDomainCounts(
        entry: WordEntry,
        expressions: List<ExpressionRow> = entry.expressions
    ): List<Pair<DictionaryDomain, Int>> {
        val counts = LinkedHashMap<DictionaryDomain, Int>()
        DictionaryDomain.entries.forEach { counts[it] = 0 }

        entry.posGroups.forEach { group ->
            group.senses.forEach { sense ->
                domainsForSense(sense).forEach { dom ->
                    counts[dom] = (counts[dom] ?: 0) + 1
                }
            }
        }
        expressions.forEach { row ->
            domainForExpression(row)?.let { dom ->
                counts[dom] = (counts[dom] ?: 0) + 1
            }
        }
        entry.tatoebaSentences.forEach { ex ->
            domainForExample(ex)?.let { dom ->
                counts[dom] = (counts[dom] ?: 0) + 1
            }
        }
        return DictionaryDomain.entries
            .mapNotNull { dom ->
                val c = counts[dom] ?: 0
                if (c > 0) dom to c else null
            }
    }

    /**
     * Returns the exact Arabic substring from [arabicSentence] ONLY when a verified
     * Arabic gloss of the headword matches unambiguously as a whole token (min 3 letters).
     * Returns empty string when alignment is uncertain (never guesses).
     */
    fun findReliableTargetHighlight(
        arabicSentence: String,
        verifiedArabicGlosses: Collection<String>
    ): String {
        if (arabicSentence.isBlank() || verifiedArabicGlosses.isEmpty()) return ""
        val candidates = HashSet<String>()
        for (gloss in verifiedArabicGlosses) {
            gloss.split(';', '؛', ',', '/').forEach { part ->
                val norm = ArabicTextUtils.normalizeArabicForMatching(part)
                if (norm.isNotEmpty() && !norm.contains(' ')) {
                    val bare = if (norm.startsWith("ال") && norm.length >= 5) norm.substring(2) else norm
                    if (bare.length >= 3) candidates.add(bare)
                }
            }
        }
        if (candidates.isEmpty()) return ""
        val hits = ArrayList<String>()
        for (match in AR_WORD_SPAN_REGEX.findAll(arabicSentence)) {
            val rawTok = match.value
            val normTok = ArabicTextUtils.normalizeArabicForMatching(rawTok)
            if (normTok.isEmpty()) continue
            val bare = if (normTok.startsWith("ال") && normTok.length >= 5) normTok.substring(2) else normTok
            val cliticStripped = if (bare.length >= 4 && bare[0] in charArrayOf('و', 'ف', 'ب', 'ك', 'ل')) {
                bare.substring(1)
            } else {
                bare
            }
            if (bare in candidates || cliticStripped in candidates) {
                hits.add(rawTok)
            }
        }
        if (hits.size == 1) return hits[0]
        if (hits.isNotEmpty() && hits.map { ArabicTextUtils.normalizeArabicForMatching(it) }.distinct().size == 1) {
            return hits[0]
        }
        return ""
    }

    /**
     * Splits text or translated output into clean spoken/displayable sentences
     * for per-sentence audio playback.
     */
    fun splitIntoSentences(text: String): List<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return emptyList()
        val parts = cleaned
            .split(SENTENCE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (parts.isEmpty()) listOf(cleaned) else parts
    }
}
