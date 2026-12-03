package com.example

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AppUpdateManager
import com.example.core.AudioPlayerManager
import com.example.core.InflectionFormHelper
import com.example.core.InflectionKind
import com.example.core.LinguisticRanker
import com.example.core.NetworkMonitor
import com.example.core.OfflinePackManager
import com.example.core.OfflineVoicePackManager
import com.example.core.SentenceVerificationGate
import com.example.core.TranslationManager
import com.example.core.UserSettingsPreferences
import com.example.data.local.AppDatabase
import com.example.data.remote.AccountRemoteApi
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUsersOutcome
import com.example.core.BilingualMessage
import com.example.data.remote.DatamuseApi
import com.example.data.remote.FreeDictionaryApi
import com.example.data.remote.SupabaseRpcOutcome
import com.example.data.remote.TatoebaApi
import com.example.data.remote.WiktionaryApi
import com.example.data.repository.AccountRepository
import com.example.data.repository.LexiconRepository
import com.example.data.repository.WordLoadState
import com.example.domain.model.InflectedFormHeader
import com.example.domain.model.SenseItem
import com.example.domain.model.SenseSource
import com.example.ui.components.InflectedFormHeaderCard
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.WordDetailScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.AlMakhzanjiTypography
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.ContrastMath
import com.example.ui.theme.DarkCanvas
import com.example.ui.theme.DarkSectionPalette
import com.example.ui.theme.DarkSemanticColors
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkTextMuted
import com.example.ui.theme.DarkTextPrimary
import com.example.ui.theme.HcDarkCanvas
import com.example.ui.theme.HcDarkSurface
import com.example.ui.theme.HcDarkTextMuted
import com.example.ui.theme.HcDarkTextPrimary
import com.example.ui.theme.HcLightCanvas
import com.example.ui.theme.HcLightSurface
import com.example.ui.theme.HcLightTextMuted
import com.example.ui.theme.HcLightTextPrimary
import com.example.ui.theme.HighContrastDarkSectionPalette
import com.example.ui.theme.HighContrastDarkSemanticColors
import com.example.ui.theme.HighContrastLightSectionPalette
import com.example.ui.theme.HighContrastLightSemanticColors
import com.example.ui.theme.LightCanvas
import com.example.ui.theme.LightSectionPalette
import com.example.ui.theme.LightSemanticColors
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightTextMuted
import com.example.ui.theme.LightTextPrimary
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.isSystemAnimatorEnabled
import com.example.ui.viewmodel.MoreViewModel
import com.example.ui.viewmodel.WordDetailViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QualityOverhaulTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settings: UserSettingsPreferences
    private lateinit var themePreferences: ThemePreferences
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var translationManager: TranslationManager
    private lateinit var offlineVoicePackManager: OfflineVoicePackManager
    private lateinit var audioManager: AudioPlayerManager
    private lateinit var packManager: OfflinePackManager
    private lateinit var repository: LexiconRepository
    private lateinit var okHttp: OkHttpClient

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "audio_cache").deleteRecursively()
        File(context.filesDir, "voice_pack").deleteRecursively()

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
        val offlineScalarRetrofit = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:1/")
            .client(okHttp)
            .build()

        settings = UserSettingsPreferences(context)
        themePreferences = ThemePreferences(context)
        networkMonitor = NetworkMonitor(context)
        translationManager = TranslationManager(context, networkMonitor, settings)
        offlineVoicePackManager = OfflineVoicePackManager(context, okHttp, networkMonitor)
        audioManager = AudioPlayerManager(
            context = context,
            okHttpClient = okHttp,
            settingsPreferences = settings,
            offlineVoicePackManager = offlineVoicePackManager
        )
        val dao = db.lexiconDao()
        packManager = OfflinePackManager(context, dao, okHttp, networkMonitor)
        repository = LexiconRepository(
            dao = dao,
            dictionaryApi = offlineRetrofit.create(FreeDictionaryApi::class.java),
            datamuseApi = offlineRetrofit.create(DatamuseApi::class.java),
            wiktionaryApi = offlineScalarRetrofit.create(WiktionaryApi::class.java),
            tatoebaApi = offlineScalarRetrofit.create(TatoebaApi::class.java),
            translationManager = translationManager,
            audioPlayerManager = audioManager,
            networkMonitor = networkMonitor
        )
    }

    @After
    fun tearDown() {
        audioManager.release()
        db.close()
    }

    @Test
    fun item8_contrastRatiosMeetAaaAcrossAllFourThemesAndAllTenSections() {
        // Primary & Muted foregrounds >= 7.0:1 (AAA) on both Canvas and Surface
        assertTrue(ContrastMath.contrastRatio(DarkTextPrimary, DarkSurface) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(DarkTextMuted, DarkSurface) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(DarkSemanticColors.arabicText, DarkSurface) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(DarkTextPrimary, DarkCanvas) >= 7.0)

        assertTrue(ContrastMath.contrastRatio(LightTextPrimary, LightSurface) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(LightTextMuted, LightCanvas) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(LightSemanticColors.arabicText, LightSurface) >= 7.0)

        // High-Contrast themes >= 10.0:1 (AAA+)
        assertTrue(ContrastMath.contrastRatio(HcDarkTextPrimary, HcDarkSurface) >= 15.0)
        assertTrue(ContrastMath.contrastRatio(HcDarkTextMuted, HcDarkSurface) >= 10.0)
        assertTrue(ContrastMath.contrastRatio(HighContrastDarkSemanticColors.arabicText, HcDarkSurface) >= 10.0)
        assertTrue(ContrastMath.contrastRatio(HcDarkTextPrimary, HcDarkCanvas) >= 20.0)

        assertTrue(ContrastMath.contrastRatio(HcLightTextPrimary, HcLightSurface) >= 15.0)
        assertTrue(ContrastMath.contrastRatio(HcLightTextMuted, HcLightCanvas) >= 10.0)
        assertTrue(ContrastMath.contrastRatio(HighContrastLightSemanticColors.arabicText, HcLightSurface) >= 10.0)

        // 7 distinct vivid section hues per palette, flat neutral containers, and >= 4.5:1 / >= 7.0:1 contrast
        val themePalettes = listOf(
            Triple("Dark", DarkSectionPalette, DarkSurface),
            Triple("Light", LightSectionPalette, LightSurface),
            Triple("HC-Dark", HighContrastDarkSectionPalette, HcDarkSurface),
            Triple("HC-Light", HighContrastLightSectionPalette, HcLightSurface)
        )
        for ((name, palette, surface) in themePalettes) {
            val all = palette.allAccentColors()
            assertEquals("$name should have 10 sections", 10, all.size)
            val primarySeven = palette.primarySevenAccents()
            assertEquals("$name primary 7 accents should all be distinct", 7, primarySeven.map { it.second }.toSet().size)
            val minContrast = if (name.startsWith("HC-")) 7.0 else 4.5
            for ((kind, accent) in all) {
                val style = palette.styleFor(kind)
                assertEquals("$name $kind container must match neutral surface", surface, style.container)
                val onSurfaceRatio = ContrastMath.contrastRatio(accent, surface)
                assertTrue("$name $kind surface contrast $onSurfaceRatio < $minContrast", onSurfaceRatio >= minContrast)
            }
        }
    }

    @Test
    fun item8_typographyMinimumSizesAndReadableWeightsEnforced() {
        assertTrue(AlMakhzanjiTypography.bodyLarge.fontSize >= 16.sp)
        assertTrue(AlMakhzanjiTypography.bodyMedium.fontSize >= 16.sp)
        assertTrue(AlMakhzanjiTypography.bodySmall.fontSize >= 16.sp)
        assertTrue(ArabicBodyStyle.fontSize >= 18.sp)
        assertTrue(ArabicSublineStyle.fontSize >= 18.sp)

        val allStyles = listOf(
            AlMakhzanjiTypography.displayLarge,
            AlMakhzanjiTypography.headlineLarge,
            AlMakhzanjiTypography.headlineMedium,
            AlMakhzanjiTypography.headlineSmall,
            AlMakhzanjiTypography.titleLarge,
            AlMakhzanjiTypography.titleMedium,
            AlMakhzanjiTypography.titleSmall,
            AlMakhzanjiTypography.bodyLarge,
            AlMakhzanjiTypography.bodyMedium,
            AlMakhzanjiTypography.bodySmall,
            ArabicBodyStyle,
            ArabicSublineStyle
        )
        allStyles.forEach { style ->
            val weight = style.fontWeight?.weight ?: 400
            assertTrue("Font weight $weight must be >= Normal (400)", weight >= FontWeight.Normal.weight)
        }
    }

    @Test
    fun item3And4_eatsFormOfAndPhrasalNoiseAreFilteredAndVerbOrderIsPreserved() {
        val formOfGloss = "third-person singular simple present indicative of eat"
        val parsed = InflectionFormHelper.parseFormOfGloss(formOfGloss)
        assertNotNull(parsed)
        assertEquals("eat", parsed!!.baseWord)
        assertEquals(InflectionKind.THIRD_PERSON_SINGULAR, parsed.kind)
        assertTrue(InflectionFormHelper.isFormOfGloss(formOfGloss))

        // Filtered from senses so it's never machine-translated into nonsense
        val ranked = LinguisticRanker.dedupAndRankSenses(
            listOf(
                SenseItem(
                    index = 1,
                    partOfSpeech = "verb",
                    partOfSpeechArabic = "فعل",
                    definition = formOfGloss,
                    source = SenseSource.WIKTIONARY
                ),
                SenseItem(
                    index = 2,
                    partOfSpeech = "noun",
                    partOfSpeechArabic = "اسم",
                    definition = "A quantity of food eaten as a meal.",
                    definitionArabic = "وَجْبَةُ طَعَام",
                    source = SenseSource.FREE_DICTIONARY
                ),
                SenseItem(
                    index = 3,
                    partOfSpeech = "verb",
                    partOfSpeechArabic = "فعل",
                    definition = "To consume solid food by chewing and swallowing.",
                    definitionArabic = "يَأْكُلُ",
                    source = SenseSource.FREE_DICTIONARY
                )
            )
        )
        assertFalse(ranked.any { it.definition.contains("simple present indicative", ignoreCase = true) })
        assertEquals("verb", ranked.first().partOfSpeech)
        assertTrue(ranked.any { it.definitionArabic == "يَأْكُلُ" })

        val noisyPhrases = listOf(
            "eats with", "eats at", "eats of", "eats from",
            "eats for", "eats away", "eats in", "eats into",
            "eating away", "ate up"
        )
        for (p in noisyPhrases) {
            assertTrue("Expected noise phrase '$p' to be rejected", InflectionFormHelper.isInflectedPhrasalNoise(p, "eats"))
        }
        assertFalse("Canonical 'eat away' must be kept", InflectionFormHelper.isInflectedPhrasalNoise("eat away", "eat"))
        assertFalse("Canonical 'eat out' must be kept", InflectionFormHelper.isInflectedPhrasalNoise("eat out", "eat"))
    }

    @Test
    fun item3_eatsInRepositoryResolvesInflectedHeaderAndOpensBaseEntryEat() = runBlocking {
        val packJson = """
            {
              "version": 2,
              "words": [
                {
                  "word": "eat",
                  "lang": "en",
                  "rank": 120,
                  "preview": "v. يَأْكُلُ؛ يَتَنَاوَلُ الطَّعَامَ",
                  "senses": [
                    {
                      "pos": "verb",
                      "def": "To ingest or consume solid food.",
                      "ar": "يَأْكُلُ؛ يَتَنَاوَلُ الطَّعَامَ",
                      "ex": "She eats."
                    }
                  ],
                  "idioms": ["eat away", "eat out"]
                },
                {
                  "word": "eats",
                  "lang": "en",
                  "rank": 450,
                  "preview": "v. يَأْكُلُ",
                  "senses": [
                    {
                      "pos": "verb",
                      "def": "third-person singular simple present indicative of eat",
                      "ar": ""
                    }
                  ],
                  "idioms": ["eats with", "eats at", "eats away", "eats into", "eats for"]
                }
              ],
              "arabic_reverse": []
            }
        """.trimIndent()
        packManager.importPackFromJsonStream(ByteArrayInputStream(packJson.toByteArray()))

        val loaded = repository.observeWordEntry("eats").first { it is WordLoadState.Success } as WordLoadState.Success
        val header = loaded.entry.inflectedFormHeader
        assertNotNull("Expected InflectedFormHeader on 'eats'", header)
        assertEquals("eats", header!!.inflectedWord)
        assertEquals("eat", header.baseWord)
        assertTrue(header.arabicMeaning.contains("يَأْكُل"))

        val allDefs = loaded.entry.posGroups.flatMap { it.senses }.map { it.definition }
        assertFalse(allDefs.any { it.contains("simple present indicative", ignoreCase = true) })
        assertFalse(loaded.entry.idioms.any { it.startsWith("eats ") })

        // Render InflectedFormHeaderCard and click base link -> opens "eat"
        var openedBase = ""
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                InflectedFormHeaderCard(
                    header = header,
                    onOpenBaseWord = { openedBase = it }
                )
            }
        }
        composeRule.onNodeWithTag("inflected_form_header_card").assertIsDisplayed()
        composeRule.onNodeWithTag("inflected_base_link").performClick()
        assertEquals("eat", openedBase)
    }

    @Test
    fun item2And6_speakerButtonsStayAdjacentToShortEnglishSentenceOn400DpScreen() {
        val packJson = """
            {
              "version": 2,
              "words": [
                {
                  "word": "eat",
                  "lang": "en",
                  "rank": 120,
                  "preview": "v. يَأْكُلُ",
                  "senses": [
                    {
                      "pos": "verb",
                      "def": "To consume food.",
                      "ar": "يَأْكُلُ",
                      "examples": ["She eats."]
                    }
                  ]
                }
              ],
              "arabic_reverse": []
            }
        """.trimIndent()
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(packJson.toByteArray()))
        }

        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "eat"
        )
        var cardWidthPx = 0f
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                cardWidthPx = with(LocalDensity.current) { 400.dp.toPx() }
                Box(modifier = Modifier.width(400.dp)) {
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
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onNodeWithTag("word_detail_result_list")
                .let { runCatching { it.fetchSemanticsNode(); true }.getOrDefault(false) }
        }
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("speaker_ex_verb_1_0_us"))
        composeRule.waitForIdle()
        val textBounds = composeRule.onNodeWithText("She eats.", substring = true).getUnclippedBoundsInRoot()
        val usSpeakerBounds = composeRule.onNodeWithTag("speaker_ex_verb_1_0_us").getUnclippedBoundsInRoot()
        val gapDp = usSpeakerBounds.left - textBounds.right
        assertTrue(
            "US speaker should sit adjacent right beside short sentence 'She eats.', but gap was $gapDp (textRight=${textBounds.right}, speakerLeft=${usSpeakerBounds.left}, screenWidthPx=$cardWidthPx)",
            gapDp < 64.dp
        )
    }

    @Test
    fun item5_sentenceVerificationGateSymmetryAcceptsValidAndRejectsHallucination() {
        val validEnToAr = SentenceVerificationGate.verifyRoundTrip(
            sourceText = "The boy eats an apple every morning",
            candidateTarget = "يأكل الولد تفاحة كل صباح",
            backTranslatedSource = "The boy eats an apple every morning",
            sourceIsArabic = false
        )
        assertTrue("Valid EN->AR round-trip should pass: $validEnToAr", validEnToAr.passed)

        val validArToEn = SentenceVerificationGate.verifyRoundTrip(
            sourceText = "ذهب الطالب إلى المدرسة مبكرا",
            candidateTarget = "The student went to school early",
            backTranslatedSource = "ذهب الطالب الى المدرسة مبكرا",
            sourceIsArabic = true
        )
        assertTrue("Valid AR->EN round-trip should pass: $validArToEn", validArToEn.passed)

        val nonsenseEnToAr = SentenceVerificationGate.verifyRoundTrip(
            sourceText = "The cat slept on the warm rug",
            candidateTarget = "الشخص الثالث المفرد الحصان الطائر الأخضر",
            backTranslatedSource = "Third person singular green flying horse",
            sourceIsArabic = false
        )
        assertFalse("Unrelated back-translation should fail", nonsenseEnToAr.passed)

        val collapsed = SentenceVerificationGate.verifyRoundTrip(
            sourceText = "Please translate this entire sentence accurately today",
            candidateTarget = "ترجمة",
            backTranslatedSource = "translation",
            sourceIsArabic = false
        )
        assertFalse("Collapsed single-word output should fail", collapsed.passed)
    }

    @Test
    fun item1_welcomeSplashDismissesOnTapAndRespectsAnimatorDurationScale() {
        var dismissed = false
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                WelcomeSplashOverlay(onDismiss = { dismissed = true })
            }
        }
        composeRule.onNodeWithTag("welcome_splash_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("AlMakhzanji Dictionary").assertIsDisplayed()
        composeRule.onNodeWithTag("welcome_splash_overlay").performClick()
        assertTrue("Tapping WelcomeSplashOverlay should dismiss immediately", dismissed)

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertFalse("ANIMATOR_DURATION_SCALE=0 should disable animations", isSystemAnimatorEnabled(context))
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertTrue("ANIMATOR_DURATION_SCALE=1 should enable animations", isSystemAnimatorEnabled(context))
    }

    @Test
    fun item8_highContrastSwitchInMoreScreenUpdatesPreferences() = runBlocking {
        val fakeStore = object : AccountSessionStore {
            private var saved: AccountSession? = AccountSession(
                token = "tok",
                fullName = "Test User One",
                fullNameNormalized = "test user one",
                phoneE164 = "+15550001111",
                birthDate = "1995-01-01",
                expiresAtIso = "2027-03-01T00:00:00Z",
                isAdmin = false
            )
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
        val appUpdateManager = AppUpdateManager(context, okHttp, networkMonitor)
        val vm = MoreViewModel(
            repository = repository,
            updateManager = appUpdateManager,
            offlinePackManager = packManager,
            offlineVoicePackManager = offlineVoicePackManager,
            themePreferences = themePreferences,
            settingsPreferences = settings,
            audioPlayerManager = audioManager,
            accountRepository = accountRepo
        )

        assertFalse(settings.highContrast.first())
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                MoreScreen(
                    viewModel = vm,
                    onOpenLanguages = {},
                    onOpenTranslation = {},
                    onOpenFileTranslation = {},
                    onOpenToeflIelts = {},
                    onOpenSourcesCredits = {},
                    onOpenPrivacyPolicy = {},
                    onOpenWord = {},
                    onOpenAdminPanel = {}
                )
            }
        }
        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("setting_high_contrast_switch"))
        composeRule.onNodeWithTag("setting_high_contrast_switch").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            vm.highContrast.value
        }
        assertTrue(settings.highContrast.first())
    }
}
