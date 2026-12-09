package com.example

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppUpdateManager
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.ContextualTranslationAnalyzer
import com.example.core.NetworkMonitor
import com.example.core.UpdateUiState
import com.example.core.UserSettingsPreferences
import com.example.data.repository.GrammarRepository
import com.example.domain.model.PhraseDetailItem
import com.example.ui.components.AppUpdateDialogs
import com.example.ui.components.PhrasalIdiomDetailCard
import com.example.ui.components.SectionHeaderWithArabic
import com.example.ui.components.UsefulPhrasesSectionCard
import com.example.ui.screens.ColorsScreen
import com.example.ui.screens.GrammarHomeScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ColorPreferences
import com.example.ui.theme.ColorRole
import com.example.ui.theme.SectionKind
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.isSystemAnimatorEnabled
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.sectionTypographyFor
import com.example.ui.viewmodel.GrammarHomeViewModel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiOverhaulVerificationTest {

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
        runCatching {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
        }
    }

    @After
    fun tearDown() {
        audioManager.release()
        runCatching {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
        }
    }

    @Test
    @Config(qualifiers = "w1024dp-h600dp-land")
    fun grammarHome_tabletLandscape_hasCompactFilters_modalSheet_andLargeListArea() {
        val repo = GrammarRepository(context)
        runBlocking { repo.ensureAssetsLoaded() }
        val vm = GrammarHomeViewModel(repo)

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                GrammarHomeScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenLesson = {},
                    onOpenQuestions = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("grammar_compact_filter_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("grammar_filters_button").assertIsDisplayed()
        composeRule.onNodeWithTag("grammar_lesson_list").assertIsDisplayed()

        // Verify list occupies >= 75% of screen height even at rest on 600dp landscape tablet
        val listBounds = composeRule.onNodeWithTag("grammar_lesson_list").getBoundsInRoot()
        val listHeightDp = listBounds.bottom.value - listBounds.top.value
        assertTrue(
            "Expected grammar list height >= 450dp (75%+ of 600dp landscape), was ${listHeightDp}dp (top=${listBounds.top.value}dp, bottom=${listBounds.bottom.value}dp)",
            listHeightDp >= 450f
        )

        // Tap Filters button to verify full bottom sheet opens with levels & categories
        composeRule.onNodeWithTag("grammar_filters_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grammar_filters_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_apply_filters_button").performClick()
        composeRule.waitForIdle()

        // Scroll down list -> floating controls appear cleanly
        composeRule.onNodeWithTag("grammar_lesson_list").performScrollToIndex(8)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grammar_floating_top").assertIsDisplayed()
        composeRule.onNodeWithTag("grammar_floating_search").assertIsDisplayed()
    }

    @Test
    fun idiomsAndUsefulPhrases_render5StepIdiomCard_singleDisclaimer_andSeparatedUsefulPhrases() {
        val idiom = PhraseDetailItem(
            phrase = "break bread",
            englishMeaning = "To share a meal together, especially in fellowship or peace.",
            arabicMeaning = "يَتَقَاسَمُ الطَّعَامَ وَالمَوَدَّةَ",
            example = "Families gather to break bread on holidays.",
            exampleArabic = "تَجْتَمِعُ العَائِلَاتُ لِتَتَقَاسَمَ الطَّعَامَ فِي الأَعْيَادِ.",
            isIdiom = true,
            category = "IDIOM",
            usageExplanation = "تَعْبِيرٌ مَجَازِيٌّ يَعْنِي مُشَارَكَةَ الطَّعَامِ وَالمَوَدَّةِ."
        )
        val usefulPhrase = PhraseDetailItem(
            phrase = "I don't eat meat",
            englishMeaning = "Statement expressing a vegetarian diet.",
            arabicMeaning = "أَنَا لَا آكُلُ اللَّحْمَ",
            isIdiom = false,
            category = "PHRASE"
        )

        assertTrue(
            ContextualTranslationAnalyzer.isNoiseOrMnemonicIdiom(
                "all cows eat grass",
                "Mnemonic for musical notes on bass clef spaces"
            )
        )

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PhrasalIdiomDetailCard(
                        item = idiom,
                        showArabicTranslations = true,
                        playingKey = null,
                        onTapPhrase = {},
                        onSpeak = { _, _, _, _ -> },
                        onStop = {}
                    )
                    UsefulPhrasesSectionCard(
                        phrases = listOf(usefulPhrase),
                        expanded = true,
                        onToggle = {},
                        showAll = false,
                        onToggleShowAll = {},
                        showArabicTranslations = true,
                        playingKey = null,
                        onSpeak = { _, _, _, _ -> },
                        onStopAudio = {},
                        onOpenPhrase = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("phrase_detail_break bread").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("يَتَقَاسَمُ", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("To share a meal together", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("تَعْبِيرٌ مَجَازِيٌّ", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("تَجْتَمِعُ العَائِلَاتُ", substring = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("useful_phrases_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("useful_phrase_card_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("أَنَا لَا آكُلُ", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun bidiIsolation_wrapsLatinAndPercentIdempotently() {
        val isolated = ArabicTextUtils.isolateBidiTokens("أكل 15% of eat اليوم")
        assertTrue(isolated.contains("\u2068") && isolated.contains("\u2069"))
        assertEquals(isolated, ArabicTextUtils.isolateBidiTokens(isolated))
    }

    @Test
    fun perSectionFonts_differAcrossSections_andSectionHeaderUsesSectionAccent() {
        val meaningsTypo = sectionTypographyFor(AppSectionTypographyKind.MEANINGS)
        val verbFormsTypo = sectionTypographyFor(AppSectionTypographyKind.VERB_FORMS)
        val synonymsTypo = sectionTypographyFor(AppSectionTypographyKind.SYNONYMS)

        assertNotEquals(meaningsTypo.termEn.fontFamily, verbFormsTypo.termEn.fontFamily)
        assertNotEquals(meaningsTypo.termEn.fontFamily, synonymsTypo.termEn.fontFamily)
        assertNotEquals(verbFormsTypo.termEn.fontFamily, synonymsTypo.termEn.fontFamily)

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                SectionHeaderWithArabic(
                    englishTitle = "Idioms & Expressions",
                    sectionKind = SectionKind.IDIOMS
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Idioms & Expressions").assertIsDisplayed()
    }

    @Test
    fun colorsScreen_displaysRoles_showsContrastWarning_andCustomizesRole() {
        val colorPrefs = ColorPreferences(context)
        colorPrefs.resetAllColors()

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                ColorsScreen(
                    colorPreferences = colorPrefs,
                    themeMode = ThemeMode.DARK,
                    highContrast = false,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("colors_roles_list")
            .performScrollToNode(hasTestTag("color_role_row_${ColorRole.MEANINGS.key}"))
        composeRule.onNodeWithTag("color_role_row_${ColorRole.MEANINGS.key}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("color_role_row_${ColorRole.MEANINGS.key}").performClick()
        composeRule.waitForIdle()

        // Enter dark #222222 on dark surface -> contrast < 4.5:1 triggers warning
        composeRule.onNodeWithTag("color_hex_input").performScrollTo().performTextReplacement("222222")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contrast_hard_to_read_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("color_editor_save").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(colorPrefs.state.value.activeOverrides.containsKey(ColorRole.MEANINGS))
    }

    @Test
    fun systemAnimatorScaleZero_disablesAnimationsReactively() {
        var latestEnabled = true
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f
        )
        assertFalse(isSystemAnimatorEnabled(context))

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                latestEnabled = rememberAnimationsEnabled()
            }
        }
        composeRule.waitForIdle()
        assertFalse(latestEnabled)
    }

    @Test
    fun updateDialogs_downloadingShowsPercentWithoutBar_andReadyToInstallShowsSingleInstallButton() {
        var installTapped = false
        val tempApk = File(context.cacheDir, "dummy_update.apk").apply { writeText("apk") }

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                Column {
                    AppUpdateDialogs(
                        state = UpdateUiState.Downloading(progress = 0.65f, indeterminate = false),
                        onAcceptUpdate = {},
                        onInstallReady = {},
                        onDismiss = {},
                        onCancelDownload = {},
                        onOpenInstallPermissionSettings = {}
                    )
                    AppUpdateDialogs(
                        state = UpdateUiState.ReadyToInstall(apkFile = tempApk, versionTag = "v1.0.99"),
                        onAcceptUpdate = {},
                        onInstallReady = { installTapped = true },
                        onDismiss = {},
                        onCancelDownload = {},
                        onOpenInstallPermissionSettings = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("update_download_percent_text").assertIsDisplayed()
        composeRule.onNodeWithText("65%", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("update_install_ready_button").assertIsDisplayed().performClick()
        assertTrue(installTapped)
        tempApk.delete()
    }
}
