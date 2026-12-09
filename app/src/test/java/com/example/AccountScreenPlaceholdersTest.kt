package com.example

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.BilingualMessage
import com.example.core.LastProfilePrefill
import com.example.data.remote.AccountRemoteApi
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUsersOutcome
import com.example.data.remote.SupabaseRpcOutcome
import com.example.data.repository.AccountRepository
import com.example.ui.screens.AccountScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AccountViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountScreenPlaceholdersTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val bannedSamples = listOf(
        "Ahmed",
        "أحمد محمد علي",
        "01012345678",
        "1998-05-20",
        "الاسم واسم الأب",
        "three-part",
        "YYYY-MM-DD"
    )

    private fun buildAccountViewModel(prefill: LastProfilePrefill? = null): AccountViewModel {
        val repo = AccountRepository(
            sessionStore = FakeSessionStore(prefill = prefill),
            remoteApi = StubAccountApi(),
            isOnlineCheck = { false },
            appVersion = "1.0.0"
        )
        return AccountViewModel(repo)
    }

    private fun assertAllFieldsEmptyWithShortPlaceholdersAndNoSamples() {
        composeRule.onNodeWithTag("account_full_name_input")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        composeRule.onNodeWithTag("account_phone_input")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        composeRule.onNodeWithTag("account_birth_date_input")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))

        composeRule.onNodeWithText("Name / الاسم").assertIsDisplayed()
        composeRule.onNodeWithText("Phone number / رقم الهاتف").assertIsDisplayed()
        composeRule.onNodeWithText("Birth date / تاريخ الميلاد").assertIsDisplayed()

        composeRule.onNodeWithText("Full name").assertIsDisplayed()
        composeRule.onNodeWithText("الاسم الكامل").assertIsDisplayed()
        composeRule.onNodeWithText("Phone number").assertIsDisplayed()
        composeRule.onNodeWithText("رقم الهاتف").assertIsDisplayed()
        composeRule.onNodeWithText("Birth date").assertIsDisplayed()
        composeRule.onNodeWithText("تاريخ الميلاد").assertIsDisplayed()
        composeRule.onNodeWithText("EG +20").assertIsDisplayed()

        for (banned in bannedSamples) {
            assertTrue(
                "Unexpected sample or verbose hint '$banned' found on AccountScreen",
                composeRule.onAllNodesWithText(banned, substring = true, ignoreCase = true)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
        }
    }

    @Test
    fun registerAndSignInTabs_startEmptyWithShortPlaceholdersAndZeroSampleValues() {
        val vm = buildAccountViewModel()

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                AccountScreen(
                    viewModel = vm,
                    onOpenPrivacyPolicy = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1) Register tab
        assertAllFieldsEmptyWithShortPlaceholdersAndNoSamples()

        // 2) Sign in tab
        composeRule.onNodeWithTag("account_tab_sign_in").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertAllFieldsEmptyWithShortPlaceholdersAndNoSamples()

        // 3) Back to Register tab and verify typing hides placeholder and clearing restores it
        composeRule.onNodeWithTag("account_tab_register").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("account_full_name_input").performScrollTo().performTextInput("Omar Khaled Mahmoud")
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Name / الاسم").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("account_full_name_input").performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Name / الاسم").assertIsDisplayed()

        composeRule.onNodeWithTag("account_phone_input").performScrollTo().performTextInput("1098765432")
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Phone number / رقم الهاتف").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("account_phone_input").performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Phone number / رقم الهاتف").assertIsDisplayed()

        composeRule.onNodeWithTag("account_birth_date_input").performScrollTo().performTextInput("20/05/1995")
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Birth date / تاريخ الميلاد").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("account_birth_date_input").performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Birth date / تاريخ الميلاد").assertIsDisplayed()
    }

    @Test
    fun majorUpdatePrefill_remainsSupportedAsRealText() {
        val vm = buildAccountViewModel(
            prefill = LastProfilePrefill(
                fullName = "Mona Hassan Ali",
                phoneE164 = "+201234567890",
                birthDate = "1994-03-11"
            )
        )

        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                AccountScreen(
                    viewModel = vm,
                    onOpenPrivacyPolicy = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("account_full_name_input")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Mona Hassan Ali")))
        composeRule.onNodeWithTag("account_phone_input")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("1234567890")))
        composeRule.onNodeWithTag("account_birth_date_input")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("1994-03-11")))
    }

    @Test
    fun stringResources_containNoSampleAccountValues() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val forbidden = listOf("Ahmed", "أحمد محمد علي", "01012345678", "1998-05-20")
        for (field in R.string::class.java.fields) {
            val resId = field.getInt(null)
            val text = context.getString(resId)
            for (sample in forbidden) {
                assertFalse(
                    "R.string.${field.name} unexpectedly contains '$sample': $text",
                    text.contains(sample, ignoreCase = true)
                )
            }
        }
    }

    private class FakeSessionStore(
        private var current: AccountSession? = null,
        private var prefill: LastProfilePrefill? = null
    ) : AccountSessionStore {
        override fun readSession(): AccountSession? = current
        override fun saveSession(session: AccountSession) { current = session }
        override fun clearSession(destroyKey: Boolean) { current = null }
        override fun readPrefill(): LastProfilePrefill? = prefill
        override fun savePrefill(prefill: LastProfilePrefill) { this.prefill = prefill }
        override fun clearPrefill() { prefill = null }
    }

    private class StubAccountApi : AccountRemoteApi {
        private fun offlineErr() = SupabaseRpcOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
        override suspend fun registerUser(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
        override suspend fun signIn(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offlineErr()
        override suspend fun validateSession(token: String, appVersion: String) = offlineErr()
        override suspend fun signOut(token: String) = offlineErr()
        override suspend fun deleteAccount(token: String) = offlineErr()
        override suspend fun adminSignIn(phoneE164: String, adminCode: String, appVersion: String) = offlineErr()
        override suspend fun adminCountUsers(token: String) = AdminCountOutcome.Success(0)
        override suspend fun adminListUsers(token: String, query: String, page: Int, pageSize: Int, sortBy: String) =
            AdminUsersOutcome.Success(totalCount = 0, page = 1, pageSize = 20, users = emptyList())
    }
}
