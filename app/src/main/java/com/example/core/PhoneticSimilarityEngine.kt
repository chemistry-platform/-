package com.example.core

import com.example.domain.model.ConfusableCandidate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * Offline phonetic + edit-distance similarity engine.
 * Combines Soundex/ARPAbet-inspired phonetic keys (used alongside CMUdict/Datamuse when available)
 * with Levenshtein edit distance to classify related English words into:
 * - Similar sound ("نطق مشابه" / "نفس النطق")
 * - Similar spelling ("كتابة مشابهة")
 * - Both ("نطق وكتابة مشابهة")
 */
object PhoneticSimilarityEngine {

    const val LABEL_HOMOPHONE = "نفس النطق"
    const val LABEL_SIMILAR_SOUND = "نطق مشابه"
    const val LABEL_SIMILAR_SPELLING = "كتابة مشابهة"
    const val LABEL_BOTH = "نطق وكتابة مشابهة"

    enum class MatchKind {
        SOUND_ONLY,
        SPELLING_ONLY,
        BOTH
    }

    /** Computes a compact American English Soundex phonetic key (uppercase letter + 3 digits). */
    fun soundex(word: String): String {
        val clean = word.trim().lowercase(Locale.US).filter { it in 'a'..'z' }
        if (clean.isEmpty()) return ""
        val first = clean[0].uppercaseChar()
        val sb = StringBuilder().append(first)
        var lastCode = soundexDigit(clean[0])
        for (i in 1 until clean.length) {
            val c = clean[i]
            val code = soundexDigit(c)
            if (code != '0' && code != lastCode) {
                sb.append(code)
                if (sb.length == 4) break
            }
            if (c !in "hw") {
                lastCode = code
            }
        }
        while (sb.length < 4) sb.append('0')
        return sb.toString()
    }

    /** Normalized consonant/digraph phonetic skeleton to catch silent letters and homophones (e.g. knight/night, phone/fone). */
    fun phoneticSkeleton(word: String): String {
        var s = word.trim().lowercase(Locale.US).filter { it in 'a'..'z' }
        if (s.isEmpty()) return ""
        s = s
            .replace("ph", "f")
            .replace("gh", "")
            .replace("kn", "n")
            .replace("gn", "n")
            .replace("wr", "r")
            .replace("wh", "w")
            .replace("ps", "s")
            .replace("ck", "k")
            .replace("tion", "shn")
            .replace("sion", "zhn")
            .replace("ce", "se")
            .replace("ci", "si")
            .replace("cy", "sy")
            .replace("c", "k")
            .replace("q", "k")
            .replace("x", "ks")
            .replace("z", "s")
            .replace("dg", "j")
        // Drop silent trailing 'e' on longer words
        if (s.length > 3 && s.endsWith("e")) {
            s = s.dropLast(1)
        }
        // Collapse consecutive duplicates and remove non-initial vowels
        val out = StringBuilder()
        var prev = '\u0000'
        for (i in s.indices) {
            val ch = s[i]
            if (i > 0 && ch in "aeiouy") continue
            if (ch != prev) {
                out.append(ch)
                prev = ch
            }
        }
        return out.toString()
    }

    /** Classic Levenshtein edit distance with early exit if length gap exceeds maxDistance. */
    fun editDistance(a: String, b: String, maxDistance: Int = Int.MAX_VALUE): Int {
        val s = a.trim().lowercase(Locale.US)
        val t = b.trim().lowercase(Locale.US)
        if (s == t) return 0
        if (abs(s.length - t.length) > maxDistance) return maxDistance + 1
        if (s.isEmpty()) return t.length
        if (t.isEmpty()) return s.length

        var prev = IntArray(t.length + 1) { it }
        var curr = IntArray(t.length + 1)
        for (i in 1..s.length) {
            curr[0] = i
            var rowMin = curr[0]
            val sc = s[i - 1]
            for (j in 1..t.length) {
                val cost = if (sc == t[j - 1]) 0 else 1
                val v = min(
                    min(prev[j] + 1, curr[j - 1] + 1),
                    prev[j - 1] + cost
                )
                curr[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[t.length]
    }

    fun classifyLabels(labels: List<String>): MatchKind {
        val hasSound = labels.any { it == LABEL_HOMOPHONE || it == LABEL_SIMILAR_SOUND || it == LABEL_BOTH }
        val hasSpell = labels.any { it == LABEL_SIMILAR_SPELLING || it == LABEL_BOTH }
        return when {
            hasSound && hasSpell -> MatchKind.BOTH
            hasSound -> MatchKind.SOUND_ONLY
            else -> MatchKind.SPELLING_ONLY
        }
    }

    /**
     * Merges online/pack candidates with offline phonetic + edit-distance matches from localVocabulary,
     * tagging items that share BOTH sound and spelling with [LABEL_BOTH].
     */
    fun mergeWithOfflineSimilarity(
        headword: String,
        existing: List<ConfusableCandidate>,
        localVocabulary: Collection<String>,
        maxTotal: Int = 60
    ): List<ConfusableCandidate> {
        val base = headword.trim().lowercase(Locale.US)
        if (base.length < 2 || base.contains(' ') || base.any { it !in 'a'..'z' }) {
            return existing
        }
        val baseSoundex = soundex(base)
        val baseSkel = phoneticSkeleton(base)
        val maxDist = if (base.length <= 4) 1 else 2

        val merged = LinkedHashMap<String, LinkedHashSet<String>>()
        for (c in existing) {
            val w = c.word.trim().lowercase(Locale.US)
            if (w.isBlank() || w == base) continue
            val set = merged.getOrPut(w) { LinkedHashSet() }
            set.addAll(c.labels)
        }

        // Also detect sound/spelling overlap on existing candidates AND add offline matches
        var offlineAdded = 0
        val scanPool = localVocabulary.asSequence()
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.length >= 2 && !it.contains(' ') && it != base && it.all { ch -> ch in 'a'..'z' } }
            .distinct()

        for (cand in scanPool) {
            if (abs(cand.length - base.length) > maxDist + 1 && cand !in merged) continue
            val sameSound = (baseSkel.length >= 2 && phoneticSkeleton(cand) == baseSkel) ||
                (baseSoundex.isNotEmpty() && soundex(cand) == baseSoundex && abs(cand.length - base.length) <= 2)
            val dist = editDistance(base, cand, maxDist)
            val closeSpell = dist in 1..maxDist

            if (!sameSound && !closeSpell) continue
            if (cand !in merged && offlineAdded >= 30) continue
            val set = merged.getOrPut(cand) {
                offlineAdded++
                LinkedHashSet()
            }
            if (sameSound && LABEL_HOMOPHONE !in set) set.add(LABEL_SIMILAR_SOUND)
            if (closeSpell) set.add(LABEL_SIMILAR_SPELLING)
        }

        return merged.entries
            .take(maxTotal)
            .map { (w, labels) ->
                val hasSound = LABEL_HOMOPHONE in labels || LABEL_SIMILAR_SOUND in labels
                val hasSpell = LABEL_SIMILAR_SPELLING in labels
                val finalLabels = labels.toMutableList()
                if (hasSound && hasSpell && LABEL_BOTH !in finalLabels) {
                    finalLabels.add(0, LABEL_BOTH)
                }
                ConfusableCandidate(word = w, labels = finalLabels)
            }
    }

    private fun soundexDigit(c: Char): Char = when (c) {
        'b', 'f', 'p', 'v' -> '1'
        'c', 'g', 'j', 'k', 'q', 's', 'x', 'z' -> '2'
        'd', 't' -> '3'
        'l' -> '4'
        'm', 'n' -> '5'
        'r' -> '6'
        else -> '0'
    }
}
