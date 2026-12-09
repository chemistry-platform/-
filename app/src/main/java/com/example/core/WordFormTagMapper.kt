package com.example.core

import com.example.domain.model.WordFormItem
import java.util.Locale

data class MappedWordFormTag(
    val labelEn: String,
    val labelAr: String
)

/**
 * Normalizes raw Wiktionary inflection tags (`.pl`, `.pa. t`, `.pa. pple`, `.pres. pple`,
 * `.3rd sg`, `.comp`, `.sup`) into clean human-readable English + Arabic labels
 * with zero raw leading/trailing dots. Rejects `Plural` on verb-only entries.
 */
object WordFormTagMapper {

    fun mapTag(
        rawTag: String,
        posList: Collection<String> = emptyList()
    ): MappedWordFormTag? {
        val cleaned = rawTag
            .trim()
            .replace(Regex("\\s+"), " ")
            .lowercase(Locale.US)
            .trim('.', ' ')
        if (cleaned.isEmpty()) return null

        val normPosSet = posList.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        val hasVerbPos = normPosSet.any { it.contains("verb") || it == "v." || it == "v" }
        val hasNounOrAdjPos = normPosSet.any {
            it.contains("noun") || it.contains("adj") || it.contains("pron") ||
                it == "n." || it == "n" || it == "adj."
        }
        val isVerbOnly = hasVerbPos && !hasNounOrAdjPos

        return when {
            cleaned == "pl" || cleaned == "plural" || cleaned == "plural form" -> {
                if (isVerbOnly) null else MappedWordFormTag("Plural", "الجمع")
            }
            cleaned == "pa. t" || cleaned == "pa t" || cleaned == "past" ||
                cleaned == "past tense" || cleaned == "simple past" || cleaned == "past simple" -> {
                MappedWordFormTag("Past simple", "الماضي البسيط")
            }
            cleaned == "pa. pple" || cleaned == "pa pple" ||
                cleaned == "past participle" || cleaned == "p.p" || cleaned == "pp" -> {
                MappedWordFormTag("Past participle", "التصريف الثالث")
            }
            cleaned == "pres. pple" || cleaned == "pres pple" ||
                cleaned == "present participle" || cleaned == "v-ing" -> {
                MappedWordFormTag("Present participle", "المضارع المستمر (V-ing)")
            }
            cleaned == "3rd sg" || cleaned == "3rd person singular" ||
                cleaned == "third-person singular" || cleaned == "third person singular" ||
                cleaned == "third-person singular simple present" -> {
                MappedWordFormTag("3rd person singular", "المفرد الغائب")
            }
            cleaned == "comp" || cleaned == "comparative" || cleaned == "comparative form" -> {
                MappedWordFormTag("Comparative", "صيغة المقارنة")
            }
            cleaned == "sup" || cleaned == "superlative" || cleaned == "superlative form" -> {
                MappedWordFormTag("Superlative", "صيغة التفضيل")
            }
            else -> {
                val stripped = rawTag.trim().trim('.').trim()
                if (stripped.isEmpty()) null
                else {
                    val ar = StaticLabels.arabicFor(stripped).ifBlank { stripped }
                    MappedWordFormTag(
                        labelEn = stripped.replaceFirstChar {
                            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                        },
                        labelAr = ar
                    )
                }
            }
        }
    }

    fun normalizeFormItem(
        form: String,
        rawLabel: String,
        posList: Collection<String> = emptyList()
    ): WordFormItem? {
        val cleanForm = form.trim()
        if (cleanForm.isEmpty()) return null
        if (rawLabel.isBlank()) return WordFormItem(form = cleanForm)
        val mapped = mapTag(rawLabel, posList) ?: return null
        return WordFormItem(
            form = cleanForm,
            label = mapped.labelEn,
            labelArabic = mapped.labelAr
        )
    }

    fun normalizeForms(
        forms: List<WordFormItem>,
        posList: Collection<String> = emptyList()
    ): List<WordFormItem> {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<WordFormItem>(forms.size)
        for (item in forms) {
            val mapped = normalizeFormItem(item.form, item.label, posList) ?: continue
            val key = "${mapped.form.lowercase(Locale.US)}|${mapped.label.lowercase(Locale.US)}"
            if (seen.add(key)) {
                out.add(mapped)
            }
        }
        return out
    }
}
