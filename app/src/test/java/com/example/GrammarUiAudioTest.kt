package com.example

import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.core.AudioPlayerManager
import com.example.core.UserSettingsPreferences
import com.example.domain.model.GrammarExample
import com.example.domain.model.GrammarLesson
import com.example.domain.model.GrammarQuestion
import com.example.domain.model.GrammarRuleUse
import com.example.domain.model.GrammarWordPattern
import com.example.ui.screens.GrammarLessonScreen
import com.example.ui.screens.GrammarQuestionsScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.ThemeMode
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GrammarUiAudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var settings: UserSettingsPreferences
    private lateinit var audioManager: AudioPlayerManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        settings = UserSettingsPreferences(context)
        audioManager = AudioPlayerManager(
            context = context,
            okHttpClient = OkHttpClient(),
            settingsPreferences = settings
        )
    }

    @After
    fun tearDown() {
        audioManager.release()
    }

    private fun sampleLesson(): GrammarLesson = GrammarLesson(
        id = "present_simple_ui_test",
        titleEn = "Present Simple",
        titleAr = "المضارع البسيط",
        category = "Verb forms and all tenses and aspects",
        level = "A1",
        curriculum = "Egyptian Secondary",
        overviewEn = "Used for habits, facts, and timetables.",
        overviewAr = "يُستخدم للعادات والحقائق والمواعيد الثابتة.",
        formEn = "Subject + base verb (+ s/es with he/she/it)",
        formAr = "الفاعل + المصدر (+ s/es مع الضمائر المفردة)",
        rules = listOf(
            GrammarRuleUse(1, "Add -s or -es for third-person singular.", "أضف -s أو -es مع المفرد الغائب."),
            GrammarRuleUse(2, "Use do/does in questions and negatives.", "استخدم do/does في السؤال والنفي.")
        ),
        examples = listOf(
            GrammarExample(
                sentenceEn = "The train leaves at six.",
                sentenceAr = "يغادر القطار في السادسة.",
                translationEn = "Timetable use.",
                translationAr = "استخدام جدول المواعيد.",
                isCorrect = true
            ),
            GrammarExample(
                sentenceEn = "She go to school every day.",
                sentenceAr = "جملة خاطئة للمقارنة.",
                translationEn = "Missing -es.",
                translationAr = "ينقصها -es.",
                isCorrect = false
            )
        ),
        comparisonNotesEn = "Compare Present Simple habits with Present Continuous actions happening now.",
        comparisonNotesAr = "قارن بين المضارع البسيط للعادات والمضارع المستمر لما يحدث الآن.",
        commonMistakesEn = listOf("Forgetting -es after she/he/it."),
        commonMistakesAr = listOf("نسيان إضافة -es بعد الضمائر المفردة."),
        watchOutEn = "Stative verbs rarely take -ing.",
        watchOutAr = "أفعال الحالة نادراً ما تأخذ -ing.",
        arabicVsEnglishEn = "English uses auxiliary do/does for questions.",
        arabicVsEnglishAr = "تستخدم الإنجليزية do/does في تكوين السؤال.",
        wordList = listOf(
            GrammarWordPattern(
                wordEn = "usually",
                wordAr = "عادةً",
                patternEn = "adverb of frequency before main verb",
                patternAr = "ظرف تكرار قبل الفعل الأساسي",
                exampleEn = "I usually study at night.",
                exampleAr = "عادةً ما أذاكر ليلاً."
            )
        )
    )

    private fun sampleQuestion(): GrammarQuestion = GrammarQuestion(
        id = "q_present_simple_1",
        lessonId = "present_simple_ui_test",
        questionType = "MCQ",
        promptEn = "She ____ to school every morning.",
        promptAr = "اختر الصيغة الصحيحة للفعل.",
        options = listOf("go", "goes", "going", "gone"),
        correctAnswer = "goes",
        explanationEn = "Use -es after third-person singular she.",
        explanationAr = "نضيف -es بعد الفاعل المفرد الغائب she.",
        curriculumTag = "Egyptian Secondary"
    )

    @Test
    fun grammarLessonScreen_rendersSpeakerButtonsAcrossSectionsAndTogglesAudio() {
        val lesson = sampleLesson()
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                GrammarLessonScreen(
                    lesson = lesson,
                    audioManager = audioManager,
                    questionCount = 5,
                    onBack = {},
                    onOpenQuestions = {},
                    onOpenWord = {}
                )
            }
        }

        // Title speaker toggles playback ON then OFF
        composeRule.onNodeWithTag("grammar_title_speak").assertExists().performClick()
        assertEquals("g_title_${lesson.id}", audioManager.playingKey.value)
        composeRule.onNodeWithTag("grammar_title_speak").performClick()
        assertNull(audioManager.playingKey.value)

        // Overview & Form & Rule speakers
        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_overview_speak"))
        composeRule.onNodeWithTag("grammar_overview_speak").assertExists().performClick()
        assertEquals("g_ov_${lesson.id}", audioManager.playingKey.value)

        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_form_speak"))
        composeRule.onNodeWithTag("grammar_form_speak").assertExists().performClick()
        assertEquals("g_form_${lesson.id}", audioManager.playingKey.value)

        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_rule_speak_0"))
        composeRule.onNodeWithTag("grammar_rule_speak_0").assertExists()

        // Example, Comparison, Mistake, Watch Out, Arabic vs English, Word + Word Example speakers
        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_ex_speak_0"))
        composeRule.onNodeWithTag("grammar_ex_speak_0").assertExists().performClick()
        assertEquals("g_ex_${lesson.id}_0", audioManager.playingKey.value)

        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_comparison_speak"))
        composeRule.onNodeWithTag("grammar_comparison_speak").assertExists()

        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_mistake_speak_0"))
        composeRule.onNodeWithTag("grammar_mistake_speak_0").assertExists()

        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_watch_speak"))
        composeRule.onNodeWithTag("grammar_watch_speak").assertExists()

        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_ar_vs_en_speak"))
        composeRule.onNodeWithTag("grammar_ar_vs_en_speak").assertExists()

        composeRule.onNodeWithTag("grammar_lesson_content")
            .performScrollToNode(hasTestTag("grammar_word_ex_speak_0"))
        composeRule.onNodeWithTag("grammar_word_speak_0").assertExists()
        composeRule.onNodeWithTag("grammar_word_ex_speak_0").assertExists().performClick()
        assertEquals("g_wp_ex_${lesson.id}_0", audioManager.playingKey.value)
    }

    @Test
    fun grammarQuestionsScreen_speaksPromptAndExplanationAfterSubmittingAnswer() {
        val questions = listOf(sampleQuestion())
        val question = questions.first()
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                GrammarQuestionsScreen(
                    questions = questions,
                    lessonTitle = "Present Simple",
                    category = "Verb forms and all tenses and aspects",
                    audioManager = audioManager,
                    onBack = {}
                )
            }
        }

        // Question prompt speaker
        composeRule.onNodeWithTag("grammar_q_prompt_speak_${question.id}")
            .assertExists()
            .performClick()
        assertEquals("gq_prompt_${question.id}", audioManager.playingKey.value)

        // Scroll list so option & submit button sit comfortably inside 320x470 Robolectric screen
        composeRule.onNodeWithTag("grammar_option_${question.id}_1")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grammar_submit_${question.id}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("grammar_q_exp_speak_${question.id}")
            .assertExists()
            .performScrollTo()
            .performClick()
        assertEquals("gq_exp_${question.id}", audioManager.playingKey.value)

        // Tap again to stop playback
        composeRule.onNodeWithTag("grammar_q_exp_speak_${question.id}")
            .performScrollTo()
            .performClick()
        assertNull(audioManager.playingKey.value)
    }
}
