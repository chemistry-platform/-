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
    fun grammarAssets_have1063UniqueLessons26CategoriesAllCurriculumsAndLevels() {
        val lessons = loadGzipJson<GrammarLesson>("grammar_lessons.json.gz")
        val questions = loadGzipJson<GrammarQuestion>("grammar_questions.json.gz")

        assertEquals("Expected exact 1,063 complete grammar lessons", 1063, lessons.size)
        assertEquals("Expected exact 5,315 grammar quiz questions (5 per lesson)", 5315, questions.size)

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

        val curriculums = lessons.map { it.curriculum }.toSet()
        assertTrue(
            "All 3 curriculums must be represented: $curriculums",
            curriculums.containsAll(setOf("General", "Egyptian Secondary", "British"))
        )

        val levels = lessons.map { it.level }.toSet()
        assertTrue(
            "All CEFR levels A1-C1 must be represented: $levels",
            levels.containsAll(setOf("A1", "A2", "B1", "B2", "C1"))
        )

        lessons.forEach { lesson ->
            assertTrue("Blank titleEn in ${lesson.id}", lesson.titleEn.isNotBlank())
            assertTrue("Blank titleAr in ${lesson.id}", lesson.titleAr.isNotBlank())
            assertTrue("Blank overviewEn in ${lesson.id}", lesson.overviewEn.isNotBlank())
            assertTrue("Blank overviewAr in ${lesson.id}", lesson.overviewAr.isNotBlank())
            assertTrue("Blank formEn in ${lesson.id}", lesson.formEn.isNotBlank())
            assertTrue("Blank formAr in ${lesson.id}", lesson.formAr.isNotBlank())
            assertTrue("Expected >= 2 rules in ${lesson.id}", lesson.rules.size >= 2)
            assertTrue("Expected >= 2 examples in ${lesson.id}", lesson.examples.size >= 2)
            assertTrue(
                "Missing bilingual common mistakes in ${lesson.id}",
                lesson.commonMistakesEn.isNotEmpty() && lesson.commonMistakesAr.isNotEmpty()
            )
            lesson.rules.forEach { rule ->
                assertTrue("Blank rule EN in ${lesson.id}", rule.descriptionEn.isNotBlank())
                assertTrue("Blank rule AR in ${lesson.id}", rule.descriptionAr.isNotBlank())
            }
            lesson.examples.forEach { ex ->
                assertTrue("Blank example EN in ${lesson.id}", ex.sentenceEn.isNotBlank())
                assertTrue("Blank example AR in ${lesson.id}", ex.sentenceAr.isNotBlank())
            }
        }
    }

    @Test
    fun grammarQuestions_everyLessonHasValidDistinctQuestionsWithZeroPlaceholders() {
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

        val bannedPrefixes = listOf(
            "Valid form:",
            "Valid usage:",
            "Unchanged:",
            "Incorrect:",
            "Incorrect form:",
            "Still wrong:",
            "Avoid:",
            "Wrong pair:",
            "Wrong choice:",
            "Wrong form:",
            "Wrong usage:",
            "Wrong pattern:",
            "Non-standard:",
            "Natural usage:",
            "Accepted usage:",
            "Accepted form:",
            "Correct example:",
            "Invalid:",
            "Invalid form:",
            "Unnatural:",
            "Standard:",
            "Keep error:",
            "Repeat error:"
        )

        questions.forEach { q ->
            assertTrue("Orphan question ${q.id} for ${q.lessonId}", q.lessonId in lessonIds)
            assertTrue("Blank promptEn in ${q.id}", q.promptEn.isNotBlank())
            assertTrue("Blank promptAr in ${q.id}", q.promptAr.isNotBlank())
            assertTrue("Blank correctAnswer in ${q.id}", q.correctAnswer.isNotBlank())
            assertTrue("Blank explanationEn in ${q.id}", q.explanationEn.isNotBlank())
            assertTrue("Blank explanationAr in ${q.id}", q.explanationAr.isNotBlank())
            if (q.options.isNotEmpty()) {
                assertTrue("Expected >= 3 options in ${q.id}", q.options.size >= 3)
                assertEquals("Duplicate options in ${q.id}", q.options.size, q.options.distinct().size)
                assertTrue("correctAnswer missing from options in ${q.id}", q.correctAnswer in q.options)
                q.options.forEach { opt ->
                    assertFalse(
                        "Mechanical placeholder option in ${q.id}: $opt",
                        bannedPrefixes.any { opt.startsWith(it) } ||
                            (opt.startsWith("Wrong:") && !opt.contains("Right:")) ||
                            opt.contains("(unchanged)") ||
                            opt.contains("keep as is")
                    )
                }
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
