package com.example

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AppUpdateManager
import com.example.core.AudioPlayerManager
import com.example.core.BilingualMessage
import com.example.core.NetworkMonitor
import com.example.core.OfflinePackManager
import com.example.core.OfflineVoicePackManager
import com.example.core.SecretAdminTapDetector
import com.example.core.TranslationManager
import com.example.core.UserSettingsPreferences
import com.example.data.local.AppDatabase
import com.example.data.remote.AccountRemoteApi
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUserRecord
import com.example.data.remote.AdminUsersOutcome
import com.example.data.remote.DatamuseApi
import com.example.data.remote.FreeDictionaryApi
import com.example.data.remote.SupabaseRpcOutcome
import com.example.data.remote.TatoebaApi
import com.example.data.remote.WiktionaryApi
import com.example.data.repository.AccountRepository
import com.example.data.repository.LexiconRepository
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.viewmodel.AccountViewModel
import com.example.ui.viewmodel.AdminPanelViewModel
import com.example.ui.viewmodel.MoreViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecretGestureAndAdminPanelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tapDetector_requiresTenTapsWithin6sWithMax2sGapAndResetsCleanly() {
        var nowMs = 1_000L
        val detector = SecretAdminTapDetector(clockMs = { nowMs })

        // 9 rapid taps do not trigger
        repeat(9) {
            assertFalse(detector.registerTap())
            nowMs += 300L
        }
        assertEquals(9, detector.currentTapCount)
        // 10th tap within 6,000 ms triggers and resets
        assertTrue(detector.registerTap())
        assertEquals(0, detector.currentTapCount)

        // Gap > 2,000 ms resets counter back to 1 on next tap
        nowMs = 10_000L
        repeat(5) {
            assertFalse(detector.registerTap())
            nowMs += 400L
        }
        assertEquals(5, detector.currentTapCount)
        nowMs += 2_100L // > 2000ms gap
        assertFalse(detector.registerTap())
        assertEquals(1, detector.currentTapCount)

        // Total window > 6,000 ms resets even with <= 2s gaps
        nowMs = 50_000L
        repeat(9) {
            assertFalse(detector.registerTap())
            nowMs += 700L // 9 * 700 = 6300ms total by 10th tap
        }
        assertFalse(detector.registerTap())
        assertEquals(1, detector.currentTapCount)

        // Explicit reset clears progress
        detector.reset()
        assertEquals(0, detector.currentTapCount)
    }

    @Test
    fun accountScreen_hasZeroVisibleAdminTextAndUnlocksViaTenTapsWithoutClickSemantics() {
        val repo = AccountRepository(
            sessionStore = InMemorySessionStore(null),
            remoteApi = StubAccountApi(),
            isOnlineCheck = { false },
            appVersion = "1.0.0"
        )
        val vm = AccountViewModel(repo)

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                AccountScreen(
                    viewModel = vm,
                    onOpenPrivacyPolicy = {}
                )
            }
        }

        // Zero visible "Admin" / "المشرف" / legacy button anywhere on normal AccountScreen
        assertTrue(composeRule.onAllNodesWithTag("account_admin_link").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Admin", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("المشرف", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("account_admin_code_input").fetchSemanticsNodes().isEmpty())

        // Arabic header title must NOT expose OnClick accessibility semantics
        composeRule.onNodeWithTag("account_header_ar_title")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))

        // 9 taps keep admin form hidden
        repeat(9) {
            composeRule.onNodeWithTag("account_header_ar_title").performTouchInput { click() }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("account_admin_code_input").fetchSemanticsNodes().isEmpty())

        // 10th tap silently reveals Admin sign in form
        composeRule.onNodeWithTag("account_header_ar_title").performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Admin sign in").onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_admin_code_input").performScrollTo().assertIsDisplayed()

        // Back button exits Admin mode cleanly
        composeRule.onNodeWithTag("account_admin_back").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("account_admin_code_input").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun moreScreen_hidesAdminRowForNonAdminUser() {
        val moreVm = buildMoreViewModel(
            session = AccountSession(
                token = "user-tok",
                fullName = "Sara Ahmed Ali",
                fullNameNormalized = "sara ahmed ali",
                phoneE164 = "+201012345678",
                birthDate = "1996-02-10",
                isAdmin = false
            )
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
                    onOpenWord = {},
                    onOpenAdminPanel = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("more_open_admin_panel").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("admin_total_users_card").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun moreScreen_showsSingleAdminRowForAdminAndInvokesCallback() {
        val moreVm = buildMoreViewModel(
            session = AccountSession(
                token = "admin-tok",
                fullName = "Admin",
                fullNameNormalized = "admin",
                phoneE164 = "+201099998888",
                birthDate = "1970-01-01",
                isAdmin = true
            )
        )
        var openedAdminPanel = false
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
                    onOpenWord = {},
                    onOpenAdminPanel = { openedAdminPanel = true }
                )
            }
        }
        assertTrue(composeRule.onAllNodesWithTag("admin_total_users_card").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("more_open_admin_panel"))
        composeRule.onNodeWithTag("more_open_admin_panel").assertIsDisplayed().performClick()
        assertTrue("Tapping Admin Panel row should open separate screen", openedAdminPanel)
    }

    @Test
    fun adminPanelScreen_rendersFullPageTopBarCountSearchSortUsersAndBackArrow() {
        val adminRepo = AccountRepository(
            sessionStore = InMemorySessionStore(
                AccountSession(
                    token = "admin-tok",
                    fullName = "Admin",
                    fullNameNormalized = "admin",
                    phoneE164 = "+201099998888",
                    birthDate = "1970-01-01",
                    isAdmin = true
                )
            ),
            remoteApi = StubAccountApi(),
            isOnlineCheck = { true },
            appVersion = "1.0.0"
        )
        val panelVm = AdminPanelViewModel(adminRepo, SavedStateHandle())
        var backedOut = false

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                AdminPanelScreen(
                    viewModel = panelVm,
                    onBack = { backedOut = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_panel_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_total_users_card").assertIsDisplayed()
        composeRule.onNodeWithText("Registered users").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_panel_list")
            .performScrollToNode(hasTestTag("admin_search_input"))
        composeRule.onNodeWithTag("admin_search_input").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_panel_list")
            .performScrollToNode(hasTestTag("admin_sort_newest"))
        composeRule.onNodeWithTag("admin_sort_newest").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_panel_list")
            .performScrollToNode(hasTestTag("admin_user_card_+201055551111"))
        composeRule.onNodeWithText("Mona Hassan Ali").assertIsDisplayed()

        // Collapsing header scrolled away -> tap floating back-to-top to reveal header & back arrow
        composeRule.onNodeWithTag("admin_floating_top").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_panel_back_button").assertIsDisplayed().performClick()
        assertTrue(backedOut)
    }

    private fun buildMoreViewModel(session: AccountSession): MoreViewModel {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        openedDatabases += db
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(50, TimeUnit.MILLISECONDS)
            .readTimeout(50, TimeUnit.MILLISECONDS)
            .build()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val retrofit = Retrofit.Builder().baseUrl("http://127.0.0.1:1/").client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi)).build()
        val scalarRetrofit = Retrofit.Builder().baseUrl("http://127.0.0.1:1/").client(okHttp).build()
        val networkMonitor = NetworkMonitor(context)
        val settings = UserSettingsPreferences(context)
        val themePrefs = ThemePreferences(context)
        val translationManager = TranslationManager(context, networkMonitor, settings)
        val voicePackManager = OfflineVoicePackManager(context, okHttp, networkMonitor)
        val audioManager = AudioPlayerManager(context, okHttp, settings, offlineVoicePackManager = voicePackManager)
        openedAudioManagers += audioManager
        val packManager = OfflinePackManager(context, db.lexiconDao(), okHttp, networkMonitor)
        val lexRepo = LexiconRepository(
            dao = db.lexiconDao(),
            dictionaryApi = retrofit.create(FreeDictionaryApi::class.java),
            datamuseApi = retrofit.create(DatamuseApi::class.java),
            wiktionaryApi = scalarRetrofit.create(WiktionaryApi::class.java),
            tatoebaApi = scalarRetrofit.create(TatoebaApi::class.java),
            translationManager = translationManager,
            audioPlayerManager = audioManager,
            networkMonitor = networkMonitor
        )
        val updateManager = AppUpdateManager(context, okHttp, networkMonitor)
        val accountRepo = AccountRepository(
            sessionStore = InMemorySessionStore(session),
            remoteApi = StubAccountApi(),
            isOnlineCheck = { false },
            appVersion = "1.0.0"
        )
        return MoreViewModel(
            lexRepo, updateManager, packManager, voicePackManager,
            themePrefs, settings, audioManager, accountRepo
        )
    }

    companion object {
        private val openedDatabases = mutableListOf<AppDatabase>()
        private val openedAudioManagers = mutableListOf<AudioPlayerManager>()

        @JvmStatic
        @AfterClass
        fun tearDownResources() {
            openedAudioManagers.forEach { runCatching { it.release() } }
            openedAudioManagers.clear()
            openedDatabases.forEach { runCatching { it.close() } }
            openedDatabases.clear()
        }
    }

    private class InMemorySessionStore(private var current: AccountSession?) : AccountSessionStore {
        override fun readSession(): AccountSession? = current
        override fun saveSession(session: AccountSession) { current = session }
        override fun clearSession(destroyKey: Boolean) { current = null }
    }

    private class StubAccountApi : AccountRemoteApi {
        private fun offlineErr() = SupabaseRpcOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
        override suspend fun registerUser(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
        override suspend fun signIn(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
        override suspend fun validateSession(token: String, appVersion: String) = offlineErr()
        override suspend fun signOut(token: String) = offlineErr()
        override suspend fun deleteAccount(token: String) = offlineErr()
        override suspend fun adminSignIn(phoneE164: String, adminCode: String, appVersion: String) = offlineErr()
        override suspend fun adminCountUsers(token: String) = AdminCountOutcome.Success(1)
        override suspend fun adminListUsers(token: String, query: String, page: Int, pageSize: Int, sortBy: String) =
            AdminUsersOutcome.Success(
                totalCount = 1,
                page = 1,
                pageSize = 20,
                users = listOf(
                    AdminUserRecord(
                        id = "u-1",
                        fullName = "Mona Hassan Ali",
                        phoneE164 = "+201055551111",
                        birthDate = "1994-09-12",
                        createdAtIso = "2026-12-01T10:00:00Z",
                        lastSeenAtIso = "2026-12-02T10:00:00Z",
                        status = "active",
                        appVersion = "1.0.0"
                    )
                )
            )
    }
}
