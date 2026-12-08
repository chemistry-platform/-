package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AppUpdateManager
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.BilingualMessage
import com.example.core.CompoundWordEngine
import com.example.core.InflectionFormHelper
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
import com.example.data.remote.DatamuseApi
import com.example.data.remote.FreeDictionaryApi
import com.example.data.remote.SupabaseRpcOutcome
import com.example.data.remote.TatoebaApi
import com.example.data.remote.WiktionaryApi
import com.example.data.repository.AccountRepository
import com.example.data.repository.LexiconRepository
import com.example.data.repository.WordLoadState
import com.example.domain.model.LanguageDirection
import com.example.domain.model.SenseItem
import com.example.domain.model.SenseSource
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.QuickTranslateScreen
import com.example.ui.screens.SentenceLookupScreen
import com.example.ui.screens.WordDetailScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.viewmodel.MoreViewModel
import com.example.ui.viewmodel.QuickTranslateViewModel
import com.example.ui.viewmodel.SentenceLookupViewModel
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OverhaulAndCompoundsTest {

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
        settings.setShowVulgarMeanings(false)
        themePreferences = ThemePreferences(context)
        networkMonitor = NetworkMonitor(context)
        translationManager = TranslationManager(context, networkMonitor, settings)
        offlineVoicePackManager = OfflineVoicePackManager(context, okHttp, networkMonitor)
        audioManager = AudioPlayerManager(context, okHttp, settings)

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
        db.close()
    }

    private fun testPackV3Json(): String = """
        {
          "version": 3,
          "words": [
            {
              "word": "eat",
              "lang": "en",
              "rank": 420,
              "phonetic": "///iːt///",
              "preview": "v. يَأْكُل؛ يَتَنَاوَل الطَّعَام",
              "senses": [
                {
                  "pos": "verb",
                  "def": "(transitive) To consume (something solid or semi-solid, usually food) by putting it into the mouth and swallowing it.",
                  "ar": "يَأْكُلُ؛ يَتَنَاوَلُ الطَّعَامَ",
                  "expAr": "تَنَاوُلُ الطَّعَامِ وَمَضْغُهُ وَابْتِلَاعُهُ.",
                  "examples": ["They sat down to eat dinner together."],
                  "tags": ["transitive"]
                },
                {
                  "pos": "verb",
                  "def": "(figuratively) To cause (someone) to worry or feel uneasy.",
                  "ar": "يُقْلِقُ؛ يُؤَرِّقُ",
                  "expAr": "يُثِيرُ قَلَقَ شَخْصٍ مَا أَوْ يُزْعِجُهُ بِاسْتِمْرَارٍ.",
                  "examples": ["What is eating him today?"],
                  "tags": ["figurative"]
                },
                {
                  "pos": "verb",
                  "def": "(vulgar) Vulgar offensive sense of eat.",
                  "ar": "مَعْنًى بَذِيءٌ",
                  "tags": ["vulgar"]
                }
              ],
              "examples": [
                {"en": "We eat dinner at seven.", "ar": "نَتَنَاوَلُ الْعَشَاءَ فِي السَّابِعَةِ."}
              ]
            },
            {
              "word": "catch",
              "lang": "en",
              "rank": 480,
              "phonetic": "/kætʃ/",
              "preview": "v. يُمْسِكُ؛ يَلْتَقِطُ",
              "senses": [
                {
                  "pos": "verb",
                  "def": "To capture or seize something moving.",
                  "ar": "يُمْسِكُ؛ يَلْتَقِطُ",
                  "examples": ["He tried to catch the ball."]
                }
              ]
            },
            {
              "word": "caught",
              "lang": "en",
              "rank": 900,
              "preview": "v. أَمْسَكَ (الماضي من catch)",
              "inflectionOf": {
                "base": "catch",
                "label": "Simple past and past participle",
                "labelAr": "الماضي والتصريف الثالث"
              },
              "senses": [
                {
                  "pos": "verb",
                  "def": "Simple past and past participle of catch.",
                  "ar": "أَمْسَكَ؛ الْتَقَطَ"
                }
              ]
            },
            {
              "word": "undertake",
              "lang": "en",
              "rank": 1500,
              "preview": "v. يَتَعَهَّدُ؛ يَتَوَلَّى",
              "senses": [
                {
                  "pos": "verb",
                  "def": "To take on a task or responsibility.",
                  "ar": "يَتَعَهَّدُ؛ يَتَوَلَّى"
                }
              ]
            },
            {
              "word": "undertaken",
              "lang": "en",
              "rank": 2200,
              "preview": "v. تَوَلَّى (التصريف الثالث)",
              "senses": [
                {
                  "pos": "verb",
                  "def": "Past participle of undertake.",
                  "ar": "تَوَلَّى؛ تَعَهَّدَ بِـ"
                }
              ]
            },
            {
              "word": "slay",
              "lang": "en",
              "rank": 3500,
              "preview": "v. يَقْتُلُ؛ يَذْبَحُ",
              "senses": [
                {
                  "pos": "verb",
                  "def": "(literary) To kill violently.",
                  "ar": "يَقْتُلُ؛ يَذْبَحُ",
                  "tags": ["literary"]
                }
              ]
            },
            {
              "word": "run",
              "lang": "en",
              "rank": 50,
              "phonetic": "/rʌn/",
              "preview": "v. يَجْرِي؛ يُدِيرُ",
              "senses": [
                {
                  "pos": "verb",
                  "def": "(heading) To move swiftly on foot.",
                  "ar": "يَجْرِي؛ يَرْكُضُ",
                  "tags": ["figurative"],
                  "examples": ["I run in the park every morning."]
                },
                {
                  "pos": "verb",
                  "def": "To manage or operate an organization.",
                  "ar": "يُدِيرُ؛ يُشَغِّلُ",
                  "tags": ["figurative"]
                }
              ]
            },
            {
              "word": "bother",
              "lang": "en",
              "rank": 1100,
              "preview": "v. يُزْعِجُ؛ يُضَايِقُ",
              "senses": [
                {
                  "pos": "verb",
                  "def": "To annoy, disturb, or cause trouble to someone.",
                  "ar": "يُزْعِجُ؛ يُضَايِقُ",
                  "examples": ["Please do not bother him while he studies."]
                }
              ]
            },
            {
              "word": "rock",
              "lang": "en",
              "rank": 600,
              "preview": "n. صَخْرَةٌ؛ حَجَرٌ",
              "senses": [
                {
                  "pos": "noun",
                  "def": "A large mass of stone forming a cliff or hill.",
                  "ar": "صَخْرَةٌ؛ حَجَرٌ",
                  "examples": ["We climbed the steep rock."]
                }
              ]
            },
            {
              "word": "human",
              "lang": "en",
              "rank": 410,
              "phonetic": "/ˈhjuːmən/",
              "preview": "adj. بَشَرِيّ؛ إِنْسَانِيّ؛ n. إِنْسَانٌ",
              "senses": [
                {
                  "pos": "adjective",
                  "def": "Relating to or characteristic of humankind.",
                  "ar": "بَشَرِيٌّ؛ إِنْسَانِيٌّ"
                },
                {
                  "pos": "noun",
                  "def": "A human being; a person.",
                  "ar": "إِنْسَانٌ؛ بَشَرٌ"
                }
              ]
            }
          ],
          "compounds": [
            {
              "word": "human-made",
              "variants": ["human made", "humanmade"],
              "category": "compound adjective",
              "categoryAr": "صفة مركبة",
              "formula": "noun + past participle",
              "formulaAr": "اسم + اسم مفعول",
              "parts": [
                {"text": "human", "ar": "بَشَرِيّ", "role": "noun"},
                {"text": "made", "ar": "مَصْنُوع", "role": "past participle"}
              ],
              "ar": "مِنْ صُنْعِ الْإِنْسَانِ؛ اصْطِنَاعِيٌّ",
              "def": "Created or caused by humans rather than occurring naturally.",
              "expAr": "مُحْدَثٌ أَوْ مَصْنُوعٌ بِفِعْلِ الْبَشَرِ وَلَيْسَ طَبِيعِيّاً.",
              "ex": "Climate scientists study both natural and human-made changes.",
              "exAr": "يَدْرُسُ عُلَمَاءُ الْمُنَاخِ التَّغَيُّرَاتِ الطَّبِيعِيَّةَ وَالَّتِي مِنْ صُنْعِ الْإِنْسَانِ.",
              "rank": 1450
            },
            {
              "word": "hand-made",
              "variants": ["handmade", "hand made"],
              "category": "compound adjective",
              "categoryAr": "صفة مركبة",
              "formula": "noun + past participle",
              "formulaAr": "اسم + اسم مفعول",
              "parts": [
                {"text": "hand", "ar": "يَد", "role": "noun"},
                {"text": "made", "ar": "مَصْنُوع", "role": "past participle"}
              ],
              "ar": "مَصْنُوعٌ يَدَوِيّاً؛ صُنْعٌ يَدَوِيٌّ",
              "def": "Made by hand rather than by a machine.",
              "expAr": "مَصْنُوعٌ بِالْيَدِ وَلَيْسَ بِالْآلَةِ.",
              "ex": "She bought a hand-made ceramic vase.",
              "exAr": "اِشْتَرَتْ مَزْهَرِيَّةً خَزَفِيَّةً مَصْنُوعَةً يَدَوِيّاً.",
              "rank": 1200
            },
            {
              "word": "breathtaking",
              "variants": ["breath-taking", "breath taking"],
              "category": "compound adjective",
              "categoryAr": "صفة مركبة",
              "formula": "noun + present participle",
              "formulaAr": "اسم + اسم فاعل",
              "parts": [
                {"text": "breath", "ar": "نَفَس", "role": "noun"},
                {"text": "taking", "ar": "آخِذ", "role": "present participle"}
              ],
              "ar": "يَخْطِفُ الْأَنْفَاسَ؛ خَلَّابٌ",
              "def": "Astonishing or extraordinarily beautiful.",
              "expAr": "شَدِيدُ الْجَمَالِ بِحَيْثُ يَخْطِفُ الْأَنْفَاسَ.",
              "ex": "The view from the peak was breathtaking.",
              "exAr": "كَانَ الْمَنْظَرُ مِنَ الْقِمَّةِ يَخْطِفُ الْأَنْفَاسَ.",
              "rank": 1500
            },
            {
              "word": "well-known",
              "variants": ["well known"],
              "category": "compound adjective",
              "categoryAr": "صفة مركبة",
              "formula": "adverb + past participle",
              "formulaAr": "ظرف + اسم مفعول",
              "parts": [
                {"text": "well", "ar": "جَيِّداً", "role": "adverb"},
                {"text": "known", "ar": "مَعْرُوف", "role": "past participle"}
              ],
              "ar": "مَعْرُوفٌ جَيِّداً؛ مَشْهُورٌ",
              "def": "Widely known and recognized by many people.",
              "expAr": "مَشْهُورٌ عَلَى نِطَاقٍ وَاسِعٍ.",
              "ex": "He is a well-known writer.",
              "exAr": "هُوَ كَاتِبٌ مَعْرُوفٌ.",
              "rank": 900
            },
            {
              "word": "long-term",
              "variants": ["long term"],
              "category": "compound adjective",
              "categoryAr": "صفة مركبة",
              "formula": "adjective + noun",
              "formulaAr": "صفة + اسم",
              "parts": [
                {"text": "long", "ar": "طَوِيل", "role": "adjective"},
                {"text": "term", "ar": "أَمَد", "role": "noun"}
              ],
              "ar": "طَوِيلُ الْأَمَدِ؛ بَعِيدُ الْمَدَى",
              "def": "Relating to a long period of time.",
              "expAr": "مُمْتَدٌّ لِفَتْرَةٍ زَمَنِيَّةٍ طَوِيلَةٍ.",
              "ex": "Education brings long-term benefits.",
              "exAr": "التَّعْلِيمُ يَجْلِبُ فَوَائِدَ طَوِيلَةَ الْأَمَدِ.",
              "rank": 850
            },
            {
              "word": "eco-friendly",
              "variants": ["eco friendly", "ecofriendly"],
              "category": "compound adjective",
              "categoryAr": "صفة مركبة",
              "formula": "prefix + adjective",
              "formulaAr": "بادئة + صفة",
              "parts": [
                {"text": "eco", "ar": "بِيئِيّ", "role": "prefix"},
                {"text": "friendly", "ar": "صَدِيق", "role": "adjective"}
              ],
              "ar": "صَدِيقٌ لِلْبِيئَةِ",
              "def": "Not harmful to the environment.",
              "expAr": "غَيْرُ ضَارٍّ بِالْبِيئَةِ.",
              "ex": "They chose eco-friendly materials.",
              "exAr": "اِخْتَارُوا مَوَادَّ صَدِيقَةً لِلْبِيئَةِ.",
              "rank": 1600
            }
          ],
          "reverse_ar": [
            {
              "ar": "مر",
              "voc": "مُرّ",
              "matches": [{"en": "bitter", "pos": "adjective", "def": "Having a sharp, pungent taste.", "rank": 2100, "src": "omwn"}]
            },
            {
              "ar": "مر",
              "voc": "مَرَّ",
              "matches": [{"en": "pass", "pos": "verb", "def": "To move past something.", "rank": 450, "src": "omwn"}]
            }
          ]
        }
    """.trimIndent()

    private fun testAccountRepo(): AccountRepository {
        val fakeStore = object : AccountSessionStore {
            private var saved: AccountSession? = AccountSession(
                token = "tok",
                fullName = "Test User",
                fullNameNormalized = "test user",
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
        return AccountRepository(
            sessionStore = fakeStore,
            remoteApi = fakeApi,
            isOnlineCheck = { false }
        )
    }

    @Test
    fun a1_irregularInflections_caughtUndertakenSlay_resolveToCorrectFormsAndNeverUnknownForm() {
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(testPackV3Json().toByteArray()))

            // "caught" -> Past tense & past participle of "catch", NEVER "Unknown form"
            val caughtParsed = InflectionFormHelper.detectKnownInflection("caught")
            assertNotNull(caughtParsed)
            assertEquals("catch", caughtParsed!!.baseWord)
            assertFalse(caughtParsed.labelEn.contains("Unknown", ignoreCase = true))
            assertTrue(caughtParsed.labelEn.contains("catch", ignoreCase = true) ||
                caughtParsed.labelEn.contains("Past", ignoreCase = true))

            val caughtState = repository.observeWordEntry("caught")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            val caughtHeader = caughtState.entry.inflectedFormHeader
            assertNotNull(caughtHeader)
            assertEquals("catch", caughtHeader!!.baseWord)
            assertFalse(caughtHeader.grammaticalLabelEn.contains("Unknown", ignoreCase = true))

            // "undertaken" & "slay"
            val undertakenParsed = InflectionFormHelper.detectKnownInflection("undertaken")
            assertNotNull(undertakenParsed)
            assertEquals("undertake", undertakenParsed!!.baseWord)
            assertFalse(undertakenParsed.labelEn.contains("Unknown", ignoreCase = true))

            val slayState = repository.observeWordEntry("slay")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            assertTrue(slayState.entry.verbForms.any { it.wordForm.equals("slew", ignoreCase = true) })
            assertTrue(slayState.entry.verbForms.any { it.wordForm.equals("slain", ignoreCase = true) })
        }
    }

    @Test
    fun a3_a5_a6_a7_a9_a10_a11_entryQuality_eatRunBotherRock_andUiRendering() {
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(testPackV3Json().toByteArray()))

            // Eat: separate concise definitionArabic & explanationArabic, NO fake templates, NO repeated tokens
            val eatState = repository.observeWordEntry("eat")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            val eatEntry = eatState.entry
            assertEquals("/iːt/", ArabicTextUtils.cleanIpaPhonemic(eatEntry.usIpa))
            val firstEatSense = eatEntry.posGroups.first().senses.first()
            assertEquals("يَأْكُلُ؛ يَتَنَاوَلُ الطَّعَامَ", firstEatSense.definitionArabic)
            assertEquals("تَنَاوُلُ الطَّعَامِ وَمَضْغُهُ وَابْتِلَاعُهُ.", firstEatSense.explanationArabic)
            assertFalse(firstEatSense.definitionArabic.orEmpty().contains("للقيام أو القيام"))
            eatEntry.posGroups.flatMap { it.senses }.flatMap { it.examples }.forEach { ex ->
                assertFalse(ex.equals("We often eat.", ignoreCase = true))
                assertFalse(ex.equals("Please eat meat.", ignoreCase = true))
                assertFalse(ex.equals("Eat bread.", ignoreCase = true))
            }

            // Run: strip (heading) markers, verify #Top 500 LTR isolate
            val runState = repository.observeWordEntry("run")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            val runEntry = runState.entry
            val cleanedRunDef = ArabicTextUtils.stripDefinitionMarkers(runEntry.posGroups.first().senses.first().definition).first
            assertFalse(cleanedRunDef.contains("(heading)"))
            assertEquals("\u2066#Top 500\u2069", ArabicTextUtils.formatTopRankBadge(500))

            // Bother & Rock clean load
            val botherState = repository.observeWordEntry("bother")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            assertTrue(botherState.entry.posGroups.isNotEmpty())
            val rockState = repository.observeWordEntry("rock")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            assertTrue(rockState.entry.posGroups.isNotEmpty())
        }

        // SentenceVerificationGate rejects bad repeated Arabic tokens & generic templates
        assertTrue(SentenceVerificationGate.hasRepeatedArabicTokens("للقيام أو القيام بشيء"))
        assertFalse(SentenceVerificationGate.isCleanArabicGloss("للقيام أو القيام بشيء"))
        assertTrue(SentenceVerificationGate.isCleanArabicExplanation("تَنَاوُلُ الطَّعَامِ وَمَضْغُهُ."))
        assertTrue(SentenceVerificationGate.isTemplateExample("Eat bread."))
        assertTrue(SentenceVerificationGate.isTemplateExample("I eat every day."))
        assertTrue(SentenceVerificationGate.isTemplateExample("They are eating now."))

        // Render WordDetailScreen for "eat": verify separate Arabic meaning + explanation + US/UK def audio buttons + hidden vulgar notice
        val vm = WordDetailViewModel(repository, translationManager, settings, "eat")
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
            vm.uiState.value is WordLoadState.Success &&
                composeRule.onAllNodesWithTag("headword_frequency_tags").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("vulgar_hidden_notice"))
        composeRule.onNodeWithTag("vulgar_hidden_notice").assertIsDisplayed()

        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("sense_arabic_def_verb_1"))
        composeRule.onNodeWithTag("sense_arabic_def_verb_1").assertIsDisplayed()
        composeRule.onNodeWithTag("sense_arabic_exp_verb_1").assertIsDisplayed()

        // Rule A2: US/UK speaker buttons exist beside the English definition
        composeRule.onNodeWithTag("speaker_def_verb_1_us").assertIsDisplayed()
        composeRule.onNodeWithTag("speaker_def_verb_1_uk").assertIsDisplayed()
    }

    @Test
    fun a8_vulgarFilter_hiddenByDefault_andMoreToggleRevealsInWordDetail() {
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(testPackV3Json().toByteArray()))
        }

        // Default OFF
        assertFalse(settings.showVulgarMeanings.value)
        assertTrue(LinguisticRanker.isVulgarOrOffensive(
            SenseItem(index = 1, partOfSpeech = "verb", partOfSpeechArabic = "فعل", definition = "(vulgar) Vulgar offensive sense.", usageLabels = listOf("vulgar"))
        ))

        // Render MoreScreen and toggle Switch ON
        val moreVm = MoreViewModel(
            repository = repository,
            updateManager = AppUpdateManager(context, okHttp, networkMonitor),
            offlinePackManager = packManager,
            offlineVoicePackManager = offlineVoicePackManager,
            themePreferences = themePreferences,
            settingsPreferences = settings,
            audioPlayerManager = audioManager,
            accountRepository = testAccountRepo()
        )
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.LIGHT) {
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
        composeRule.onNodeWithTag("more_settings_list")
            .performScrollToNode(hasTestTag("setting_show_vulgar_switch"))
        // Scroll slightly further so switch isn't under the bottom-right floating back-to-top button
        composeRule.onNodeWithTag("more_settings_list")
            .performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.35f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setting_show_vulgar_switch").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
            composeRule.mainClock.advanceTimeByFrame()
            settings.showVulgarMeanings.value
        }
        assertTrue(settings.showVulgarMeanings.value)
    }

    @Test
    fun a12_arabicVocalizedForms_murrVsMarra_preservedSeparately() {
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(testPackV3Json().toByteArray()))
            val state = repository.observeWordEntry("مر")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            val groups = state.entry.reverseArabicGroups
            val canonMurr = ArabicTextUtils.canonicalizeArabicWithDiacritics("مُرّ")
            val canonMarra = ArabicTextUtils.canonicalizeArabicWithDiacritics("مَرَّ")
            assertTrue(
                "Expected مُرّ -> bitter in $groups",
                groups.any { ArabicTextUtils.canonicalizeArabicWithDiacritics(it.vocalizedForm) == canonMurr && it.matches.any { m -> m.englishWord == "bitter" } }
            )
            assertTrue(
                "Expected مَرَّ -> pass in $groups",
                groups.any { ArabicTextUtils.canonicalizeArabicWithDiacritics(it.vocalizedForm) == canonMarra && it.matches.any { m -> m.englishWord == "pass" } }
            )
        }
    }

    @Test
    fun b2_b3_b4_compoundsLookup_variants_parts_baseWordCategories_andArabicCompounds() {
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(testPackV3Json().toByteArray()))

            // B2: "hand-made", "handmade", "hand made" all resolve identically to CompoundWordHeaderCard
            for (variant in listOf("hand-made", "handmade", "hand made")) {
                val state = repository.observeWordEntry(variant)
                    .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
                assertNotNull("Expected compoundInfo for $variant", state.entry.compoundInfo)
                assertEquals("hand-made", state.entry.compoundInfo!!.word)
            }
            for (comp in listOf("human-made", "breathtaking", "well-known", "long-term")) {
                val state = repository.observeWordEntry(comp)
                    .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
                assertNotNull("Expected compoundInfo for $comp", state.entry.compoundInfo)
            }

            // B4: Arabic reverse compound resolution ("طويل الأمد" & "صديق للبيئة")
            val arLongTerm = repository.observeWordEntry("طويل الأمد")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            assertNotNull(arLongTerm.entry.compoundInfo)
            assertEquals("long-term", arLongTerm.entry.compoundInfo!!.word)

            val arEco = repository.observeWordEntry("صديق للبيئة")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            assertNotNull(arEco.entry.compoundInfo)
            assertEquals("eco-friendly", arEco.entry.compoundInfo!!.word)

            // B3: Base word "human" has Compound Adjectives section containing "human-made"
            val humanState = repository.observeWordEntry("human")
                .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
            assertTrue(humanState.entry.baseCompoundAdjectives.any { it.word == "human-made" })
        }

        val humanVm = WordDetailViewModel(repository, translationManager, settings, "human")
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.DARK) {
                WordDetailScreen(
                    viewModel = humanVm,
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
            humanVm.uiState.value is WordLoadState.Success
        }
        composeRule.onNodeWithTag("word_detail_result_list")
            .performScrollToNode(hasTestTag("compound_adj_item_human-made"))
        composeRule.onNodeWithTag("compound_adj_item_human-made").assertIsDisplayed()
    }

    @Test
    fun b1_oneTapSearch_routesCompoundsToWordAndSentencesToSentenceLookup() {
        runBlocking {
            packManager.importPackFromJsonStream(ByteArrayInputStream(testPackV3Json().toByteArray()))

            assertTrue(repository.isDirectDictionaryOrCompoundQuery("hand made"))
            assertTrue(repository.isDirectDictionaryOrCompoundQuery("طويل الأمد"))
            assertFalse(repository.isDirectDictionaryOrCompoundQuery("I want to travel tomorrow"))
        }

        val qtVm = QuickTranslateViewModel(repository, "", LanguageDirection.EN_TO_AR)
        var openedWord: String? = null
        var openedSentence: String? = null
        composeRule.setContent {
            AlMakhzanjiTheme(themeMode = ThemeMode.LIGHT) {
                QuickTranslateScreen(
                    viewModel = qtVm,
                    audioManager = audioManager,
                    onBack = {},
                    onOpenWord = { openedWord = it },
                    onOpenSentence = { openedSentence = it }
                )
            }
        }

        // 1 tap Search for compound "hand made" -> WordDetail
        composeRule.onNodeWithTag("quick_translate_input").performTextReplacement("hand made")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_translate_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000L) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
            composeRule.mainClock.advanceTimeByFrame()
            openedWord == "hand made"
        }
        assertEquals("hand made", openedWord)

        // 1 tap Search for Arabic compound "طويل الأمد" -> WordDetail
        openedWord = null
        composeRule.onNodeWithTag("quick_translate_input").performTextReplacement("طويل الأمد")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_translate_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000L) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
            composeRule.mainClock.advanceTimeByFrame()
            openedWord == "طويل الأمد"
        }
        assertEquals("طويل الأمد", openedWord)

        // 1 tap Search for full sentence -> SentenceLookup
        openedSentence = null
        composeRule.onNodeWithTag("quick_translate_input").performTextReplacement("I want to travel tomorrow")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_translate_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000L) {
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(50, TimeUnit.MILLISECONDS)
            composeRule.mainClock.advanceTimeByFrame()
            openedSentence == "I want to travel tomorrow"
        }
        assertEquals("I want to travel tomorrow", openedSentence)
    }
}
