package com.example

import com.example.core.ArabicTextUtils
import com.example.core.VerbFormsGenerator
import com.example.domain.model.GrammarLesson
import com.example.domain.model.GrammarQuestion
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.zip.GZIPInputStream

class GrammarAndVerbFormsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun resolveAssetFile(fileName: String): File {
        val candidates = listOf(
            File("src/main/assets/$fileName"),
            File("app/src/main/assets/$fileName")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not find $fileName in ${candidates.map { it.absolutePath }}")
    }

    private inline fun <reified T> loadGzipJson(fileName: String): List<T> {
        val file = resolveAssetFile(fileName)
        return file.inputStream().use { raw ->
            GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).use { reader ->
                json.decodeFromString<List<T>>(reader.readText())
            }
        }
    }

    private fun searchLessonsLikeRepository(
        lessons: List<GrammarLesson>,
        query: String
    ): List<GrammarLesson> {
        val trimmed = query.trim()
        val queryLower = trimmed.lowercase(Locale.US)
        val isArabicQuery = ArabicTextUtils.containsArabicLetters(trimmed)
        val queryNormAr = if (isArabicQuery) {
            ArabicTextUtils.normalizeArabicForMatching(trimmed)
        } else {
            ""
        }
        return lessons.filter { lesson ->
            if (isArabicQuery) {
                ArabicTextUtils.normalizeArabicForMatching(lesson.titleAr).contains(queryNormAr) ||
                    ArabicTextUtils.normalizeArabicForMatching(lesson.overviewAr).contains(queryNormAr) ||
                    ArabicTextUtils.normalizeArabicForMatching(lesson.category).contains(queryNormAr) ||
                    lesson.aliasesAr.any {
                        ArabicTextUtils.normalizeArabicForMatching(it).contains(queryNormAr)
                    }
            } else {
                lesson.titleEn.lowercase(Locale.US).contains(queryLower) ||
                    lesson.overviewEn.lowercase(Locale.US).contains(queryLower) ||
                    lesson.category.lowercase(Locale.US).contains(queryLower) ||
                    lesson.aliasesEn.any { it.lowercase(Locale.US).contains(queryLower) }
            }
        }
    }

    @Test
    fun grammarAssets_haveOver1000UniqueLessonsAnd26Categories() {
        val lessons = loadGzipJson<GrammarLesson>("grammar_lessons.json.gz")
        val questions = loadGzipJson<GrammarQuestion>("grammar_questions.json.gz")

        assertTrue("Expected >= 1000 lessons, got ${lessons.size}", lessons.size >= 1000)
        assertTrue("Expected >= 5000 questions, got ${questions.size}", questions.size >= 5000)

        val ids = lessons.map { it.id }
        val titlesEn = lessons.map { it.titleEn.trim() }
        val titlesAr = lessons.map { it.titleAr.trim() }
        assertEquals("Duplicate lesson IDs detected", lessons.size, ids.toSet().size)
        assertEquals("Duplicate titleEn detected", lessons.size, titlesEn.toSet().size)
        assertEquals("Duplicate titleAr detected", lessons.size, titlesAr.toSet().size)

        val expectedCategories = setOf(
            "Foundations",
            "Nouns",
            "Pronouns",
            "Articles, determiners and quantifiers",
            "Adjectives including compound adjectives",
            "Adverbs",
            "Verb forms and all tenses and aspects",
            "Modals including past modals and deduction",
            "Verb patterns (gerunds, infinitives, take-objects)",
            "Phrasal verbs (common per verb)",
            "Passive and causative",
            "Conditionals and wishes",
            "Direct and indirect speech",
            "Questions, negation and tags",
            "Clauses and sentence structure",
            "Linking words and discourse markers",
            "Prepositions and collocations",
            "Inversion, cleft sentences and emphasis",
            "Comparison and correlatives",
            "Gerunds, infinitives and participles in depth",
            "Word formation",
            "Spelling and punctuation",
            "Style, register, spoken vs written, slang",
            "Common errors and confusing word pairs",
            "History of English grammar",
            "Exam skills (Egyptian Secondary & British)"
        )
        val actualCategories = lessons.map { it.category }.toSet()
        assertEquals(expectedCategories, actualCategories)

        lessons.forEach { lesson ->
            assertTrue("Blank titleEn in ${lesson.id}", lesson.titleEn.isNotBlank())
            assertTrue("Blank titleAr in ${lesson.id}", lesson.titleAr.isNotBlank())
            assertTrue("Blank overviewEn in ${lesson.id}", lesson.overviewEn.isNotBlank())
            assertTrue("Blank overviewAr in ${lesson.id}", lesson.overviewAr.isNotBlank())
            assertTrue("Blank formEn in ${lesson.id}", lesson.formEn.isNotBlank())
            assertTrue("Blank formAr in ${lesson.id}", lesson.formAr.isNotBlank())
            assertTrue("Missing rules in ${lesson.id}", lesson.rules.isNotEmpty())
            assertTrue("Missing examples in ${lesson.id}", lesson.examples.isNotEmpty())
        }
    }

    @Test
    fun grammarQuestions_everyLessonHasValidDistinctQuestions() {
        val lessons = loadGzipJson<GrammarLesson>("grammar_lessons.json.gz")
        val questions = loadGzipJson<GrammarQuestion>("grammar_questions.json.gz")

        val lessonIds = lessons.map { it.id }.toSet()
        val questionIds = questions.map { it.id }
        assertEquals("Duplicate question IDs detected", questions.size, questionIds.toSet().size)

        val questionsByLesson = questions.groupBy { it.lessonId }
        lessons.forEach { lesson ->
            val lessonQuestions = questionsByLesson[lesson.id].orEmpty()
            assertTrue(
                "Expected >= 5 questions for ${lesson.id}, found ${lessonQuestions.size}",
                lessonQuestions.size >= 5
            )
        }

        questions.forEach { q ->
            assertTrue("Orphan question ${q.id} for ${q.lessonId}", q.lessonId in lessonIds)
            assertTrue("Blank promptEn in ${q.id}", q.promptEn.isNotBlank())
            assertTrue("Blank promptAr in ${q.id}", q.promptAr.isNotBlank())
            assertTrue("Blank correctAnswer in ${q.id}", q.correctAnswer.isNotBlank())
            assertTrue("Blank explanationEn in ${q.id}", q.explanationEn.isNotBlank())
            assertTrue("Blank explanationAr in ${q.id}", q.explanationAr.isNotBlank())
            if (q.options.isNotEmpty()) {
                assertEquals("Duplicate options in ${q.id}", q.options.size, q.options.distinct().size)
                assertTrue("correctAnswer missing from options in ${q.id}", q.correctAnswer in q.options)
            }
        }
    }

    @Test
    fun grammarSearch_worksSymmetricallyForEnglishAndArabic() {
        val lessons = loadGzipJson<GrammarLesson>("grammar_lessons.json.gz")

        val enIf = searchLessonsLikeRepository(lessons, "if")
        val arLo = searchLessonsLikeRepository(lessons, "لو")
        val arShart = searchLessonsLikeRepository(lessons, "شرط")
        assertTrue(enIf.any { it.category == "Conditionals and wishes" })
        assertTrue(arLo.any { it.category == "Conditionals and wishes" })
        assertTrue(arShart.any { it.category == "Conditionals and wishes" })

        val enPassive = searchLessonsLikeRepository(lessons, "passive")
        val arPassive = searchLessonsLikeRepository(lessons, "مبني للمجهول")
        assertTrue(enPassive.any { it.category == "Passive and causative" })
        assertTrue(arPassive.any { it.category == "Passive and causative" })

        val enPhrasal = searchLessonsLikeRepository(lessons, "phrasal")
        val arPhrasal = searchLessonsLikeRepository(lessons, "أفعال مركبة")
        assertTrue(enPhrasal.any { it.category == "Phrasal verbs (common per verb)" })
        assertTrue(arPhrasal.any { it.category == "Phrasal verbs (common per verb)" })
    }

    @Test
    fun verbFormsGenerator_handlesIrregularRegularAndArabicVerbs() {
        val eatForms = VerbFormsGenerator.generateEnglishVerbForms("eat", "يأكل")
        assertEquals(5, eatForms.size)
        assertEquals("eat", eatForms[0].wordForm)
        assertEquals("eats", eatForms[1].wordForm)
        assertEquals("ate", eatForms[2].wordForm)
        assertEquals("eaten", eatForms[3].wordForm)
        assertEquals("eating", eatForms[4].wordForm)
        assertTrue(eatForms.all { it.exampleSentence.isNotBlank() && it.sentenceTranslation.isNotBlank() })

        val runForms = VerbFormsGenerator.generateEnglishVerbForms("run")
        assertEquals(listOf("run", "runs", "ran", "run", "running"), runForms.map { it.wordForm })

        val goForms = VerbFormsGenerator.generateEnglishVerbForms("go")
        assertEquals(listOf("go", "goes", "went", "gone", "going"), goForms.map { it.wordForm })

        val studyForms = VerbFormsGenerator.generateEnglishVerbForms("study", "يدرس")
        assertEquals(listOf("study", "studies", "studied", "studied", "studying"), studyForms.map { it.wordForm })

        val bakeForms = VerbFormsGenerator.generateEnglishVerbForms("bake", "يخبز")
        assertEquals(listOf("bake", "bakes", "baked", "baked", "baking"), bakeForms.map { it.wordForm })

        assertEquals("eat", VerbFormsGenerator.resolveEnglishDerivativeBase("ate")?.first)
        assertEquals("write", VerbFormsGenerator.resolveEnglishDerivativeBase("written")?.first)

        val katabaWithTashkeel = VerbFormsGenerator.generateArabicVerbForms("كَتَبَ")
        assertEquals(6, katabaWithTashkeel.size)
        assertNotNull(katabaWithTashkeel.firstOrNull { it.formName == "Past" && it.wordForm == "كَتَبَ" })

        val nonCuratedArabic = VerbFormsGenerator.generateArabicVerbForms("مشي")
        assertFalse(nonCuratedArabic.any { it.wordForm.contains("كَتَبَ") })
        assertTrue(nonCuratedArabic.isEmpty())
    }
}
