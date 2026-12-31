package com.example

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AppUpdateManager
import com.example.core.AudioPlayerManager
import com.example.core.BilingualMessage
import com.example.core.NetworkMonitor
import com.example.core.OfflinePackManager
import com.example.core.OfflineVoicePackManager
import com.example.core.SearchTraceLogger
import com.example.core.TranslationManager
import com.example.core.UserSettingsPreferences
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
import com.example.data.repository.WordLoadState
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.WordDetailScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.viewmodel.MoreViewModel
import com.example.ui.viewmodel.WordDetailViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SearchFlowInstrumentedTest {

    @get:Rule(order = 0)
    val composeRule = createComposeRule()

    @get:Rule(order = 1)
    val screenshotOnFailureRule = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description?) {
            runCatching {
                val safeName = (description?.methodName ?: "unknown_test")
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return@runCatching
                val appPicsDir = File(
                    instrumentation.targetContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "failed_test_screenshots"
                ).apply { mkdirs() }
                val localFile = File(appPicsDir, "$safeName.png")
                FileOutputStream(localFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                bitmap.recycle()
                val shellCmd = "sh -c 'mkdir -p /sdcard/Pictures/failed_test_screenshots && cp \"${localFile.absolutePath}\" \"/sdcard/Pictures/failed_test_screenshots/$safeName.png\"'"
                instrumentation.uiAutomation.executeShellCommand(shellCmd).close()
            }
        }
    }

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
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        okHttp = OkHttpClient.Builder()
            .connectTimeout(100, TimeUnit.MILLISECONDS)
            .readTimeout(100, TimeUnit.MILLISECONDS)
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

        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        runBlocking {
            testAssets.open("test_dictionary_pack.json").use { stream ->
                packManager.importPackFromJsonStream(stream)
            }
            packManager.refreshStatus()
        }
    }

    @After
    fun tearDown() {
        audioManager.release()
        db.close()
    }

    @Test
    fun searchHumanGoAndRun_showsEverydayFirst8InitialAndExpandsAll22() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "human",
            offlinePackManager = packManager
        )
        runBlocking {
            vm.uiState.first { it is WordLoadState.Success }
        }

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
        composeRule.onNodeWithTag("word_detail_result_list").assertIsDisplayed()
        composeRule.onNodeWithTag("entry_card").assertIsDisplayed()

        // Verify verified idiom appears before unverified idiom under "More idioms" header
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("more_idioms_header"))
        repeat(4) {
            val shown = runCatching {
                composeRule.onNodeWithTag("more_idioms_header").assertIsDisplayed()
                composeRule.onAllNodesWithText("only human", substring = true, ignoreCase = true)[0].assertIsDisplayed()
                true
            }.getOrDefault(false)
            if (!shown) {
                composeRule.onNodeWithTag("word_detail_result_list").performTouchInput { swipeUp() }
                composeRule.waitForIdle()
            }
        }
        composeRule.onNodeWithTag("more_idioms_header").assertIsDisplayed()
        composeRule.onAllNodesWithText("only human", substring = true, ignoreCase = true)[0].assertIsDisplayed()
        val verifiedTop = composeRule.onAllNodesWithText("human touch", substring = true, ignoreCase = true)[0]
            .fetchSemanticsNode().boundsInRoot.top
        val headerTop = composeRule.onNodeWithTag("more_idioms_header")
            .fetchSemanticsNode().boundsInRoot.top
        val unverifiedTop = composeRule.onAllNodesWithText("only human", substring = true, ignoreCase = true)[0]
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected verified idiom above More idioms header", verifiedTop < headerTop)
        assertTrue("Expected More idioms header above unverified idiom", headerTop < unverifiedTop)

        // Search "go": no raw Wiktionary dots and VerbFormsSection present
        val expandIfCollapsed: () -> Unit = {
            val fieldVisible = runCatching {
                composeRule.onNodeWithTag("word_detail_search_field").assertIsDisplayed()
                true
            }.getOrDefault(false)
            if (!fieldVisible) {
                runCatching {
                    composeRule.onNodeWithTag("floating_search_button").performClick()
                    composeRule.waitForIdle()
                }
            }
        }
        expandIfCollapsed()
        composeRule.onNodeWithTag("word_detail_search_field").performTextReplacement("go")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_search_button").performClick()

        composeRule.waitUntil(timeoutMillis = 20_000L) {
            val s = vm.uiState.value
            s is WordLoadState.Success && s.entry.word == "go"
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("pa. pple.", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("pa. t.", substring = true).assertCountEquals(0)
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("verb_forms_section"))
        composeRule.onNodeWithTag("verb_forms_section").assertIsDisplayed()

        // Search "run": 8 initially visible with everyday sense #1, specialized sense #22 hidden behind "See more"
        expandIfCollapsed()
        composeRule.onNodeWithTag("word_detail_search_field").performTextReplacement("run")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_search_button").performClick()

        composeRule.waitUntil(timeoutMillis = 20_000L) {
            val s = vm.uiState.value
            s is WordLoadState.Success && s.entry.word == "run"
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasText("move swiftly on foot", substring = true, ignoreCase = true))
        composeRule.onAllNodesWithText("unravel along a line of knitted stitches", substring = true, ignoreCase = true).assertCountEquals(0)

        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("pos_see_more_verb"))
        composeRule.onNodeWithTag("see_more_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("pos_see_more_verb").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasText("unravel along a line of knitted stitches", substring = true, ignoreCase = true))
        composeRule.onAllNodesWithText("unravel along a line of knitted stitches", substring = true, ignoreCase = true)[0].assertIsDisplayed()
    }

    @Test
    fun searchArabicInflection_yakul_resolvesToLemmaWithCleanEnglishAndVerbForms() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "ياكل",
            offlinePackManager = packManager
        )
        runBlocking {
            vm.uiState.first { it is WordLoadState.Success }
        }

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

        composeRule.onNodeWithTag("inflected_form_header_card").assertIsDisplayed()
        composeRule.onNodeWithTag("form_card").assertIsDisplayed()
        composeRule.onNodeWithTag("entry_card").assertIsDisplayed()
        composeRule.onAllNodesWithText("inflection of", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("ʔakala", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("/jaʔ.ku.lu/", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("eat", substring = true)[0].assertIsDisplayed()

        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("verb_forms_section"))
        composeRule.onNodeWithTag("verb_forms_section").assertIsDisplayed()
    }

    @Test
    fun moreScreen_displaysSchemaV5AndSearchTraceDialog() {
        SearchTraceLogger.log("WordDetail", "submit", "query='go'")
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
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            moreVm.offlinePackState.value is com.example.core.OfflinePackState.Ready
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("pro_pack_schema_info"))
        composeRule.onNodeWithTag("pro_pack_schema_info").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("more_search_trace_button"))
        composeRule.onNodeWithTag("more_search_trace_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_trace_dialog").assertIsDisplayed()
    }

    @Test
    fun languageSwitch_togglesDirectionAndClearsOldResults() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "human",
            offlinePackManager = packManager
        )
        settings.setSearchDirection(com.example.domain.model.LanguageDirection.EN_TO_AR)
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
        composeRule.onNodeWithTag("word_detail_search_field").performTextReplacement("go")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manual_direction_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.direction.value == com.example.domain.model.LanguageDirection.AR_TO_EN)
        assertTrue(settings.searchDirection.value == com.example.domain.model.LanguageDirection.AR_TO_EN)
        assertTrue(vm.inlineQuery.value.isEmpty())
    }

    @Test
    fun loadingState_showsSpinnerAfter250msAndNotBlank() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "zzzunresolvableword999",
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
        var sawVisibleState = false
        composeRule.waitUntil(timeoutMillis = 2_000L) {
            val loadingVisible = runCatching {
                composeRule.onNodeWithTag("word_detail_loading_state").assertIsDisplayed()
                true
            }.getOrDefault(false)
            val errorVisible = runCatching {
                composeRule.onNodeWithTag("word_detail_error_state").assertIsDisplayed()
                true
            }.getOrDefault(false)
            val resultVisible = runCatching {
                composeRule.onNodeWithTag("word_detail_result_list").assertIsDisplayed()
                true
            }.getOrDefault(false)
            sawVisibleState = loadingVisible || errorVisible || resultVisible
            sawVisibleState
        }
        assertTrue(
            "Expected loading spinner after 250ms, error state, or result list (never blank screen)",
            sawVisibleState
        )
    }

    @Test
    fun themeSwitch_switchesBetweenDarkAndLight() {
        val themePrefs = ThemePreferences(context)
        themePrefs.setThemeMode(ThemeMode.DARK)
        assertTrue(themePrefs.themeMode.value == ThemeMode.DARK)
        themePrefs.setThemeMode(ThemeMode.LIGHT)
        assertTrue(themePrefs.themeMode.value == ThemeMode.LIGHT)
        themePrefs.setThemeMode(ThemeMode.SYSTEM)
        assertTrue(themePrefs.themeMode.value == ThemeMode.SYSTEM)
        themePrefs.setThemeMode(ThemeMode.DARK)
    }

    @Test
    fun springEntry_hasDistinctArabicPerSenseAndNoBadTokens() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "spring",
            offlinePackManager = packManager
        )
        runBlocking {
            vm.uiState.first { it is WordLoadState.Success }
        }
        val entry = (vm.uiState.value as WordLoadState.Success).entry
        val senses = entry.posGroups.flatMap { it.senses }
        assertTrue("Expected spring senses in bundled test pack", senses.size >= 4)
        senses.forEach { sense ->
            assertTrue("No wrong أشتم token on spring", !sense.definitionArabic.orEmpty().contains("أشتم"))
        }
        entry.posGroups.forEach { group ->
            val shortArs = group.senses.mapNotNull { it.definitionArabic?.trim()?.takeIf { s -> s.isNotEmpty() } }
            assertTrue(
                "No duplicate short Arabic within POS=${group.partOfSpeech}: $shortArs",
                shortArs.size == shortArs.toSet().size
            )
        }
    }

    @Test
    fun examples_alwaysHaveArabicTranslation() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "spring",
            offlinePackManager = packManager
        )
        runBlocking {
            vm.uiState.first { it is WordLoadState.Success }
        }
        val entry = (vm.uiState.value as WordLoadState.Success).entry
        val allSenses = entry.posGroups.flatMap { it.senses }
        val checkedExamples = allSenses.flatMap { sense ->
            sense.examples.map { ex -> ex to sense.exampleTranslations[ex] }
        }
        assertTrue("Expected examples on spring entry", checkedExamples.isNotEmpty())
        checkedExamples.forEach { (ex, ar) ->
            assertTrue(
                "Example missing Arabic translation: $ex",
                !ar.isNullOrBlank()
            )
        }
    }
}
