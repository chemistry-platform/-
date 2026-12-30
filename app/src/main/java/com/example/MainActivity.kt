package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.CrashReporter
import com.example.core.LocalAppLanguage
import com.example.core.OfflinePackState
import com.example.core.UpdateUiState
import com.example.di.AppContainer
import com.example.domain.model.LanguageDirection
import com.example.ui.components.AlMakhzanjiBottomBar
import com.example.ui.components.AppUpdateDialogs
import com.example.ui.components.BottomNavTab
import com.example.ui.components.FirstLaunchOfflinePackDialog
import kotlinx.coroutines.launch
import com.example.ui.navigation.AdminPanelRoute
import com.example.ui.navigation.ColorsRoute
import com.example.ui.navigation.DiscoverRoute
import com.example.ui.navigation.ExamInfoRoute
import com.example.ui.navigation.FavoritesRoute
import com.example.ui.navigation.FileTranslationRoute
import com.example.ui.navigation.GrammarHomeRoute
import com.example.ui.navigation.GrammarLessonRoute
import com.example.ui.navigation.GrammarQuestionsRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.LanguagesRoute
import com.example.ui.navigation.MoreRoute
import com.example.ui.navigation.PrivacyPolicyRoute
import com.example.ui.navigation.QuickTranslateRoute
import com.example.ui.navigation.SentenceLookupRoute
import com.example.ui.navigation.SourcesCreditsRoute
import com.example.ui.navigation.ToeflIeltsRoute
import com.example.ui.navigation.TranslationRoute
import com.example.ui.navigation.WordDetailRoute
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.ColorsScreen
import com.example.ui.screens.CrashReportScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.ExamInfoScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.FileTranslationScreen
import com.example.ui.screens.GrammarHomeScreen
import com.example.ui.screens.GrammarLessonScreen
import com.example.ui.screens.GrammarQuestionsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguagesScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.screens.QuickTranslateScreen
import com.example.ui.screens.SentenceLookupScreen
import com.example.ui.screens.SourcesCreditsScreen
import com.example.ui.screens.ToeflIeltsScreen
import com.example.ui.screens.TranslationScreen
import com.example.ui.screens.WordDetailScreen
import com.example.ui.theme.AlMakhzanjiTheme
import com.example.ui.theme.AppMotion
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AccountViewModel
import com.example.ui.viewmodel.AdminPanelViewModel
import com.example.ui.viewmodel.FavoritesViewModel
import com.example.ui.viewmodel.FileTranslationViewModel
import com.example.ui.viewmodel.GrammarHomeViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.LanguagesViewModel
import com.example.ui.viewmodel.MoreViewModel
import com.example.ui.viewmodel.QuickTranslateViewModel
import com.example.ui.viewmodel.SentenceLookupViewModel
import com.example.ui.viewmodel.ToeflIeltsViewModel
import com.example.ui.viewmodel.TranslationViewModel
import com.example.ui.viewmodel.WordDetailViewModel

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        appContainer = (application as AlMakhzanjiApplication).appContainer
        enableEdgeToEdge()

        setContent {
            val themeMode by appContainer.themePreferences.themeMode.collectAsStateWithLifecycle()
            val colorCustomState by appContainer.colorPreferences.state.collectAsStateWithLifecycle()
            val appLanguage by appContainer.userSettingsPreferences.appLanguage.collectAsStateWithLifecycle()
            val highContrast by appContainer.userSettingsPreferences.highContrast.collectAsStateWithLifecycle()
            val isDark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            AlMakhzanjiTheme(
                themeMode = themeMode,
                highContrast = highContrast,
                customOverrides = colorCustomState.activeOverrides
            ) {
                CompositionLocalProvider(
                    LocalAppLanguage provides appLanguage
                ) {
                    var showWelcomeSplash by rememberSaveable { mutableStateOf(true) }
                    val animationsEnabled = com.example.ui.theme.rememberAnimationsEnabled()
                    LaunchedEffect(animationsEnabled) {
                        if (showWelcomeSplash) {
                            delay(if (animationsEnabled) com.example.ui.theme.AppMotion.SPLASH_HOLD_MS else 600L)
                            showWelcomeSplash = false
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        var pendingCrashReport by remember {
                            mutableStateOf(CrashReporter.readLastCrash(this@MainActivity))
                        }
                        val reportText = pendingCrashReport
                        val accountSession by appContainer.accountRepository.session.collectAsStateWithLifecycle()
                        if (reportText != null) {
                            CrashReportScreen(
                                crashTrace = reportText,
                                onContinueToApp = {
                                    CrashReporter.clearLastCrash(this@MainActivity)
                                    pendingCrashReport = null
                                }
                            )
                        } else if (accountSession == null) {
                            AccountGateHost(appContainer = appContainer)
                        } else {
                            AlMakhzanjiApp(appContainer = appContainer)
                        }

                        AnimatedVisibility(
                            visible = showWelcomeSplash,
                            enter = if (animationsEnabled) fadeIn(tween(240)) else EnterTransition.None,
                            exit = if (animationsEnabled) fadeOut(tween(260)) else ExitTransition.None
                        ) {
                            WelcomeSplashOverlay(
                                onDismiss = { showWelcomeSplash = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WelcomeSplashOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = com.example.ui.theme.LocalSemanticColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("welcome_splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.al_makhzanji_icon_1795465573196),
                contentDescription = stringResource(id = R.string.app_name),
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "AlMakhzanji Dictionary",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.onBackground,
                textAlign = TextAlign.Center
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = "مَرْحَبًا بِكَ فِي مُعْجَمِ المَخْزَنْجِيّ",
                    style = com.example.ui.theme.ArabicSectionTitleStyle,
                    color = semantic.arabicText,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = "Tap anywhere to continue",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AccountGateHost(appContainer: AppContainer) {
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    val accountViewModel: AccountViewModel = viewModel(
        factory = AccountViewModel.Factory(appContainer.accountRepository)
    )
    if (showPrivacyPolicy) {
        BackHandler { showPrivacyPolicy = false }
        PrivacyPolicyScreen(
            onBack = { showPrivacyPolicy = false }
        )
    } else {
        AccountScreen(
            viewModel = accountViewModel,
            onOpenPrivacyPolicy = { showPrivacyPolicy = true }
        )
    }
}

@Composable
private fun AlMakhzanjiApp(appContainer: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val animationsEnabled = com.example.ui.theme.rememberAnimationsEnabled()

    val updateManager = appContainer.appUpdateManager
    val updateUiState by updateManager.uiState.collectAsStateWithLifecycle()
    val offlinePackState by appContainer.offlinePackManager.state.collectAsStateWithLifecycle()
    val firstLaunchHandled by appContainer.firstLaunchDataStore.firstLaunchHandled
        .collectAsStateWithLifecycle(initialValue = null)
    val coroutineScope = rememberCoroutineScope()

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        updateManager.onHostResumed()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateManager.onHostResumed()
                appContainer.audioPlayerManager.refreshTtsVoiceAvailability()
                coroutineScope.launch {
                    appContainer.accountRepository.validateSessionInBackground(force = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val currentBottomTab = when {
        currentDestination?.hasRoute<HomeRoute>() == true -> BottomNavTab.HOME
        currentDestination?.hasRoute<DiscoverRoute>() == true -> BottomNavTab.DISCOVER
        currentDestination?.hasRoute<FileTranslationRoute>() == true -> BottomNavTab.FILES
        currentDestination?.hasRoute<FavoritesRoute>() == true -> BottomNavTab.FAVORITES
        currentDestination?.hasRoute<MoreRoute>() == true -> BottomNavTab.MORE
        else -> null
    }

    // Deferred heavy warmups, session check & single automatic update check per launch
    LaunchedEffect(Unit) {
        appContainer.translationManager.ensureLanguagesLoaded()
        appContainer.offlinePackManager.ensureInitialized()
        appContainer.audioPlayerManager.prepareTtsCheckIfNeeded()
        updateManager.checkForUpdate(force = false)
        appContainer.accountRepository.validateSessionInBackground(force = true)
    }

    var triggeredOutdatedPackUpdate by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(offlinePackState) {
        val ready = offlinePackState as? OfflinePackState.Ready
        if (ready?.isInstalled == true && firstLaunchHandled == false) {
            appContainer.firstLaunchDataStore.markFirstLaunchHandled()
        }
        if (ready?.isInstalled == true && ready.isOutdated && !triggeredOutdatedPackUpdate) {
            if (appContainer.networkMonitor.isOnline()) {
                triggeredOutdatedPackUpdate = true
                appContainer.offlinePackManager.startDownload()
            }
        }
    }

    LaunchedEffect(updateUiState) {
        val msg = (updateUiState as? UpdateUiState.Message)?.text
        if (!msg.isNullOrBlank() && currentBottomTab != BottomNavTab.MORE) {
            snackbarHostState.showSnackbar(msg)
            updateManager.dismissDialog()
        }
    }

    LaunchedEffect(Unit) {
        appContainer.audioPlayerManager.audioMessage.collect { msg ->
            if (msg.isNotBlank()) {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (currentBottomTab != null) {
                AlMakhzanjiBottomBar(
                    currentTab = currentBottomTab,
                    onSelectTab = { tab ->
                        val targetRoute: Any = when (tab) {
                            BottomNavTab.HOME -> HomeRoute
                            BottomNavTab.DISCOVER -> DiscoverRoute
                            BottomNavTab.FILES -> FileTranslationRoute
                            BottomNavTab.FAVORITES -> FavoritesRoute
                            BottomNavTab.MORE -> MoreRoute
                        }
                        navController.navigate(targetRoute) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            enterTransition = {
                if (animationsEnabled) {
                    slideInHorizontally(
                        animationSpec = tween(AppMotion.EXPAND_DURATION_MS, easing = FastOutSlowInEasing),
                        initialOffsetX = { it / 6 }
                    ) + fadeIn(tween(AppMotion.EXPAND_DURATION_MS))
                } else {
                    EnterTransition.None
                }
            },
            exitTransition = {
                if (animationsEnabled) {
                    fadeOut(tween(180))
                } else {
                    ExitTransition.None
                }
            },
            popEnterTransition = {
                if (animationsEnabled) {
                    fadeIn(tween(180))
                } else {
                    EnterTransition.None
                }
            },
            popExitTransition = {
                if (animationsEnabled) {
                    slideOutHorizontally(
                        animationSpec = tween(AppMotion.EXPAND_DURATION_MS, easing = FastOutSlowInEasing),
                        targetOffsetX = { it / 6 }
                    ) + fadeOut(tween(AppMotion.EXPAND_DURATION_MS))
                } else {
                    ExitTransition.None
                }
            },
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            composable<HomeRoute> {
                val homeViewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.Factory(
                        repository = appContainer.repository,
                        offlinePackManager = appContainer.offlinePackManager,
                        settingsPreferences = appContainer.userSettingsPreferences
                    )
                )
                HomeScreen(
                    viewModel = homeViewModel,
                    onOpenQuickTranslate = { query, isArabic ->
                        navController.navigate(
                            QuickTranslateRoute(
                                initialQuery = query,
                                isArabicSource = isArabic
                            )
                        )
                    },
                    onOpenTranslation = {
                        navController.navigate(TranslationRoute)
                    },
                    onOpenFileTranslation = {
                        navController.navigate(FileTranslationRoute)
                    },
                    onOpenLanguages = {
                        navController.navigate(LanguagesRoute)
                    },
                    onOpenGrammar = {
                        navController.navigate(GrammarHomeRoute)
                    },
                    onOpenWord = { word ->
                        navController.navigate(WordDetailRoute(query = word))
                    }
                )
            }

            composable<DiscoverRoute> {
                DiscoverScreen(
                    onOpenWord = { word ->
                        navController.navigate(WordDetailRoute(query = word))
                    }
                )
            }

            composable<FileTranslationRoute> {
                val fileTranslationViewModel: FileTranslationViewModel = viewModel(
                    factory = FileTranslationViewModel.Factory(
                        translationManager = appContainer.translationManager,
                        fileTranslationManager = appContainer.fileTranslationManager
                    )
                )
                FileTranslationScreen(
                    viewModel = fileTranslationViewModel,
                    audioManager = appContainer.audioPlayerManager,
                    onOpenLanguages = { navController.navigate(LanguagesRoute) }
                )
            }

            composable<FavoritesRoute> {
                val favoritesViewModel: FavoritesViewModel = viewModel(
                    factory = FavoritesViewModel.Factory(appContainer.repository)
                )
                FavoritesScreen(
                    viewModel = favoritesViewModel,
                    onOpenWord = { word ->
                        navController.navigate(WordDetailRoute(query = word))
                    }
                )
            }

            composable<MoreRoute> {
                val moreViewModel: MoreViewModel = viewModel(
                    factory = MoreViewModel.Factory(
                        repository = appContainer.repository,
                        updateManager = appContainer.appUpdateManager,
                        offlinePackManager = appContainer.offlinePackManager,
                        offlineVoicePackManager = appContainer.offlineVoicePackManager,
                        themePreferences = appContainer.themePreferences,
                        settingsPreferences = appContainer.userSettingsPreferences,
                        audioPlayerManager = appContainer.audioPlayerManager,
                        accountRepository = appContainer.accountRepository
                    )
                )
                MoreScreen(
                    viewModel = moreViewModel,
                    onOpenLanguages = { navController.navigate(LanguagesRoute) },
                    onOpenTranslation = { navController.navigate(TranslationRoute) },
                    onOpenFileTranslation = { navController.navigate(FileTranslationRoute) },
                    onOpenToeflIelts = { navController.navigate(ToeflIeltsRoute) },
                    onOpenSourcesCredits = { navController.navigate(SourcesCreditsRoute) },
                    onOpenPrivacyPolicy = { navController.navigate(PrivacyPolicyRoute) },
                    onOpenWord = { word ->
                        navController.navigate(WordDetailRoute(query = word))
                    },
                    onOpenAdminPanel = { navController.navigate(AdminPanelRoute) },
                    onOpenColors = { navController.navigate(ColorsRoute) }
                )
            }

            composable<ColorsRoute> {
                val themeMode by appContainer.themePreferences.themeMode.collectAsStateWithLifecycle()
                val highContrast by appContainer.userSettingsPreferences.highContrast.collectAsStateWithLifecycle()
                ColorsScreen(
                    colorPreferences = appContainer.colorPreferences,
                    themeMode = themeMode,
                    highContrast = highContrast,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<AdminPanelRoute>(
                enterTransition = {
                    if (animationsEnabled) {
                        slideInHorizontally(
                            animationSpec = tween(AppMotion.EXPAND_DURATION_MS, easing = FastOutSlowInEasing),
                            initialOffsetX = { it / 4 }
                        ) + fadeIn(tween(AppMotion.EXPAND_DURATION_MS))
                    } else {
                        EnterTransition.None
                    }
                },
                exitTransition = {
                    if (animationsEnabled) {
                        fadeOut(tween(AppMotion.EXPAND_DURATION_MS))
                    } else {
                        ExitTransition.None
                    }
                },
                popEnterTransition = {
                    if (animationsEnabled) {
                        fadeIn(tween(AppMotion.EXPAND_DURATION_MS))
                    } else {
                        EnterTransition.None
                    }
                },
                popExitTransition = {
                    if (animationsEnabled) {
                        slideOutHorizontally(
                            animationSpec = tween(AppMotion.EXPAND_DURATION_MS, easing = FastOutSlowInEasing),
                            targetOffsetX = { it / 4 }
                        ) + fadeOut(tween(AppMotion.EXPAND_DURATION_MS))
                    } else {
                        ExitTransition.None
                    }
                }
            ) {
                val adminPanelViewModel: AdminPanelViewModel = viewModel(
                    factory = AdminPanelViewModel.Factory(appContainer.accountRepository)
                )
                AdminPanelScreen(
                    viewModel = adminPanelViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<QuickTranslateRoute> { entry ->
                val args = entry.toRoute<QuickTranslateRoute>()
                val direction = if (args.isArabicSource) {
                    LanguageDirection.AR_TO_EN
                } else {
                    LanguageDirection.EN_TO_AR
                }
                val qtViewModel: QuickTranslateViewModel = viewModel(
                    factory = QuickTranslateViewModel.Factory(
                        repository = appContainer.repository,
                        initialQuery = args.initialQuery,
                        initialDirection = direction,
                        offlinePackManager = appContainer.offlinePackManager,
                        settingsPreferences = appContainer.userSettingsPreferences
                    )
                )
                QuickTranslateScreen(
                    viewModel = qtViewModel,
                    audioManager = appContainer.audioPlayerManager,
                    onBack = { navController.popBackStack() },
                    onOpenWord = { word ->
                        navController.navigate(WordDetailRoute(query = word))
                    },
                    onOpenSentence = { sentence ->
                        navController.navigate(SentenceLookupRoute(query = sentence))
                    },
                    offlinePackState = offlinePackState
                )
            }

            composable<TranslationRoute> {
                val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
                val translationViewModel: TranslationViewModel = viewModel(
                    factory = TranslationViewModel.Factory(
                        translationManager = appContainer.translationManager,
                        apiKeyStore = com.example.core.SecureApiKeyStore(appCtx),
                        fileTranslationManager = appContainer.fileTranslationManager,
                        appContext = appCtx
                    )
                )
                TranslationScreen(
                    viewModel = translationViewModel,
                    audioManager = appContainer.audioPlayerManager,
                    onBack = { navController.popBackStack() },
                    onOpenLanguages = { navController.navigate(LanguagesRoute) }
                )
            }

            composable<LanguagesRoute> {
                val languagesViewModel: LanguagesViewModel = viewModel(
                    factory = LanguagesViewModel.Factory(appContainer.translationManager)
                )
                LanguagesScreen(
                    viewModel = languagesViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<SourcesCreditsRoute> {
                SourcesCreditsScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable<PrivacyPolicyRoute> {
                PrivacyPolicyScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable<ToeflIeltsRoute> {
                val toeflIeltsViewModel: ToeflIeltsViewModel = viewModel(
                    factory = ToeflIeltsViewModel.Factory(appContainer.repository)
                )
                ToeflIeltsScreen(
                    viewModel = toeflIeltsViewModel,
                    audioManager = appContainer.audioPlayerManager,
                    onBack = { navController.popBackStack() },
                    onOpenExamInfo = { examId ->
                        navController.navigate(ExamInfoRoute(examId = examId))
                    },
                    onOpenWord = { word ->
                        navController.navigate(WordDetailRoute(query = word))
                    }
                )
            }

            composable<ExamInfoRoute> { entry ->
                val args = entry.toRoute<ExamInfoRoute>()
                ExamInfoScreen(
                    examId = args.examId,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<WordDetailRoute> { entry ->
                val args = entry.toRoute<WordDetailRoute>()
                val wordViewModel: WordDetailViewModel = viewModel(
                    key = "word_${args.query}_${args.fallbackBaseWord.orEmpty()}_${args.preferredSense.orEmpty()}",
                    factory = WordDetailViewModel.Factory(
                        repository = appContainer.repository,
                        translationManager = appContainer.translationManager,
                        settingsPreferences = appContainer.userSettingsPreferences,
                        initialQuery = args.query,
                        fallbackBaseWord = args.fallbackBaseWord,
                        initialHighlightChip = args.highlightChip,
                        initialPreferredSense = args.preferredSense,
                        offlinePackManager = appContainer.offlinePackManager
                    )
                )
                WordDetailScreen(
                    viewModel = wordViewModel,
                    audioManager = appContainer.audioPlayerManager,
                    onBack = { navController.popBackStack() },
                    onOpenWord = { query, fallbackBase, highlightChip ->
                        navController.navigate(
                            WordDetailRoute(
                                query = query,
                                fallbackBaseWord = fallbackBase,
                                highlightChip = highlightChip
                            )
                        )
                    },
                    onOpenSentence = { sentence ->
                        navController.navigate(SentenceLookupRoute(query = sentence))
                    },
                    onOpenLanguages = { navController.navigate(LanguagesRoute) }
                )
            }

            composable<SentenceLookupRoute> { entry ->
                val args = entry.toRoute<SentenceLookupRoute>()
                val sentenceViewModel: SentenceLookupViewModel = viewModel(
                    key = "sentence_${args.query}",
                    factory = SentenceLookupViewModel.Factory(
                        repository = appContainer.repository,
                        translationManager = appContainer.translationManager,
                        settingsPreferences = appContainer.userSettingsPreferences,
                        initialQuery = args.query
                    )
                )
                SentenceLookupScreen(
                    viewModel = sentenceViewModel,
                    audioManager = appContainer.audioPlayerManager,
                    onBack = { navController.popBackStack() },
                    onOpenWord = { word, preferredSense ->
                        navController.navigate(
                            WordDetailRoute(
                                query = word,
                                preferredSense = preferredSense
                            )
                        )
                    },
                    onOpenDirectPhrase = { phrase ->
                        navController.navigate(WordDetailRoute(query = phrase)) {
                            popUpTo<SentenceLookupRoute> { inclusive = true }
                        }
                    },
                    onOpenLanguages = { navController.navigate(LanguagesRoute) }
                )
            }

            composable<GrammarHomeRoute> {
                val grammarViewModel: GrammarHomeViewModel = viewModel(
                    factory = GrammarHomeViewModel.Factory(appContainer.grammarRepository)
                )
                GrammarHomeScreen(
                    viewModel = grammarViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenLesson = { lessonId ->
                        navController.navigate(GrammarLessonRoute(lessonId = lessonId))
                    },
                    onOpenQuestions = { lessonId ->
                        navController.navigate(GrammarQuestionsRoute(lessonId = lessonId))
                    }
                )
            }

            composable<GrammarLessonRoute> { entry ->
                val args = entry.toRoute<GrammarLessonRoute>()
                val grammarRepo = appContainer.grammarRepository
                val isLoaded by grammarRepo.isLoaded.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    grammarRepo.ensureAssetsLoaded()
                }
                val lesson = remember(args.lessonId, isLoaded) {
                    grammarRepo.getLessonById(args.lessonId)
                }
                val questionCount = remember(args.lessonId, isLoaded) {
                    grammarRepo.getQuestionsForLesson(args.lessonId).size
                }
                if (lesson != null) {
                    GrammarLessonScreen(
                        lesson = lesson,
                        audioManager = appContainer.audioPlayerManager,
                        questionCount = questionCount,
                        onBack = { navController.popBackStack() },
                        onOpenQuestions = {
                            navController.navigate(GrammarQuestionsRoute(lessonId = args.lessonId))
                        },
                        onOpenWord = { word ->
                            navController.navigate(WordDetailRoute(query = word))
                        }
                    )
                }
            }

            composable<GrammarQuestionsRoute> { entry ->
                val args = entry.toRoute<GrammarQuestionsRoute>()
                val grammarRepo = appContainer.grammarRepository
                val isLoaded by grammarRepo.isLoaded.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    grammarRepo.ensureAssetsLoaded()
                }
                val lesson = remember(args.lessonId, isLoaded) {
                    grammarRepo.getLessonById(args.lessonId)
                }
                val questions = remember(args.lessonId, isLoaded) {
                    grammarRepo.getQuestionsForLesson(args.lessonId)
                }
                GrammarQuestionsScreen(
                    questions = questions,
                    lessonTitle = lesson?.titleEn ?: args.lessonId,
                    category = lesson?.category.orEmpty(),
                    audioManager = appContainer.audioPlayerManager,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }

    if (firstLaunchHandled == false) {
        FirstLaunchOfflinePackDialog(
            packState = offlinePackState,
            onDownloadClick = { appContainer.offlinePackManager.startDownload() },
            onPauseClick = { appContainer.offlinePackManager.pauseDownload() },
            onConfirmClose = {
                coroutineScope.launch {
                    appContainer.firstLaunchDataStore.markFirstLaunchHandled()
                }
            }
        )
    }

    AppUpdateDialogs(
        state = updateUiState,
        onAcceptUpdate = { updateManager.startUpdateDownload() },
        onInstallReady = { updateManager.installReadyUpdate() },
        onDismiss = { updateManager.dismissDialog() },
        onCancelDownload = { updateManager.cancelDownload() },
        onOpenInstallPermissionSettings = {
            runCatching {
                unknownSourcesLauncher.launch(updateManager.buildManageUnknownSourcesIntent())
            }
        }
    )
}
