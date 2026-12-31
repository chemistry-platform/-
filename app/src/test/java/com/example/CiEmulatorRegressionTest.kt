package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AppUpdateManager
import com.example.core.AudioPlayerManager
import com.example.core.BilingualMessage
import com.example.core.NetworkMonitor
import com.example.core.OfflinePackManager
import com.example.core.OfflinePackState
import com.example.core.OfflineVoicePackManager
import com.example.core.SearchTraceLogger
import com.example.core.SentenceVerificationGate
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CiEmulatorRegressionTest {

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
    private val activeViewModels = mutableListOf<ViewModel>()

    @Before
    fun setUp() {
        SearchTraceLogger.clear()
        context = ApplicationProvider.getApplicationContext()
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

        val candidates = listOf(
            File("src/androidTest/assets/test_dictionary_pack.json"),
            File("app/src/androidTest/assets/test_dictionary_pack.json")
        )
        val packFile = candidates.first { it.exists() }
        runBlocking {
            packFile.inputStream().use { stream ->
                packManager.importPackFromJsonStream(stream)
            }
            packManager.refreshStatus()
        }
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { it.viewModelScope.cancel() }
        activeViewModels.clear()
        Thread.sleep(100L)
        audioManager.release()
        db.close()
    }

    private fun waitForUiState(
        vm: WordDetailViewModel,
        timeoutMs: Long = 10_000L,
        predicate: (WordLoadState) -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            composeRule.waitForIdle()
            if (predicate(vm.uiState.value)) return
            Thread.sleep(50L)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun springEntry_loadsSingleStringExFieldAndArabicTranslations() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "spring",
            offlinePackManager = packManager
        ).also { activeViewModels.add(it) }
        waitForUiState(vm) { it is WordLoadState.Success || it is WordLoadState.Error }
        println("DIAG_SPRING_STATE: ${vm.uiState.value::class.simpleName}")
        val entry = (vm.uiState.value as WordLoadState.Success).entry
        val allSenses = entry.posGroups.flatMap { it.senses }
        val checkedExamples = allSenses.flatMap { sense ->
            sense.examples.map { ex -> ex to sense.exampleTranslations[ex] }
        }
        println("DIAG_SPRING: senses=${allSenses.size}, checkedExamples=${checkedExamples.size}")
        assertTrue("Expected examples on spring entry", checkedExamples.isNotEmpty())
        checkedExamples.forEach { (ex, ar) ->
            assertTrue("Example missing Arabic translation: $ex", !ar.isNullOrBlank())
        }
    }

    @Test
    fun yakul_showsVerbFormsSection() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "ياكل",
            offlinePackManager = packManager
        ).also { activeViewModels.add(it) }
        val t0 = System.currentTimeMillis()
        waitForUiState(vm, timeoutMs = 25_000L) { it is WordLoadState.Success || it is WordLoadState.Error }
        val elapsed = System.currentTimeMillis() - t0
        val rawState = vm.uiState.value
        println("DIAG_YAKUL_STATE: ${rawState::class.simpleName} elapsed=${elapsed}ms")
        val entry = (rawState as WordLoadState.Success).entry
        println("DIAG_YAKUL: word=${entry.word}, display=${entry.displayWord}, verbForms=${entry.verbForms.size}, pos=${entry.posGroups.map { it.partOfSpeech }}, inf=${entry.inflectedFormHeader}")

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
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("verb_forms_section"))
        composeRule.onNodeWithTag("verb_forms_section").assertIsDisplayed()
    }

    @Test
    fun moreScreen_showsSchemaV5AndSearchTraceDialog() {
        SearchTraceLogger.log("WordDetail", "submit", "query='go'")
        val fakeStore = object : AccountSessionStore {
            private var saved: AccountSession? = null
            override fun readSession(): AccountSession? = saved
            override fun saveSession(session: AccountSession) { saved = session }
            override fun clearSession(destroyKey: Boolean) { saved = null }
        }
        val fakeApi = object : AccountRemoteApi {
            private fun offlineErr() = SupabaseRpcOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
            override suspend fun registerUser(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
            override suspend fun signIn(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
            override suspend fun validateSession(token: String, appVersion: String) = offlineErr()
            override suspend fun signOut(token: String) = offlineErr()
            override suspend fun deleteAccount(token: String) = offlineErr()
            override suspend fun adminSignIn(phoneE164: String, adminCode: String, appVersion: String) = offlineErr()
            override suspend fun adminCountUsers(token: String) = AdminCountOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
            override suspend fun adminListUsers(token: String, query: String, page: Int, pageSize: Int, sortBy: String) =
                AdminUsersOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
        }
        val moreVm = MoreViewModel(
            repository = repository,
            updateManager = AppUpdateManager(context, okHttp, networkMonitor),
            offlinePackManager = packManager,
            offlineVoicePackManager = OfflineVoicePackManager(context, okHttp, networkMonitor),
            themePreferences = ThemePreferences(context),
            settingsPreferences = settings,
            audioPlayerManager = audioManager,
            accountRepository = AccountRepository(
                sessionStore = fakeStore,
                remoteApi = fakeApi,
                isOnlineCheck = { false }
            )
        ).also { activeViewModels.add(it) }
        println("DIAG_MORE: offlinePackState=${moreVm.offlinePackState.value}")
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
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            moreVm.offlinePackState.value is OfflinePackState.Ready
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
    fun humanGoRun_expandsHeaderForSearchAfterScroll() {
        val vm = WordDetailViewModel(
            repository = repository,
            translationManager = translationManager,
            settingsPreferences = settings,
            initialQuery = "human",
            offlinePackManager = packManager
        ).also { activeViewModels.add(it) }
        waitForUiState(vm) { it is WordLoadState.Success || it is WordLoadState.Error }
        println("DIAG_HUMAN_STATE: ${vm.uiState.value::class.simpleName}")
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
        composeRule.onNodeWithTag("word_detail_result_list").performTouchInput { swipeUp() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("word_detail_search_field").performTextReplacement("go")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_search_button").performClick()
        waitForUiState(vm) { s -> s is WordLoadState.Success && s.entry.word == "go" }
        composeRule.waitForIdle()
        val goEntry = (vm.uiState.value as? WordLoadState.Success)?.entry
        println("DIAG_GO: word=${goEntry?.word}, verbForms=${goEntry?.verbForms?.size}, pos=${goEntry?.posGroups?.map { it.partOfSpeech }}")
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("verb_forms_section"))
        composeRule.onNodeWithTag("verb_forms_section").assertIsDisplayed()

        // Search "run": scroll pos_see_more_verb / see_more_row into view, verify displayed, expand all 22 senses
        composeRule.onNodeWithTag("word_detail_search_field").performTextReplacement("run")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_search_button").performClick()
        waitForUiState(vm) { s -> s is WordLoadState.Success && s.entry.word == "run" }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasText("move swiftly on foot", substring = true, ignoreCase = true))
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
    fun ellipsisRule_matchesPython() {
        assertFalse(SentenceVerificationGate.hasEllipsisTruncation("I wonder..."))
        assertFalse(SentenceVerificationGate.hasEllipsisTruncation("alright then..., well then..."))
        assertFalse(SentenceVerificationGate.hasEllipsisTruncation("To be continued..."))
        assertFalse(SentenceVerificationGate.hasEllipsisTruncation("I wonder... what happened?"))
        assertFalse(SentenceVerificationGate.hasEllipsisTruncation("make ... out of"))
        assertTrue(SentenceVerificationGate.hasEllipsisTruncation("...من ر ..."))
        assertTrue(SentenceVerificationGate.hasEllipsisTruncation("He went to the..."))
        assertTrue(SentenceVerificationGate.hasEllipsisTruncation("alright then..., he went to the..."))
        assertTrue(SentenceVerificationGate.hasEllipsisTruncation("Truncated example ..."))
        assertTrue(SentenceVerificationGate.hasEllipsisTruncation("word..."))
    }
}
