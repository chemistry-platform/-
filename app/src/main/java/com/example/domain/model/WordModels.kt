package com.example.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class LanguageDirection {
    EN_TO_AR,
    AR_TO_EN
}

@Serializable
enum class SenseSource {
    FREE_DICTIONARY,
    WIKTIONARY,
    WORDNET,
    OFFLINE_PACK
}

@Immutable
@Serializable
data class SenseItem(
    val index: Int,
    val partOfSpeech: String,
    val partOfSpeechArabic: String,
    val definition: String,
    val definitionArabic: String? = null,
    val explanationArabic: String? = null,
    val definitionArabicIsMachine: Boolean = false,
    val examples: List<String> = emptyList(),
    val exampleTranslations: Map<String, String> = emptyMap(),
    val exampleIsMachine: Map<String, Boolean> = emptyMap(),
    val exampleAudioUrls: Map<String, String> = emptyMap(),
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
    val usageLabels: List<String> = emptyList(),
    val spellingVariantLabel: String? = null,
    val otherSpellingWord: String? = null,
    val usageNote: String? = null,
    val headwordVariant: String? = null,
    val isFigurative: Boolean = false,
    val isTechnical: Boolean = false,
    val isVerifiedArabic: Boolean = !definitionArabic.isNullOrBlank() && !definitionArabicIsMachine,
    val isRareOrArchaic: Boolean = false,
    val source: SenseSource = SenseSource.FREE_DICTIONARY,
    val domains: List<String> = emptyList()
)

@Immutable
@Serializable
data class PosSenseGroup(
    val partOfSpeech: String,
    val partOfSpeechArabic: String,
    val senses: List<SenseItem>
)

@Immutable
@Serializable
data class WordFamilyItem(
    val word: String,
    val partOfSpeech: String,
    val partOfSpeechArabic: String
)

@Immutable
@Serializable
data class WordFormItem(
    val form: String,
    val label: String = "",
    val labelArabic: String = ""
)

@Immutable
@Serializable
data class RelatedTermItem(
    val term: String,
    val partOfSpeech: String = "",
    val arabicMeaning: String = "",
    val englishDefinition: String = "",
    val example: String = "",
    val exampleArabic: String = ""
)

@Immutable
@Serializable
data class VariantChipItem(
    val word: String,
    val label: String = "",
    val labelArabic: String = ""
)

@Immutable
@Serializable
data class ConfusableCandidate(
    val word: String,
    val labels: List<String>
)

@Immutable
@Serializable
data class ConfusableWordDetail(
    val word: String,
    val labels: List<String> = emptyList(),
    val partOfSpeech: String = "",
    val shortDefinition: String = "",
    val shortDefinitionArabic: String? = null,
    val shortDefinitionArabicIsMachine: Boolean = false,
    val example: String = "",
    val usAudioUrl: String? = null,
    val ukAudioUrl: String? = null
)

@Immutable
@Serializable
enum class DictionaryDomain(
    val key: String,
    val labelEn: String,
    val labelAr: String
) {
    GENERAL("general", "General", "عامة"),
    MEDICAL("medical", "Medical", "طبية"),
    LEGAL("legal", "Legal", "قانونية"),
    POLITICAL("political", "Political", "سياسية"),
    MEDIA("media", "Media", "إعلامية"),
    PSYCHOLOGY("psychology", "Psychology", "نفسية");

    companion object {
        fun fromKey(raw: String?): DictionaryDomain? {
            val k = raw?.trim()?.lowercase(java.util.Locale.US).orEmpty()
            return entries.firstOrNull { it.key == k }
        }
    }
}

@Immutable
@Serializable
data class ExpressionRow(
    val source: String,
    val translation: String,
    val domain: String = "",
    val corpusSource: String = "",
    val isMachine: Boolean = false
)

@Immutable
@Serializable
data class TatoebaSentence(
    val english: String,
    val arabic: String,
    val audioUrl: String? = null,
    val source: String = "",
    val domain: String = "",
    val isMachine: Boolean = false,
    val highlightedTarget: String = ""
)

@Immutable
@Serializable
data class PhraseDetailItem(
    val phrase: String,
    val englishMeaning: String = "",
    val arabicMeaning: String? = null,
    val isArabicMachine: Boolean = false,
    val example: String = "",
    val exampleArabic: String? = null,
    val exampleIsMachine: Boolean = false,
    val exampleAudioUrl: String? = null,
    val isIdiom: Boolean = false,
    val category: String = "",
    val usageExplanation: String? = null,
    val grammarStructure: String? = null,
    val noMeaningFound: Boolean = false,
    val arabicVerified: Boolean = true
)

@Immutable
@Serializable
data class DetectedIdiom(
    val phrase: String,
    val englishMeaning: String = "",
    val arabicMeaning: String? = null,
    val isArabicMachine: Boolean = false,
    val example: String = "",
    val isPhrasalVerb: Boolean = false,
    val usageNote: String? = null
)

@Immutable
data class PhraseSheetData(
    val phrase: String,
    val englishMeaning: String = "",
    val arabicMeaning: String? = null,
    val isArabicMachine: Boolean = false,
    val missingArabicPack: Boolean = false,
    val noMeaningFound: Boolean = false,
    val example: String = "",
    val exampleArabic: String? = null,
    val exampleIsMachine: Boolean = false,
    val exampleAudioUrl: String? = null,
    val usAudioUrl: String? = null,
    val ukAudioUrl: String? = null,
    val isLoading: Boolean = false
)

@Immutable
data class InstantTranslationResult(
    val query: String,
    val translation: String? = null,
    val isArabicSource: Boolean = false,
    val isMachine: Boolean = true,
    val missingPack: Boolean = false,
    val noMeaningFound: Boolean = false,
    val usAudioUrl: String? = null,
    val ukAudioUrl: String? = null,
    val isLoading: Boolean = false
)

@Immutable
@Serializable
data class ReverseEnglishMatch(
    val englishWord: String,
    val partOfSpeech: String = "",
    val englishDefinition: String = "",
    val usAudioUrl: String? = null,
    val ukAudioUrl: String? = null,
    val source: String = "pack"
)

@Immutable
@Serializable
data class ArabicVocalizedGroup(
    val vocalizedForm: String,
    val normalizedForm: String = "",
    val matches: List<ReverseEnglishMatch> = emptyList()
)

@Immutable
@Serializable
data class VerbFormDetail(
    val formName: String,
    val formNameArabic: String,
    val wordForm: String,
    val arabicMeaning: String,
    val tenseName: String,
    val exampleSentence: String,
    val sentenceTranslation: String,
    val audioUrl: String? = null
)

@Immutable
@Serializable
data class InflectedFormHeader(
    val inflectedWord: String,
    val baseWord: String,
    val grammaticalLabelEn: String,
    val grammaticalLabelAr: String,
    val arabicMeaning: String = ""
)

@Immutable
@Serializable
data class ColloquialArabicVariant(
    val dialect: String,
    val arabic: String,
    val arabicNormalized: String = "",
    val glossEn: String = "",
    val msaEquivalent: String = "",
    val exampleAr: String = "",
    val exampleEn: String = "",
    val partOfSpeech: String = "",
    val source: String = "curated_egyptian_seed"
)

@Immutable
@Serializable
data class InformalSlangItem(
    val term: String,
    val arabicMeaning: String = "",
    val registerLabel: String = "informal",
    val exampleEn: String = "",
    val exampleAr: String = "",
    val partOfSpeech: String = ""
)

@Immutable
@Serializable
data class CompoundPart(
    val text: String,
    val arabicMeaning: String = "",
    val role: String = ""
)

@Immutable
@Serializable
data class CompoundSummaryItem(
    val word: String,
    val arabicMeaning: String = "",
    val englishDefinition: String = "",
    val category: String = "compound adjective"
)

@Immutable
@Serializable
data class CompoundWordInfo(
    val word: String,
    val variants: List<String> = emptyList(),
    val category: String = "compound adjective",
    val categoryAr: String = "صفة مركبة",
    val formula: String = "",
    val formulaAr: String = "",
    val parts: List<CompoundPart> = emptyList(),
    val arabicMeaning: String = "",
    val englishDefinition: String = "",
    val explanationArabic: String = "",
    val example: String = "",
    val exampleArabic: String = ""
)

@Immutable
@Serializable
data class WordEntry(
    val word: String,
    val displayWord: String = word,
    val isArabicWord: Boolean = false,
    val lang: String = "en",
    val transliteration: String = "",
    val vocalizedForms: List<String> = emptyList(),
    val reverseArabicGroups: List<ArabicVocalizedGroup> = emptyList(),
    val usIpa: String = "",
    val ukIpa: String = "",
    val usAudioUrl: String? = null,
    val ukAudioUrl: String? = null,
    val tags: List<String> = emptyList(),
    val frequencyRank: Int = Int.MAX_VALUE,
    val wordForms: List<WordFormItem> = emptyList(),
    val shortEnglishEquivalents: List<String> = emptyList(),
    val shortArabicMeanings: List<String> = emptyList(),
    val shortArabicIsAi: Boolean = false,
    val shortArabicSource: String = "",
    val machineTranslations: List<String> = emptyList(),
    val missingTranslationPack: Boolean = false,
    val posGroups: List<PosSenseGroup> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
    val collocations: List<String> = emptyList(),
    val compoundExpressions: List<String> = emptyList(),
    val idioms: List<String> = emptyList(),
    val prepositionsAndPhrases: List<String> = emptyList(),
    val phrasalVerbsAndIdioms: List<PhraseDetailItem> = emptyList(),
    val wordFamily: List<WordFamilyItem> = emptyList(),
    val confusableCandidates: List<ConfusableCandidate> = emptyList(),
    val confusableDetails: Map<String, ConfusableWordDetail> = emptyMap(),
    val generalTerms: List<String> = emptyList(),
    val specificTerms: List<String> = emptyList(),
    val relatedWords: List<String> = emptyList(),
    val relatedTerms: List<RelatedTermItem> = emptyList(),
    val dialectVariants: List<VariantChipItem> = emptyList(),
    val relatedExplanations: Map<String, String> = emptyMap(),
    val tatoebaSentences: List<TatoebaSentence> = emptyList(),
    val verbForms: List<VerbFormDetail> = emptyList(),
    val derivativeOfBaseWord: String? = null,
    val inflectedFormHeader: InflectedFormHeader? = null,
    val compoundInfo: CompoundWordInfo? = null,
    val compoundAdjectives: List<String> = emptyList(),
    val compoundNouns: List<String> = emptyList(),
    val compoundVerbs: List<String> = emptyList(),
    val baseCompoundAdjectives: List<CompoundSummaryItem> = emptyList(),
    val baseCompoundNouns: List<CompoundSummaryItem> = emptyList(),
    val baseCompoundVerbs: List<CompoundSummaryItem> = emptyList(),
    val colloquialArabic: List<ColloquialArabicVariant> = emptyList(),
    val informalSlang: List<InformalSlangItem> = emptyList(),
    val usefulPhrases: List<PhraseDetailItem> = emptyList(),
    val expressions: List<ExpressionRow> = emptyList(),
    val nearbyWords: List<RelatedTermItem> = emptyList(),
    val hasWiktionaryAttribution: Boolean = false,
    val hasTatoebaAttribution: Boolean = false,
    val isFromOfflinePack: Boolean = false,
    val isFromCache: Boolean = false
)

@Immutable
@Serializable
data class SearchSuggestion(
    val word: String,
    val partOfSpeech: String = "",
    val summaryDefinition: String = "",
    val posPreview: String = "",
    val frequencyRank: Int = Int.MAX_VALUE,
    val usAudioUrl: String? = null,
    val ukAudioUrl: String? = null,
    val isArabic: Boolean = false,
    val isLocal: Boolean = false,
    val isIdiom: Boolean = false
)

@Immutable
data class AwlWordItem(
    val word: String,
    val phonetic: String = "",
    val summaryDefinition: String = "",
    val usAudioUrl: String? = null,
    val ukAudioUrl: String? = null
)

@Immutable
@Serializable
data class ContextualWordChip(
    val word: String,
    val meaning: String = "",
    val preferredSenseHint: String? = null
)

@Immutable
data class SentenceLookupResult(
    val originalText: String,
    val isArabicInput: Boolean,
    val machineTranslation: String? = null,
    val missingTranslationPack: Boolean = false,
    val wordChips: List<String> = emptyList(),
    val contextualWordChips: List<ContextualWordChip> = emptyList(),
    val detectedIdioms: List<DetectedIdiom> = emptyList(),
    val tatoebaSentences: List<TatoebaSentence> = emptyList(),
    val isUpdating: Boolean = false,
    val directPhraseEntryAvailable: Boolean = false
)

@Immutable
data class LiveSearchPage(
    val items: List<SearchSuggestion>,
    val hasMore: Boolean = false
)
