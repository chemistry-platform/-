package com.example.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class GrammarRuleUse(
    val number: Int,
    val descriptionEn: String,
    val descriptionAr: String
)

@Immutable
@Serializable
data class GrammarExample(
    val sentenceEn: String,
    val sentenceAr: String,
    val translationEn: String,
    val translationAr: String,
    val highlightWord: String? = null,
    val audioUrl: String? = null,
    val isCorrect: Boolean = true
)

@Immutable
@Serializable
data class GrammarWordPattern(
    val wordEn: String,
    val wordAr: String,
    val patternEn: String,
    val patternAr: String,
    val exampleEn: String,
    val exampleAr: String
)

@Immutable
@Serializable
data class GrammarLesson(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val category: String,
    val level: String, // A1, A2, B1, B2, C1, C2
    val curriculum: String, // General, Egyptian Secondary, British
    val overviewEn: String,
    val overviewAr: String,
    val formEn: String,
    val formAr: String,
    val rules: List<GrammarRuleUse> = emptyList(),
    val examples: List<GrammarExample> = emptyList(),
    val comparisonNotesEn: String = "",
    val comparisonNotesAr: String = "",
    val commonMistakesEn: List<String> = emptyList(),
    val commonMistakesAr: List<String> = emptyList(),
    val watchOutEn: String = "",
    val watchOutAr: String = "",
    val arabicVsEnglishEn: String = "",
    val arabicVsEnglishAr: String = "",
    val wordList: List<GrammarWordPattern> = emptyList(),
    val aliasesEn: List<String> = emptyList(),
    val aliasesAr: List<String> = emptyList()
)

@Immutable
@Serializable
data class GrammarQuestion(
    val id: String,
    val lessonId: String,
    val questionType: String, // MCQ, FillIn, CorrectVerbs, ErrorSpotting, Rewrite, Transformation
    val promptEn: String,
    val promptAr: String,
    val options: List<String> = emptyList(),
    val correctAnswer: String,
    val explanationEn: String,
    val explanationAr: String,
    val curriculumTag: String // Egyptian Secondary, British, General
)
