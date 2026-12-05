package com.example.core

import android.content.Context
import com.example.domain.model.ArabicVocalizedGroup
import com.example.domain.model.ColloquialArabicVariant
import com.example.domain.model.InformalSlangItem
import com.example.domain.model.PosSenseGroup
import com.example.domain.model.ReverseEnglishMatch
import com.example.domain.model.SearchSuggestion
import com.example.domain.model.SenseItem
import com.example.domain.model.SenseSource
import com.example.domain.model.WordEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.GZIPInputStream

@Serializable
private data class RawColloquialEntry(
    val enKeys: List<String> = emptyList(),
    val dialect: String = "egyptian",
    val arabic: String = "",
    val arabicNormalized: String = "",
    val glossEn: String = "",
    val msaEquivalent: String = "",
    val partOfSpeech: String = "word",
    val exampleAr: String = "",
    val exampleEn: String = "",
    val source: String = "curated_egyptian_seed"
)

@Serializable
private data class RawSlangEntry(
    val enKeys: List<String> = emptyList(),
    val term: String = "",
    val arabicMeaning: String = "",
    val registerLabel: String = "informal",
    val partOfSpeech: String = "word",
    val exampleEn: String = "",
    val exampleAr: String = ""
)

@Serializable
private data class RawColloquialPayload(
    val version: Int = 1,
    val colloquial: List<RawColloquialEntry> = emptyList(),
    val slang: List<RawSlangEntry> = emptyList()
)

private data class IndexedColloquialRecord(
    val enKeys: List<String>,
    val variant: ColloquialArabicVariant
)

private class IndexedSeedData(
    val byEnglishColloquial: Map<String, List<ColloquialArabicVariant>>,
    val byEnglishSlang: Map<String, List<InformalSlangItem>>,
    val byArabicNormalized: Map<String, List<IndexedColloquialRecord>>,
    val slangByTermLower: Map<String, List<InformalSlangItem>>,
    val allArabicRecords: List<IndexedColloquialRecord>,
    val allSlangEntries: List<RawSlangEntry>
)

class EgyptianColloquialStore(private val context: Context?) {

    private val json = Json { ignoreUnknownKeys = true }
    private val loadLock = Any()

    @Volatile
    private var cachedIndex: IndexedSeedData? = null

    private fun ensureLoaded(): IndexedSeedData {
        cachedIndex?.let { return it }
        synchronized(loadLock) {
            cachedIndex?.let { return it }
            var parsed: RawColloquialPayload? = null
            val appCtx = context?.applicationContext ?: context
            if (appCtx != null) {
                for (candidate in listOf(ASSET_NAME, ASSET_NAME_UNCOMPRESSED)) {
                    val decoded = runCatching {
                        appCtx.assets.open(candidate).use { rawStream ->
                            val buffered = BufferedInputStream(rawStream, 8192)
                            buffered.mark(2)
                            val b0 = buffered.read()
                            val b1 = buffered.read()
                            buffered.reset()
                            val stream = if (b0 == 0x1f && b1 == 0x8b) {
                                GZIPInputStream(buffered)
                            } else {
                                buffered
                            }
                            InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                                json.decodeFromString<RawColloquialPayload>(reader.readText())
                            }
                        }
                    }.getOrNull()
                    if (decoded != null && (decoded.colloquial.isNotEmpty() || decoded.slang.isNotEmpty())) {
                        parsed = decoded
                        break
                    }
                }
            }

            val byEnCol = HashMap<String, MutableList<ColloquialArabicVariant>>()
            val byEnSlang = HashMap<String, MutableList<InformalSlangItem>>()
            val byArNorm = HashMap<String, MutableList<IndexedColloquialRecord>>()
            val slangByTerm = HashMap<String, MutableList<InformalSlangItem>>()
            val allAr = ArrayList<IndexedColloquialRecord>(parsed?.colloquial?.size ?: 0)

            parsed?.colloquial?.forEach { raw ->
                val arClean = raw.arabic.trim()
                val normAr = raw.arabicNormalized.ifBlank { ArabicTextUtils.normalizeArabicForMatching(arClean) }
                if (arClean.isBlank() || normAr.isBlank()) return@forEach

                val variant = ColloquialArabicVariant(
                    dialect = raw.dialect.trim().lowercase(Locale.US).ifBlank { "egyptian" },
                    arabic = arClean,
                    arabicNormalized = normAr,
                    glossEn = raw.glossEn.trim(),
                    msaEquivalent = raw.msaEquivalent.trim(),
                    exampleAr = raw.exampleAr.trim(),
                    exampleEn = raw.exampleEn.trim(),
                    partOfSpeech = raw.partOfSpeech.trim().ifBlank { "word" },
                    source = raw.source.trim().ifBlank { "curated_egyptian_seed" }
                )
                val keys = raw.enKeys.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }
                val rec = IndexedColloquialRecord(enKeys = keys, variant = variant)
                allAr.add(rec)
                byArNorm.getOrPut(normAr) { ArrayList() }.add(rec)

                keys.forEach { k ->
                    val list = byEnCol.getOrPut(k) { ArrayList() }
                    if (list.none { it.arabic == variant.arabic && it.dialect == variant.dialect }) {
                        list.add(variant)
                    }
                }
            }

            // Egyptian dialect always ordered first, followed by Levantine and Gulf
            byEnCol.values.forEach { list ->
                list.sortWith(compareBy<ColloquialArabicVariant> { dialectOrder(it.dialect) }.thenBy { it.arabic })
            }

            parsed?.slang?.forEach { raw ->
                val term = raw.term.trim()
                if (term.isBlank()) return@forEach
                val item = InformalSlangItem(
                    term = term,
                    arabicMeaning = raw.arabicMeaning.trim(),
                    registerLabel = raw.registerLabel.trim().lowercase(Locale.US).ifBlank { "informal" },
                    exampleEn = raw.exampleEn.trim(),
                    exampleAr = raw.exampleAr.trim(),
                    partOfSpeech = raw.partOfSpeech.trim().ifBlank { "word" }
                )
                slangByTerm.getOrPut(term.lowercase(Locale.US)) { ArrayList() }.add(item)
                raw.enKeys.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.forEach { k ->
                    val list = byEnSlang.getOrPut(k) { ArrayList() }
                    if (list.none { it.term.equals(item.term, ignoreCase = true) }) {
                        list.add(item)
                    }
                }
            }

            val built = IndexedSeedData(
                byEnglishColloquial = byEnCol,
                byEnglishSlang = byEnSlang,
                byArabicNormalized = byArNorm,
                slangByTermLower = slangByTerm,
                allArabicRecords = allAr,
                allSlangEntries = parsed?.slang.orEmpty()
            )
            cachedIndex = built
            return built
        }
    }

    fun lookupColloquialForEnglish(englishWord: String): List<ColloquialArabicVariant> {
        val key = englishWord.trim().lowercase(Locale.US)
        if (key.isEmpty()) return emptyList()
        val data = ensureLoaded()
        val direct = data.byEnglishColloquial[key].orEmpty()
        if (direct.isNotEmpty()) return direct
        val slangKeys = data.allSlangEntries
            .asSequence()
            .filter { it.term.equals(key, ignoreCase = true) }
            .flatMap { it.enKeys.asSequence() }
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() && it != key }
            .distinct()
            .toList()
        if (slangKeys.isEmpty()) return emptyList()
        return slangKeys
            .flatMap { data.byEnglishColloquial[it].orEmpty() }
            .distinctBy { "${it.dialect}|${it.arabic}" }
            .sortedWith(compareBy<ColloquialArabicVariant> { dialectOrder(it.dialect) }.thenBy { it.arabic })
    }

    fun lookupSlangForEnglish(englishWord: String): List<InformalSlangItem> {
        val key = englishWord.trim().lowercase(Locale.US)
        if (key.isEmpty()) return emptyList()
        val data = ensureLoaded()
        val byKey = data.byEnglishSlang[key].orEmpty()
        val byTerm = data.slangByTermLower[key].orEmpty()
        if (byTerm.isEmpty()) return byKey
        return (byTerm + byKey).distinctBy { it.term.lowercase(Locale.US) }
    }

    fun lookupColloquialForArabic(arabicQuery: String): List<ColloquialArabicVariant> {
        val norm = ArabicTextUtils.normalizeArabicForMatching(arabicQuery)
        if (norm.isEmpty()) return emptyList()
        val exact = ensureLoaded().byArabicNormalized[norm].orEmpty().map { it.variant }
        if (exact.isEmpty()) return emptyList()
        // Include regional siblings sharing the primary English key (e.g. Egyptian عَلَشَان + Levantine مِشَان)
        val data = ensureLoaded()
        val firstKeys = data.byArabicNormalized[norm].orEmpty().flatMap { it.enKeys }.distinct().take(2)
        val related = firstKeys.flatMap { data.byEnglishColloquial[it].orEmpty() }
        return (exact + related)
            .distinctBy { "${it.dialect}|${it.arabic}" }
            .sortedWith(compareBy<ColloquialArabicVariant> { dialectOrder(it.dialect) }.thenBy { it.arabic })
    }

    fun buildStandaloneArabicWordEntry(arabicQuery: String, normalizedKey: String): WordEntry? {
        val norm = normalizedKey.ifBlank { ArabicTextUtils.normalizeArabicForMatching(arabicQuery) }
        if (norm.isEmpty()) return null
        val data = ensureLoaded()
        val directRecords = data.byArabicNormalized[norm].orEmpty()
        if (directRecords.isEmpty()) return null

        val primary = directRecords.minByOrNull { dialectOrder(it.variant.dialect) } ?: return null
        val variants = lookupColloquialForArabic(norm)
        val reverseMatches = directRecords.flatMap { rec ->
            rec.enKeys.distinct().take(4).map { enWord ->
                ReverseEnglishMatch(
                    englishWord = enWord,
                    partOfSpeech = rec.variant.partOfSpeech,
                    englishDefinition = rec.variant.glossEn,
                    source = "colloquial_${rec.variant.dialect}"
                )
            }
        }.distinctBy { "${it.englishWord.lowercase(Locale.US)}|${it.partOfSpeech.lowercase(Locale.US)}" }

        val senses = directRecords.mapIndexed { idx, rec ->
            val dialectLabel = when (rec.variant.dialect) {
                "egyptian" -> "مصري / عامي"
                "levantine" -> "شامي"
                "gulf" -> "خليجي"
                else -> "غير رسمي"
            }
            val pos = rec.variant.partOfSpeech.ifBlank { "word" }
            val msaNote = rec.variant.msaEquivalent.takeIf { it.isNotBlank() }?.let { "الفصحى: $it" }
            val exList = listOfNotNull(rec.variant.exampleAr.takeIf { it.isNotBlank() })
            val exTrans = if (rec.variant.exampleAr.isNotBlank() && rec.variant.exampleEn.isNotBlank()) {
                mapOf(rec.variant.exampleAr to rec.variant.exampleEn)
            } else {
                emptyMap()
            }
            SenseItem(
                index = idx + 1,
                partOfSpeech = pos,
                partOfSpeechArabic = StaticLabels.posArabic(pos),
                definition = rec.variant.glossEn.ifBlank { rec.enKeys.firstOrNull().orEmpty() },
                definitionArabic = buildString {
                    append(rec.variant.arabic)
                    if (rec.variant.msaEquivalent.isNotBlank()) {
                        append(" (الفصحى: ")
                        append(rec.variant.msaEquivalent)
                        append(")")
                    }
                },
                definitionArabicIsMachine = false,
                examples = exList,
                exampleTranslations = exTrans,
                usageLabels = listOf(dialectLabel, "غير رسمي"),
                usageNote = msaNote,
                headwordVariant = rec.variant.arabic,
                source = SenseSource.OFFLINE_PACK
            )
        }

        val posGroups = LinguisticRanker.groupAndNumberPosGroups(senses) { StaticLabels.posArabic(it) }
        val vocalized = directRecords.map { it.variant.arabic }.distinct()
        val reverseGroup = if (reverseMatches.isNotEmpty()) {
            listOf(
                ArabicVocalizedGroup(
                    vocalizedForm = primary.variant.arabic,
                    normalizedForm = norm,
                    matches = reverseMatches
                )
            )
        } else {
            emptyList()
        }

        return WordEntry(
            word = norm,
            displayWord = primary.variant.arabic,
            isArabicWord = true,
            lang = "ar",
            vocalizedForms = vocalized,
            reverseArabicGroups = reverseGroup,
            posGroups = posGroups,
            colloquialArabic = variants,
            isFromOfflinePack = true,
            isFromCache = true
        )
    }

    fun buildStandaloneSlangEnglishEntry(englishQuery: String): WordEntry? {
        val key = englishQuery.trim().lowercase(Locale.US)
        if (key.isEmpty()) return null
        val slangItems = lookupSlangForEnglish(key)
        val exactItems = ensureLoaded().slangByTermLower[key].orEmpty()
        if (exactItems.isEmpty()) return null

        val senses = exactItems.mapIndexed { idx, item ->
            val regAr = when (item.registerLabel) {
                "slang" -> "عامية"
                "colloquial", "informal" -> "غير رسمي"
                else -> "غير رسمي"
            }
            val pos = item.partOfSpeech.ifBlank { "word" }
            val exList = listOfNotNull(item.exampleEn.takeIf { it.isNotBlank() })
            val exTrans = if (item.exampleEn.isNotBlank() && item.exampleAr.isNotBlank()) {
                mapOf(item.exampleEn to item.exampleAr)
            } else {
                emptyMap()
            }
            SenseItem(
                index = idx + 1,
                partOfSpeech = pos,
                partOfSpeechArabic = StaticLabels.posArabic(pos),
                definition = "${item.term} (${item.registerLabel})",
                definitionArabic = item.arabicMeaning.takeIf { it.isNotBlank() },
                definitionArabicIsMachine = false,
                examples = exList,
                exampleTranslations = exTrans,
                usageLabels = listOf(regAr),
                usageNote = "تعبير عامي شائع في المحادثات غير الرسمية",
                source = SenseSource.OFFLINE_PACK
            )
        }
        val posGroups = LinguisticRanker.groupAndNumberPosGroups(senses) { StaticLabels.posArabic(it) }
        val colloquial = lookupColloquialForEnglish(key)
        return WordEntry(
            word = key,
            displayWord = key,
            isArabicWord = false,
            lang = "en",
            frequencyRank = 450,
            posGroups = posGroups,
            colloquialArabic = colloquial,
            informalSlang = slangItems,
            isFromOfflinePack = true,
            isFromCache = true
        )
    }

    fun searchSuggestions(query: String, isArabic: Boolean, limit: Int): List<SearchSuggestion> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val data = ensureLoaded()

        if (isArabic) {
            val norm = ArabicTextUtils.normalizeArabicForMatching(trimmed)
            if (norm.isEmpty()) return emptyList()
            val matches = data.allArabicRecords.filter { rec ->
                rec.variant.arabicNormalized.startsWith(norm) ||
                    (norm.length >= 2 && rec.variant.arabicNormalized.contains(norm))
            }.sortedWith(
                compareBy<IndexedColloquialRecord> {
                    when {
                        it.variant.arabicNormalized == norm -> 0
                        it.variant.arabicNormalized.startsWith(norm) -> 1
                        it.variant.arabicNormalized.endsWith(norm) -> 2
                        else -> 3
                    }
                }.thenBy { dialectOrder(it.variant.dialect) }
                    .thenBy { it.variant.arabicNormalized.length }
            )

            return matches.distinctBy { it.variant.arabic }
                .take(limit)
                .map { rec ->
                    val abbr = LinguisticRanker.abbreviatePosTag(rec.variant.partOfSpeech)
                    val tagEn = if (rec.variant.dialect == "egyptian") "Egyptian" else rec.variant.dialect.replaceFirstChar { it.uppercaseChar() }
                    val gloss = listOfNotNull(
                        rec.variant.glossEn.takeIf { it.isNotBlank() },
                        rec.variant.msaEquivalent.takeIf { it.isNotBlank() }
                    ).joinToString("؛ ")
                    val preview = buildString {
                        if (abbr.isNotBlank()) append("$abbr ")
                        append("[$tagEn] ")
                        append(gloss)
                    }.trim()
                    SearchSuggestion(
                        word = rec.variant.arabic,
                        partOfSpeech = rec.variant.partOfSpeech,
                        summaryDefinition = preview,
                        posPreview = preview,
                        frequencyRank = if (rec.variant.dialect == "egyptian") 250 else 500,
                        isArabic = true,
                        isLocal = true
                    )
                }
        } else {
            val lower = trimmed.lowercase(Locale.US)
            val matchedSlang = data.allSlangEntries.filter { sl ->
                val t = sl.term.lowercase(Locale.US)
                t.startsWith(lower) || t.endsWith(lower) || (lower.length >= 3 && t.contains(lower))
            }.sortedBy {
                val t = it.term.lowercase(Locale.US)
                when {
                    t == lower -> 0
                    t.startsWith(lower) -> 1
                    t.endsWith(lower) -> 2
                    else -> 3
                }
            }.take(limit)

            return matchedSlang.map { sl ->
                val abbr = LinguisticRanker.abbreviatePosTag(sl.partOfSpeech)
                val preview = buildString {
                    if (abbr.isNotBlank()) append("$abbr ")
                    append(sl.arabicMeaning)
                }.trim()
                SearchSuggestion(
                    word = sl.term,
                    partOfSpeech = sl.partOfSpeech,
                    summaryDefinition = preview,
                    posPreview = preview,
                    frequencyRank = 350,
                    isArabic = false,
                    isLocal = true,
                    isIdiom = sl.term.contains(" ")
                )
            }
        }
    }

    companion object {
        private const val ASSET_NAME = "egyptian_colloquial.json.gz"
        private const val ASSET_NAME_UNCOMPRESSED = "egyptian_colloquial.json"

        fun empty(): EgyptianColloquialStore = EgyptianColloquialStore(null)

        fun dialectOrder(dialect: String): Int = when (dialect.lowercase(Locale.US)) {
            "egyptian" -> 0
            "levantine" -> 1
            "gulf" -> 2
            else -> 3
        }
    }
}
