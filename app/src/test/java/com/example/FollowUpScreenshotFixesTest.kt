package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AppUpdateManager
import com.example.core.AudioPlayerManager
import com.example.core.BilingualMessage
import com.example.core.InflectionFormHelper
import com.example.core.LinguisticRanker
import com.example.core.NetworkMonitor
import com.example.core.OfflinePackManager
import com.example.core.OfflinePackState
import com.example.core.OfflineVoicePackManager
import com.example.core.SearchTraceLogger
import com.example.core.SentenceVerificationGate
import com.example.core.TranslationManager
import com.example.core.UserSettingsPreferences
import com.example.core.VerbFormsGenerator
import com.example.core.WordFormTagMapper
import com.example.data.local.AppDatabase
import com.example.data.remote.AccountRemoteApi
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUsersOutcome
import com.example.data.remote.DatamuseApi
import com.example.data.remote.FreeDictionaryApi
import com.example.data.remote.SupabaseRpcOutcome
import com.example.data.remote.TatoebaApi
import com.example.data.remote.WiktionaryApi
import com.example.data.repository.AccountRepository
import com.example.data.repository.LexiconRepository
import com.example.data.repository.WiktionaryHtmlParser
import com.example.data.repository.WordLoadState
import com.example.domain.model.PosSenseGroup
import com.example.domain.model.RelatedTermItem
import com.example.domain.model.SenseItem
import com.example.domain.model.VariantChipItem
import com.example.domain.model.VerbFormDetail
import com.example.domain.model.WordEntry
import com.example.domain.model.WordFormItem
import com.example.ui.components.HeadwordCard
import com.example.ui.components.PosGroupCard
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.WordDetailScreen
import com.example.ui.theme.ARABIC_BLUE
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.ContrastMath
import com.example.ui.theme.DarkSemanticColors
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.EXAMPLE_AR
import com.example.ui.theme.HighContrastDarkSemanticColors
import com.example.ui.theme.HighContrastLightSemanticColors
import com.example.ui.theme.LightExampleAr
import com.example.ui.theme.LightSemanticColors
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightSurfaceElevated
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.viewmodel.MoreViewModel
import com.example.ui.viewmodel.SearchScreenMode
import com.example.ui.viewmodel.WordDetailViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FollowUpScreenshotFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var okHttp: OkHttpClient
    private lateinit var settings: UserSettingsPreferences
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var translationManager: TranslationManager
    private lateinit var audioManager: AudioPlayerManager
    private lateinit var repository: LexiconRepository
    private lateinit var packManager: OfflinePackManager

    @Before
    fun setUp() {
        SearchTraceLogger.clear()
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("offline_pack_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        okHttp = OkHttpClient.Builder()
            .connectTimeout(50, TimeUnit.MILLISECONDS)
            .readTimeout(50, TimeUnit.MILLISECONDS)
            .build()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val offlineRetrofit = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:1/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        val offlineScalar = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:1/")
            .client(okHttp)
            .build()
        settings = UserSettingsPreferences(context)
        networkMonitor = NetworkMonitor(context)
        translationManager = TranslationManager(context, networkMonitor, settings)
        audioManager = AudioPlayerManager(context, okHttp, settings)
        repository = LexiconRepository(
            dao = db.lexiconDao(),
            dictionaryApi = offlineRetrofit.create(FreeDictionaryApi::class.java),
            datamuseApi = offlineRetrofit.create(DatamuseApi::class.java),
            wiktionaryApi = offlineScalar.create(WiktionaryApi::class.java),
            tatoebaApi = offlineScalar.create(TatoebaApi::class.java),
            translationManager = translationManager,
            audioPlayerManager = audioManager,
            networkMonitor = networkMonitor
        )
        packManager = OfflinePackManager(
            context = context,
            dao = db.lexiconDao(),
            okHttpClient = okHttp,
            networkMonitor = networkMonitor,
            onPackCacheInvalidated = { repository.clearMemoryCaches() }
        )
    }

    @After
    fun tearDown() {
        audioManager.release()
        db.close()
    }

    @Test
    fun wordFormTagMapper_normalizesDotsAndRejectsPluralOnVerbOnly() {
        val verbForms = listOf(
            WordFormItem("plays", "pl."),
            WordFormItem("plays", "3rd sg."),
            WordFormItem("played", "pa. t."),
            WordFormItem("played", "pa. pple."),
            WordFormItem("playing", "pres. pple.")
        )
        val mappedVerbOnly = WordFormTagMapper.normalizeForms(verbForms, listOf("verb"))
        assertFalse(mappedVerbOnly.any { it.label == "Plural" })
        assertTrue(mappedVerbOnly.any { it.form == "plays" && it.label == "3rd person singular" && it.labelArabic == "المفرد الغائب" })
        assertTrue(mappedVerbOnly.any { it.form == "played" && it.label == "Past simple" && it.labelArabic == "الماضي البسيط" })
        assertTrue(mappedVerbOnly.any { it.form == "played" && it.label == "Past participle" && it.labelArabic == "التصريف الثالث" })
        assertTrue(mappedVerbOnly.any { it.form == "playing" && it.label == "Present participle" && it.labelArabic == "المضارع المستمر (V-ing)" })
        assertTrue(mappedVerbOnly.none { it.label.contains('.') })

        val nounVerbForms = WordFormTagMapper.normalizeForms(verbForms, listOf("noun", "verb"))
        assertTrue(nounVerbForms.any { it.form == "plays" && it.label == "Plural" && it.labelArabic == "الجمع" })
    }

    @Test
    fun runVsRin_protectedLemmaNeverHijackedByRareDialectTarget() = runBlocking {
        // Direct InflectionFormHelper protection on top-180 lemmas & blocked dialect targets
        assertTrue(InflectionFormHelper.isProtectedLemma("run"))
        assertTrue(InflectionFormHelper.isBlockedDialectFormOf("Alternative form of rin", "rin"))
        assertNull(InflectionFormHelper.parseFormOfGloss("past participle of rin"))

        // HTML headword form parser normalizes Wiktionary abbreviations cleanly for "run"
        val html = """
            <span class="headword-line"><i>pa. t.</i> <b>ran</b>, <i>pa. pple.</i> <b>run</b></span>
        """.trimIndent()
        val parsedForms = WiktionaryHtmlParser.parseEnglishHeadwordForms(html, "run", listOf("verb"))
        assertTrue(parsedForms.any { it.form == "ran" && it.label == "Past simple" })
        assertTrue(parsedForms.any { it.form == "run" && it.label == "Past participle" })

        // Offline pack with "run" + "rin": searching "run" shows "run" lemma meanings, zero "رين" hijack
        val packJson = """
            {
              "version": 5,
              "packSchemaVersion": 5,
              "packBuildId": "test-build-001",
              "generated_at": "2026-12-08T10:00:00Z",
              "words": [
                {
                  "word": "run",
                  "lang": "en",
                  "rank": 50,
                  "forms": [
                    {"form": "runs", "label": "3rd sg."},
                    {"form": "ran", "label": "pa. t."},
                    {"form": "run", "label": "pa. pple."},
                    {"form": "running", "label": "pres. pple."}
                  ],
                  "variants": [
                    {"word": "rin", "label": "Scotland dialect", "labelArabic": "لهجة اسكتلندية"},
                    {"word": "ran", "label": "nonstandard form", "labelArabic": "صيغة غير قياسية"}
                  ],
                  "senses": [
                    {
                      "pos": "verb",
                      "def": "To move quickly on foot.",
                      "ar": "يَجْرِي؛ يَرْكُض",
                      "exp": "التحرك بسرعة باستخدام القدمين.",
                      "ex": "They run every morning.",
                      "exAr": "يَجْرُونَ كُلَّ صَبَاحٍ.",
                      "verified": true
                    }
                  ]
                }
              ],
              "idioms": [],
              "reverse_ar": []
            }
        """.trimIndent()
        packManager.importPackFromJsonStream(ByteArrayInputStream(packJson.toByteArray()))
        val state = repository.observeWordEntry("run")
            .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
        assertNull(state.entry.inflectedFormHeader)
        assertTrue(state.entry.posGroups.any { g ->
            g.senses.any { (it.definitionArabic ?: "").contains("يَجْرِي") }
        })
        assertFalse(state.entry.dialectVariants.any { it.word.equals("rin", ignoreCase = true) || it.word.equals("ran", ignoreCase = true) })
    }

    @Test
    fun humanRelatedTerms_andBroaderNarrowerTitle_verifiedInPackAndUi() {
        val packJson = """
            {
              "version": 5,
              "packSchemaVersion": 5,
              "packBuildId": "test-build-002",
              "words": [
                {
                  "word": "human",
                  "lang": "en",
                  "rank": 120,
                  "senses": [
                    {
                      "pos": "noun",
                      "def": "A human being; a person.",
                      "ar": "إِنْسَان؛ بَشَر",
                      "verified": true
                    }
                  ],
                  "related": ["humanity", "humankind"],
                  "relatedTerms": [
                    {
                      "term": "humanity",
                      "pos": "noun",
                      "ar": "الإِنْسَانِيَّة؛ البَشَرِيَّة",
                      "def": "The human race or the quality of being humane.",
                      "ex": "Shared humanity unites people.",
                      "exAr": "الإِنْسَانِيَّةُ المُشْتَرَكَةُ تَجْمَعُ النَّاسَ."
                    },
                    {
                      "term": "humane",
                      "pos": "adjective",
                      "ar": "إِنْسَانِيّ؛ رَحِيم",
                      "def": "Having or showing compassion or benevolence.",
                      "ex": "The shelter ensures humane care.",
                      "exAr": "يَضْمَنُ المَأْوَى رِعَايَةً رَحِيمَةً."
                    }
                  ]
                }
              ],
              "idioms": [],
              "reverse_ar": []
            }
        """.trimIndent()
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(packJson.toByteArray()))
        }

        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "human",
            offlinePackManager = packManager
        )
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                WordDetailScreen(
                    viewModel = vm,
                    audioManager = audioManager,
                    onBack = {},
                    onOpenWord = { _, _, _ -> },
                    onOpenSentence = {},
                    onOpenLanguages = {}
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
            composeRule.mainClock.advanceTimeByFrame()
            vm.uiState.value is WordLoadState.Success
        }
        val success = vm.uiState.value as WordLoadState.Success
        assertEquals(2, success.entry.relatedTerms.size)
        assertEquals("humanity", success.entry.relatedTerms[0].term)

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("section_header_related_terms"))
        composeRule.onNodeWithTag("section_header_related_terms").performClick()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("related_term_humanity"))
        composeRule.onNodeWithTag("related_term_humanity").assertIsDisplayed()
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("related_term_humane"))
        composeRule.onNodeWithTag("related_term_humane").assertIsDisplayed()
    }

    @Test
    fun posGroupCard_separatesMoreMeaningsAndCollapsesRareUntilSeeMore() {
        val senses = listOf(
            SenseItem(
                index = 1,
                partOfSpeech = "verb",
                partOfSpeechArabic = "فعل",
                definition = "To engage in a game.",
                definitionArabic = "يَلْعَب",
                definitionArabicIsMachine = false,
                isVerifiedArabic = true,
                isRareOrArchaic = false
            ),
            SenseItem(
                index = 2,
                partOfSpeech = "verb",
                partOfSpeechArabic = "فعل",
                definition = "To act smoothly in a joint.",
                definitionArabic = "يَتَحَرَّك بِسَلَاسَة",
                definitionArabicIsMachine = true,
                isVerifiedArabic = false,
                isRareOrArchaic = false
            ),
            SenseItem(
                index = 3,
                partOfSpeech = "verb",
                partOfSpeechArabic = "فعل",
                definition = "(archaic) To contend or fight.",
                definitionArabic = "يُقَاتِل",
                definitionArabicIsMachine = false,
                isVerifiedArabic = true,
                isRareOrArchaic = true
            )
        )
        var showAll = false
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                PosGroupCard(
                    word = "play",
                    group = PosSenseGroup("verb", "فعل", senses),
                    showAll = showAll,
                    onToggleShowAll = { showAll = !showAll },
                    onCollapseToTen = { showAll = false },
                    showArabicTranslations = true,
                    playingKey = null,
                    chipMeanings = emptyMap(),
                    onSpeakSentence = { _, _, _, _ -> },
                    onStopAudio = {},
                    onChipClick = {},
                    onOpenWord = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pos_more_meanings_verb").assertIsDisplayed()
        composeRule.onAllNodesWithTag("pos_rare_archaic_verb").assertCountEquals(0)
        composeRule.onNodeWithTag("pos_see_more_verb").assertIsDisplayed()
    }

    @Test
    fun headwordCard_capsQuickTranslationsAt6_andHidesWordFormsWhenVerbFormsExist() {
        val senses = (1..8).map { i ->
            SenseItem(
                index = i,
                partOfSpeech = if (i <= 4) "verb" else "noun",
                partOfSpeechArabic = if (i <= 4) "فعل" else "اسم",
                definition = "Meaning $i",
                definitionArabic = "مَعْنَى $i",
                definitionArabicIsMachine = false,
                isVerifiedArabic = true
            )
        }
        val entry = WordEntry(
            word = "play",
            lang = "en",
            posGroups = listOf(
                PosSenseGroup("verb", "فعل", senses.take(4)),
                PosSenseGroup("noun", "اسم", senses.drop(4))
            ),
            wordForms = listOf(
                WordFormItem("plays", "3rd sg."),
                WordFormItem("played", "pa. t.")
            ),
            verbForms = listOf(
                VerbFormDetail(
                    formName = "Past simple",
                    formNameArabic = "الماضي البسيط",
                    wordForm = "played",
                    arabicMeaning = "لَعِبَ",
                    tenseName = "past",
                    exampleSentence = "She played well.",
                    sentenceTranslation = "لَعِبَتْ جَيِّدًا."
                )
            ),
            dialectVariants = listOf(
                VariantChipItem(word = "playe", label = "archaic", labelArabic = "قديم")
            )
        )

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    HeadwordCard(
                        entry = entry,
                        isFavorite = false,
                        audioManager = audioManager,
                        audioSpeed = 1.0f,
                        showArabicTranslations = true,
                        chipMeanings = emptyMap(),
                        onSelectSpeed = {},
                        onToggleFavorite = {},
                        onOpenAwlInfo = {},
                        onOpenWord = {},
                        onSpeak = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // English HeadwordCard shows all verified quick meanings without the legacy 6-item cap
        composeRule.onAllNodesWithText("مَعْنَى 1", substring = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("مَعْنَى 6", substring = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("مَعْنَى 7", substring = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("مَعْنَى 8", substring = true).assertCountEquals(1)
        // Word forms hidden in HeadwordCard because verbForms is non-empty (rendered in VerbFormsSection)
        composeRule.onAllNodesWithTag("headword_word_forms").assertCountEquals(0)
        // Dialect variant chip visible when scrolled into view
        composeRule.onNodeWithTag("headword_dialect_variants").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dialect_variant_playe").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun wordDetailSearchStateMachine_preventsFlashbackAndReadsCurrentQuerySynchronously() {
        val packJson = """
            {
              "version": 4,
              "packSchemaVersion": 4,
              "words": [
                {"word": "human", "lang": "en", "rank": 100, "senses": [{"pos": "noun", "def": "A human being.", "ar": "إِنْسَان", "verified": true}]},
                {"word": "go", "lang": "en", "rank": 20, "senses": [{"pos": "verb", "def": "To move or travel.", "ar": "يَذْهَب", "verified": true}]}
              ],
              "idioms": [],
              "reverse_ar": []
            }
        """.trimIndent()
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(packJson.toByteArray()))
        }

        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "human",
            offlinePackManager = packManager
        )
        val deadline1 = System.currentTimeMillis() + 5_000L
        while (vm.uiState.value !is WordLoadState.Success && System.currentTimeMillis() < deadline1) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
        }
        val firstSuccess = vm.uiState.value as WordLoadState.Success
        assertEquals("human", firstSuccess.entry.word)
        assertEquals(SearchScreenMode.SHOWING_ENTRY, vm.searchMode.value)

        // Rapid keystroke changes clear old entry immediately -> no "human" flashback
        vm.onInlineQueryChanged("g")
        assertEquals(SearchScreenMode.TYPING, vm.searchMode.value)
        assertTrue(vm.isSearchingInline.value)
        assertTrue(vm.uiState.value is WordLoadState.Loading)

        vm.onInlineQueryChanged("go")
        assertEquals(SearchScreenMode.TYPING, vm.searchMode.value)

        // Parameterless direct submit must read _inlineQuery.value ("go") synchronously
        vm.submitInlineDirectSearch()
        assertFalse(vm.isSearchingInline.value)
        val deadline2 = System.currentTimeMillis() + 5_000L
        while (
            (vm.uiState.value as? WordLoadState.Success)?.entry?.word != "go" &&
            System.currentTimeMillis() < deadline2
        ) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
        }
        val goSuccess = vm.uiState.value as WordLoadState.Success
        assertEquals("go", goSuccess.entry.word)
        assertEquals(SearchScreenMode.SHOWING_ENTRY, vm.searchMode.value)
        assertTrue(SearchTraceLogger.snapshot().any { it.source == "WordDetail" && it.event == "submit" && it.detail.contains("go") })
    }

    @Test
    fun exampleArColor_isDistinctAndReadableAcrossAllFourThemes() {
        val checks: List<Pair<Color, Color>> = listOf(
            DarkSemanticColors.exampleTranslation to DarkSurface,
            DarkSemanticColors.exampleTranslation to DarkSurfaceElevated,
            LightSemanticColors.exampleTranslation to LightSurface,
            LightSemanticColors.exampleTranslation to LightSurfaceElevated,
            HighContrastDarkSemanticColors.exampleTranslation to HighContrastDarkSemanticColors.cardSurface,
            HighContrastLightSemanticColors.exampleTranslation to HighContrastLightSemanticColors.cardSurface
        )
        for ((fg, bg) in checks) {
            assertTrue("Contrast ratio $fg on $bg below 4.5", ContrastMath.contrastRatio(fg, bg) >= 4.5)
        }
        assertEquals(EXAMPLE_AR, DarkSemanticColors.exampleTranslation)
        assertEquals(LightExampleAr, LightSemanticColors.exampleTranslation)
        assertNotEquals(ARABIC_BLUE, DarkSemanticColors.exampleTranslation)
        assertNotEquals(LightSemanticColors.definitionTranslation, LightSemanticColors.exampleTranslation)
    }

    @Test
    fun offlinePackManager_schemaV5MetadataOutdatedCheckAndCacheInvalidation() = runBlocking {
        // 1. Import old v4 pack -> must report isOutdated = true & "Pro Pack is outdated, updating"
        val oldV4Pack = """
            {
              "version": 4,
              "packSchemaVersion": 4,
              "packBuildId": "old-build-v4",
              "words": [
                {"word": "play", "lang": "en", "rank": 30, "senses": [{"pos": "verb", "def": "Old def", "ar": "قديم"}]}
              ],
              "idioms": [],
              "reverse_ar": []
            }
        """.trimIndent()
        packManager.importPackFromJsonStream(ByteArrayInputStream(oldV4Pack.toByteArray()))
        packManager.refreshStatus()
        val oldReady = packManager.state.value as OfflinePackState.Ready
        assertTrue(oldReady.isInstalled)
        assertEquals(4, oldReady.schemaVersion)
        assertTrue(oldReady.isOutdated)
        assertEquals("Pro Pack is outdated, updating", oldReady.updateCheckedMessage)

        // Warm repository caches with old entry
        val oldEntry = repository.observeWordEntry("play")
            .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
        assertEquals("Old def", oldEntry.entry.posGroups.first().senses.first().definition)

        // 2. Import new v5 pack -> clears caches, sets schemaVersion = 5 & isOutdated = false
        val newV5Pack = """
            {
              "version": 5,
              "packSchemaVersion": 5,
              "packBuildId": "new-build-v5",
              "generated_at": "2026-12-14T12:00:00Z",
              "words": [
                {"word": "play", "lang": "en", "rank": 30, "senses": [{"pos": "verb", "def": "Fresh v5 def", "ar": "يَلْعَب"}]}
              ],
              "idioms": [],
              "reverse_ar": []
            }
        """.trimIndent()
        packManager.importPackFromJsonStream(ByteArrayInputStream(newV5Pack.toByteArray()))
        packManager.refreshStatus()
        val newReady = packManager.state.value as OfflinePackState.Ready
        assertTrue(newReady.isInstalled)
        assertEquals(5, newReady.schemaVersion)
        assertEquals("new-build-v5", newReady.buildId)
        assertEquals("2026-12-14T12:00:00Z", newReady.generatedAt)
        assertFalse(newReady.isOutdated)

        // Subsequent lookup must see fresh v5 definition (stale cache cleared!)
        val freshEntry = repository.observeWordEntry("play")
            .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
        assertEquals("Fresh v5 def", freshEntry.entry.posGroups.first().senses.first().definition)
    }

    @Test
    fun searchTraceLogger_capsAt30Events_andMoreScreenSearchTraceDialogWorks() {
        for (i in 1..40) {
            SearchTraceLogger.log("WordDetail", "event_$i", "q=word$i")
        }
        val snapshot = SearchTraceLogger.snapshot()
        assertEquals(30, snapshot.size)
        assertEquals("event_11", snapshot.first().event)
        assertEquals("event_40", snapshot.last().event)

        val fakeStore = object : AccountSessionStore {
            private var saved: AccountSession? = null
            override fun readSession(): AccountSession? = saved
            override fun saveSession(session: AccountSession) { saved = session }
            override fun clearSession(destroyKey: Boolean) { saved = null }
        }
        val fakeApi = object : AccountRemoteApi {
            private fun offlineErr() = SupabaseRpcOutcome.Error(
                code = "offline",
                message = BilingualMessage("Offline", "غير متصل")
            )
            override suspend fun registerUser(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
            override suspend fun signIn(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
            override suspend fun validateSession(token: String, appVersion: String) = offlineErr()
            override suspend fun signOut(token: String) = offlineErr()
            override suspend fun deleteAccount(token: String) = offlineErr()
            override suspend fun adminSignIn(phoneE164: String, adminCode: String, appVersion: String) = offlineErr()
            override suspend fun adminCountUsers(token: String) =
                AdminCountOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
            override suspend fun adminListUsers(token: String, query: String, page: Int, pageSize: Int, sortBy: String) =
                AdminUsersOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
        }
        val accountRepo = AccountRepository(
            sessionStore = fakeStore,
            remoteApi = fakeApi,
            isOnlineCheck = { false }
        )
        val moreVm = MoreViewModel(
            repository = repository,
            updateManager = AppUpdateManager(context, okHttp, networkMonitor),
            offlinePackManager = packManager,
            offlineVoicePackManager = OfflineVoicePackManager(context, okHttp, networkMonitor),
            themePreferences = ThemePreferences(context),
            settingsPreferences = settings,
            audioPlayerManager = audioManager,
            accountRepository = accountRepo
        )

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                MoreScreen(
                    viewModel = moreVm,
                    onOpenLanguages = {},
                    onOpenTranslation = {},
                    onOpenFileTranslation = {},
                    onOpenToeflIelts = {},
                    onOpenSourcesCredits = {},
                    onOpenPrivacyPolicy = {},
                    onOpenWord = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("more_search_trace_button"))
        composeRule.onNodeWithTag("more_search_trace_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search_trace_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("event_11", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("search_trace_list")
            .performScrollToNode(hasText("event_40", substring = true))
        composeRule.onNodeWithText("event_40", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("search_trace_clear").performClick()
        composeRule.waitForIdle()
        assertTrue(SearchTraceLogger.snapshot().isEmpty())
        composeRule.onNodeWithText("No search trace events recorded yet.").assertIsDisplayed()
    }

    @Test
    fun sentenceVerificationGate_repairsRepetitiveAndNoisyArabicExplanations() {
        val repaired = SentenceVerificationGate.repairArabicExplanation("للقيام أو القيام بالعمل")
        assertFalse(repaired.orEmpty().contains("القيام أو القيام"))
        val glossary = SentenceVerificationGate.repairArabicGloss("للقيلولة في الصباح، إلى الاستيقاظ")
        assertFalse(glossary.isNullOrBlank())
    }

    @Test
    fun strictExampleMatchesSense_rejectsRunScreenshotMismatchesAndAcceptsTruePairs() {
        // Negative screenshot cases for "run"
        assertFalse(
            SentenceVerificationGate.strictExampleMatchesSense(
                exampleEn = "Better run.",
                exampleAr = "من الأفضل أن تجري.",
                headword = "run",
                partOfSpeech = "verb",
                engDef = "To execute a computer program or command.",
                arGloss = "يُشَغِّلُ بَرْنَامَجًا",
                isArabicEntry = false
            )
        )
        assertFalse(
            SentenceVerificationGate.strictExampleMatchesSense(
                exampleEn = "Run away.",
                exampleAr = "أهربوا.",
                headword = "run",
                partOfSpeech = "verb",
                engDef = "To flow smoothly as a liquid or current.",
                arGloss = "يَتَدَفَّقُ",
                isArabicEntry = false
            )
        )
        assertFalse(
            SentenceVerificationGate.strictExampleMatchesSense(
                exampleEn = "He runs.",
                exampleAr = "هو يجري.",
                headword = "run",
                partOfSpeech = "verb",
                engDef = "To compete as a candidate in an election.",
                arGloss = "يَتَرَشَّحُ لِمَنْصِب",
                isArabicEntry = false
            )
        )

        // Positive matched EN -> AR pairs (including hollow/assimilated Arabic verbs)
        assertTrue(
            SentenceVerificationGate.strictExampleMatchesSense(
                exampleEn = "I run in the park every morning.",
                exampleAr = "أَجْرِي فِي الحَدِيقَةِ كُلَّ صَبَاحٍ.",
                headword = "run",
                partOfSpeech = "verb",
                engDef = "To move swiftly on foot in the morning park.",
                arGloss = "يَجْرِي",
                isArabicEntry = false
            )
        )
        assertTrue(
            SentenceVerificationGate.strictExampleMatchesSense(
                exampleEn = "You can run this computer program here.",
                exampleAr = "يُمْكِنُكَ تَشْغِيلُ هَذَا البَرْنَامَجِ هُنَا.",
                headword = "run",
                partOfSpeech = "verb",
                engDef = "To execute a computer program.",
                arGloss = "تَشْغِيل",
                isArabicEntry = false
            )
        )
        assertTrue(
            SentenceVerificationGate.strictExampleMatchesSense(
                exampleEn = "We will arrive before sunset.",
                exampleAr = "سَنَصِلُ قَبْلَ الغُرُوبِ.",
                headword = "arrive",
                partOfSpeech = "verb",
                engDef = "To reach a destination before sunset.",
                arGloss = "يَصِلُ",
                isArabicEntry = false
            )
        )
    }

    @Test
    fun arabicInflections_resolveToLemmaAndNeverLeakRawWiktionaryProse() {
        val rawHtml = """
            <html><body>
            <h2><span id="Arabic">Arabic</span></h2>
            <h3>Verb</h3>
            <strong class="Arab headword">يَأْكُلُ</strong>
            <ol>
              <li>inflection of <i class="Arab mention" lang="ar"><a href="/wiki/أكل">أَكَلَ</a></i> (<span class="tr">ʔakala</span>) <span class="IPA">/jaʔ.ku.lu/</span>: third-person masculine singular non-past active indicative</li>
            </ol>
            </body></html>
        """.trimIndent()
        val parsed = WiktionaryHtmlParser.parseArabicSectionFromPageHtml(rawHtml, "ياكل")
        assertTrue("Raw inflection text leaked into senses: ${parsed.senses}", parsed.senses.isEmpty())
        assertEquals(1, parsed.inflections.size)
        assertEquals("أَكَلَ", parsed.inflections.first().baseLemma)
        assertEquals("Present, third person masculine singular", parsed.inflections.first().labelEn)
        assertEquals("المضارع للمفرد الغائب", parsed.inflections.first().labelAr)

        // Curated form-to-lemma coverage across everyday inflections
        val expectedLemmas = mapOf(
            "ياكل" to "أَكَلَ",
            "يأكل" to "أَكَلَ",
            "أكلت" to "أَكَلَ",
            "اكلوا" to "أَكَلَ",
            "كلي" to "أَكَلَ",
            "يكتب" to "كَتَبَ",
            "كتبوا" to "كَتَبَ",
            "يذهب" to "ذَهَبَ",
            "ذهبوا" to "ذَهَبَ"
        )
        for ((query, expectedBase) in expectedLemmas) {
            val resolved = VerbFormsGenerator.resolveArabicFormToLemma(query)
            assertNotNull("Expected lemma resolution for $query", resolved)
            assertEquals(expectedBase, resolved!!.baseLemma)
            val forms = VerbFormsGenerator.generateArabicVerbForms(resolved.baseLemma)
            assertEquals("Expected 6 Arabic verb forms for ${resolved.baseLemma}", 6, forms.size)
        }
    }

    @Test
    fun everydayMeaningRanksBeforeComputing_andPosGroupShows8InitialBeforeSeeMore() {
        val computingSense = SenseItem(
            index = 1,
            partOfSpeech = "verb",
            partOfSpeechArabic = "فعل",
            definition = "To execute a computer program or software command.",
            definitionArabic = "يُشَغِّلُ بَرْنَامَجًا",
            usageLabels = listOf("حوسبة"),
            isTechnical = true,
            isVerifiedArabic = true
        )
        val politicsSense = SenseItem(
            index = 2,
            partOfSpeech = "verb",
            partOfSpeechArabic = "فعل",
            definition = "To compete as a candidate in an election.",
            definitionArabic = "يَتَرَشَّحُ لِمَنْصِب",
            usageLabels = listOf("سياسة"),
            isTechnical = true,
            isVerifiedArabic = true
        )
        val everydaySense = SenseItem(
            index = 5,
            partOfSpeech = "verb",
            partOfSpeechArabic = "فعل",
            definition = "To move swiftly on foot so both feet leave the ground.",
            definitionArabic = "يَجْرِي؛ يَرْكُض",
            isVerifiedArabic = true
        )
        val ranked = LinguisticRanker.dedupAndRankSenses(listOf(computingSense, politicsSense, everydaySense))
        assertTrue(ranked.first().definition.contains("move swiftly on foot", ignoreCase = true))

        val manySenses = (1..22).map { i ->
            SenseItem(
                index = i,
                partOfSpeech = "verb",
                partOfSpeechArabic = "فعل",
                definition = "Distinct run sense number $i",
                definitionArabic = "مَعْنَى $i",
                isVerifiedArabic = true
            )
        }
        composeRule.setContent {
            var showAll by remember { mutableStateOf(false) }
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PosGroupCard(
                        word = "run",
                        group = PosSenseGroup("verb", "فعل", manySenses),
                        showAll = showAll,
                        onToggleShowAll = { showAll = !showAll },
                        onCollapseToTen = { showAll = false },
                        showArabicTranslations = true,
                        playingKey = null,
                        chipMeanings = emptyMap(),
                        onSpeakSentence = { _, _, _, _ -> },
                        onStopAudio = {},
                        onChipClick = {},
                        onOpenWord = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // First 8 senses visible initially; sense 9 and sense 22 hidden until "See more" is clicked
        composeRule.onNodeWithText("Distinct run sense number 8", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Distinct run sense number 9", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Distinct run sense number 22", substring = true).assertCountEquals(0)
        composeRule.onNodeWithTag("see_more_row").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Distinct run sense number 22", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun idioms_keepsArabicUnverifiedAfterVerifiedAndDisplaysMoreIdiomsHeader() {
        val packJson = """
            {
              "version": 5,
              "packSchemaVersion": 5,
              "packBuildId": "test-unverified-idioms",
              "words": [
                {
                  "word": "spark",
                  "lang": "en",
                  "rank": 900,
                  "senses": [
                    {"pos": "noun", "def": "A small fiery particle.", "ar": "شَرَارَة", "ex": "A spark lit the dry leaves.", "exAr": "أَشْعَلَتْ شَرَارَةٌ الأَوْرَاقَ الجَافَّةَ.", "verified": true}
                  ]
                }
              ],
              "idioms": [
                {
                  "phrase": "bright spark",
                  "cat": "IDIOM",
                  "rank": 2000,
                  "def": "A clever and lively person.",
                  "ar": "شَخْصٌ ذَكِيٌّ وَنَشِيط",
                  "ex": "She is a real bright spark in class.",
                  "exAr": "إِنَّهَا ذَكِيَّةٌ وَنَشِيطَةٌ حَقًّا فِي الصَّفِّ.",
                  "arStatus": "verified",
                  "arabicVerified": true
                },
                {
                  "phrase": "spark of hope",
                  "cat": "IDIOM",
                  "rank": 4000,
                  "def": "A tiny sign of encouragement in hardship.",
                  "ar": "",
                  "defAr": "",
                  "ex": "That news offered a spark of hope.",
                  "exAr": "",
                  "arStatus": "arabic_unverified",
                  "arabicVerified": false
                }
              ],
              "reverse_ar": []
            }
        """.trimIndent()
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(packJson.toByteArray()))
            packManager.refreshStatus()
        }
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "spark",
            offlinePackManager = packManager
        )
        val deadline = System.currentTimeMillis() + 5_000L
        while (
            (vm.uiState.value !is WordLoadState.Success ||
                (vm.uiState.value as? WordLoadState.Success)?.isUpdating == true) &&
            System.currentTimeMillis() < deadline
        ) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
        }
        val loaded = vm.uiState.value as WordLoadState.Success
        val idiomList = loaded.entry.phrasalVerbsAndIdioms
        assertEquals(2, idiomList.size)
        assertEquals("bright spark", idiomList[0].phrase)
        assertTrue(idiomList[0].arabicVerified)
        assertEquals("spark of hope", idiomList[1].phrase)
        assertFalse(idiomList[1].arabicVerified)

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                WordDetailScreen(
                    viewModel = vm,
                    audioManager = audioManager,
                    onBack = {},
                    onOpenWord = { _, _, _ -> },
                    onOpenSentence = {},
                    onOpenLanguages = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("more_idioms_header"))
        composeRule.onAllNodesWithText("bright spark", substring = true, ignoreCase = true)[0].assertIsDisplayed()
        repeat(4) {
            val shown = runCatching {
                composeRule.onNodeWithTag("more_idioms_header").assertIsDisplayed()
                composeRule.onAllNodesWithText("spark of hope", substring = true, ignoreCase = true)[0].assertIsDisplayed()
                true
            }.getOrDefault(false)
            if (!shown) {
                composeRule.onNodeWithTag("word_detail_result_list").performTouchInput { swipeUp() }
                composeRule.waitForIdle()
            }
        }
        composeRule.onNodeWithTag("more_idioms_header").assertIsDisplayed()
        composeRule.onAllNodesWithText("spark of hope", substring = true, ignoreCase = true)[0].assertIsDisplayed()
    }
}
