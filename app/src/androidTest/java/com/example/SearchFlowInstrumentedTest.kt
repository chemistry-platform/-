package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SearchFlowInstrumentedTest {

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

        val seedPack = """
            {
              "version": 4,
              "packSchemaVersion": 4,
              "packBuildId": "android-test-v4",
              "words": [
                {
                  "word": "human",
                  "lang": "en",
                  "rank": 120,
                  "senses": [
                    {"pos": "noun", "def": "A person.", "ar": "إِنْسَان؛ بَشَر", "verified": true}
                  ],
                  "relatedTerms": [
                    {
                      "term": "humanity",
                      "pos": "noun",
                      "ar": "الإِنْسَانِيَّة",
                      "def": "Human beings collectively.",
                      "ex": "Acts of humanity inspire others.",
                      "exAr": "أَعْمَالُ الإِنْسَانِيَّةِ تُلْهِمُ الآخَرِينَ."
                    }
                  ]
                },
                {
                  "word": "go",
                  "lang": "en",
                  "rank": 20,
                  "forms": [
                    {"form": "goes", "label": "3rd sg."},
                    {"form": "went", "label": "pa. t."},
                    {"form": "gone", "label": "pa. pple."}
                  ],
                  "senses": [
                    {
                      "pos": "verb",
                      "def": "To move from one place to another.",
                      "ar": "يَذْهَب؛ يَنْطَلِق",
                      "ex": "We go to school early.",
                      "exAr": "نَذْهَبُ إِلَى المَدْرَسَةِ مُبَكِّرًا.",
                      "verified": true
                    }
                  ]
                }
              ],
              "idioms": [],
              "reverse_ar": []
            }
        """.trimIndent()
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(seedPack.toByteArray()))
        }
    }

    @After
    fun tearDown() {
        audioManager.release()
        db.close()
    }

    @Test
    fun searchHumanThenGo_showsGoCleanlyWithUnifiedVerbFormsAndNoRawDots() {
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

        // Replace inline search with "go" and submit via search button
        composeRule.onNodeWithTag("word_detail_search_field").performTextReplacement("go")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_detail_search_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            val s = vm.uiState.value
            s is WordLoadState.Success && s.entry.word == "go"
        }
        composeRule.waitForIdle()

        // Confirm raw Wiktionary tag strings never appear
        composeRule.onAllNodesWithText("pa. pple.", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("pa. t.", substring = true).assertCountEquals(0)
        // Confirm "Verb forms" section exists
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("verb_forms_section"))
        composeRule.onNodeWithTag("verb_forms_section").assertIsDisplayed()
    }

    @Test
    fun moreScreen_displaysSchemaV4AndSearchTraceDialog() {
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
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("pro_pack_schema_info"))
        composeRule.onNodeWithTag("pro_pack_schema_info").assertIsDisplayed()

        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("more_search_trace_button"))
        composeRule.onNodeWithTag("more_search_trace_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_trace_dialog").assertIsDisplayed()
    }
}
