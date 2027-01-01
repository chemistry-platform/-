package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Accent
import com.example.core.AppLanguage
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.CompoundWordEngine
import com.example.core.DomainCatalog
import com.example.core.LinguisticRanker
import com.example.core.LocalAppLanguage
import com.example.core.OfflinePackState
import com.example.core.PhoneticSimilarityEngine
import com.example.core.StaticLabels
import com.example.core.VerbPatternCatalog
import com.example.core.tr
import com.example.data.repository.WordLoadState
import com.example.domain.model.CompoundSummaryItem
import com.example.domain.model.LanguageDirection
import com.example.domain.model.SenseItem
import com.example.ui.components.AppIcons
import com.example.ui.components.ArabicTranslatedText
import com.example.ui.components.ChipWrapRow
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.CollapsibleChipsSection
import com.example.ui.components.CollapsibleSectionCard
import com.example.ui.components.ColloquialArabicSectionCard
import com.example.ui.components.CompoundCategorySection
import com.example.ui.components.CompoundWordHeaderCard
import com.example.ui.components.ConfusableCategorySection
import com.example.ui.components.ContextualExamplesPaginatedSection
import com.example.ui.components.DirectionToggleChip
import com.example.ui.components.DomainFilterBar
import com.example.ui.components.ExpressionsTableSection
import com.example.ui.components.FullWidthSeeMoreFooter
import com.example.ui.components.HeadwordCard
import com.example.ui.components.HighlightedEnglishText
import com.example.ui.components.InflectedFormHeaderCard
import com.example.ui.components.InformalSlangSectionCard
import com.example.ui.components.JumpLinkTarget
import com.example.ui.components.LiveSearchSuggestionRow
import com.example.ui.components.MissingArabicPackTopBanner
import com.example.ui.components.MissingArabicTtsVoiceBanner
import com.example.ui.components.MissingEnglishTtsVoiceBanner
import com.example.ui.components.NearbyWordsSectionCard
import com.example.ui.components.OfflineDictionaryPackBanner
import com.example.ui.components.PhrasalIdiomDetailCard
import com.example.ui.components.PhraseFallbackBottomSheet
import com.example.ui.components.PosBadgeWithArabic
import com.example.ui.components.PosGroupCard
import com.example.ui.components.RelatedTermsSectionCard
import com.example.ui.components.ReverseArabicGroupsCard
import com.example.ui.components.SentenceDualSpeakerButtons
import com.example.ui.components.SentenceSpeakerButton
import com.example.ui.components.UsefulPhrasesSectionCard
import com.example.ui.components.VerbFormsSection
import com.example.ui.components.WORD_DETAIL_INITIAL_VISIBLE
import com.example.ui.components.WordPageJumpLinksBar
import com.example.ui.components.clickableOrDoubleTap
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.SectionKind
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.sectionTypographyFor
import com.example.ui.theme.staggeredFadeSlideIn
import com.example.ui.viewmodel.SearchScreenMode
import com.example.ui.viewmodel.UsageFilterOption
import com.example.ui.viewmodel.WordDetailViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WordDetailScreen(
    viewModel: WordDetailViewModel,
    audioManager: AudioPlayerManager,
    onBack: () -> Unit,
    onOpenWord: (query: String, fallbackBase: String?, highlightChip: String?) -> Unit,
    onOpenSentence: (String) -> Unit,
    onOpenLanguages: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val currentQuery by viewModel.currentQuery.collectAsStateWithLifecycle()
    val inlineQuery by viewModel.inlineQuery.collectAsStateWithLifecycle()
    val isSearchingInline by viewModel.isSearchingInline.collectAsStateWithLifecycle()
    val searchMode by viewModel.searchMode.collectAsStateWithLifecycle()
    val inlineSuggestions by viewModel.inlineSuggestions.collectAsStateWithLifecycle()
    val hasMoreInlineSuggestions by viewModel.hasMoreInlineSuggestions.collectAsStateWithLifecycle()
    val isExpandedAllInline by viewModel.isExpandedAllInline.collectAsStateWithLifecycle()

    val direction by viewModel.direction.collectAsStateWithLifecycle()
    val usageFilter by viewModel.usageFilter.collectAsStateWithLifecycle()
    val selectedDomain by viewModel.selectedDomain.collectAsStateWithLifecycle()
    val nearbyWords by viewModel.nearbyWords.collectAsStateWithLifecycle()
    val highlightedChip by viewModel.highlightedChip.collectAsStateWithLifecycle()
    val confusableDetails by viewModel.confusableDetails.collectAsStateWithLifecycle()
    val chipMeanings by viewModel.chipMeanings.collectAsStateWithLifecycle()
    val phrasalDetails by viewModel.phrasalDetails.collectAsStateWithLifecycle()
    val phraseSheet by viewModel.phraseSheet.collectAsStateWithLifecycle()
    val showArabicTranslations by viewModel.showArabicTranslations.collectAsStateWithLifecycle()
    val showVulgarMeanings by viewModel.showVulgarMeanings.collectAsStateWithLifecycle()
    val audioSpeed by viewModel.audioSpeed.collectAsStateWithLifecycle()
    val isDownloadingPack by viewModel.isDownloadingPack.collectAsStateWithLifecycle()
    val showCellularConfirm by viewModel.showCellularConfirm.collectAsStateWithLifecycle()
    val packDownloadMessage by viewModel.packDownloadMessage.collectAsStateWithLifecycle()
    val playingKey by audioManager.playingKey.collectAsStateWithLifecycle()
    val ttsMissingEnglishVoice by audioManager.ttsMissingEnglishVoice.collectAsStateWithLifecycle()
    val ttsMissingArabicVoice by audioManager.ttsMissingArabicVoice.collectAsStateWithLifecycle()
    val ttsMissingAccentLabel by audioManager.ttsMissingAccentLabel.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val offlinePackState = viewModel.offlinePackState?.collectAsStateWithLifecycle()?.value

    var showAwlDialog by remember { mutableStateOf(false) }
    var currentJumpTargets by remember { mutableStateOf<List<JumpLinkTarget>>(emptyList()) }
    val liveListState = rememberLazyListState()
    val resultListState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()
    val showBackToTop by remember {
        derivedStateOf { resultListState.firstVisibleItemIndex >= 2 }
    }
    val animationsEnabled = rememberAnimationsEnabled()

    val speakChip: (String) -> Unit = remember(audioManager) {
        { chipWord ->
            val key = "chip_${chipWord.hashCode()}"
            if (audioManager.playingKey.value == key) {
                audioManager.stopPlayback()
            } else if (ArabicTextUtils.containsArabicLetters(chipWord)) {
                audioManager.playSentenceAudio(chipWord, null, key)
            } else if (ArabicTextUtils.isMultiWordQuery(chipWord)) {
                audioManager.playSentenceAudio(chipWord, null, key, Accent.US)
            } else {
                audioManager.playHumanPronunciation(chipWord, Accent.US, null, key)
            }
        }
    }

    LaunchedEffect(Unit) {
        audioManager.prepareTtsCheckIfNeeded()
        launch {
            viewModel.openWordEvent.collect { target ->
                onOpenWord(target, null, null)
            }
        }
        launch {
            viewModel.openSentenceEvent.collect { targetSentence ->
                onOpenSentence(targetSentence)
            }
        }
    }

    LaunchedEffect(isSearchingInline) {
        if (isSearchingInline) {
            headerState.expand()
        }
    }

    val activeLoadedWord = (uiState as? WordLoadState.Success)?.entry?.word
    LaunchedEffect(activeLoadedWord) {
        if (activeLoadedWord != null) {
            resultListState.scrollToItem(0)
            headerState.expand()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                audioManager.refreshTtsVoiceAvailability()
                viewModel.refreshIfPackBecameAvailable()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val appLanguage = LocalAppLanguage.current
    val onToggleDirection: () -> Unit = remember(viewModel, focusRequester, keyboardController) {
        {
            viewModel.toggleDirectionManual()
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }
    val onToggleFavorite = remember(viewModel) { { viewModel.toggleFavorite() } }
    val onSelectUsageFilter = remember(viewModel) { { opt: UsageFilterOption -> viewModel.selectUsageFilter(opt) } }
    val searchPlaceholder = if (direction == LanguageDirection.AR_TO_EN) {
        tr(appLanguage, "Search Arabic → English...", "ابحث بالعربية ← الإنجليزية...")
    } else {
        tr(appLanguage, "Search English → Arabic...", "ابحث بالإنجليزية ← العربية...")
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        val pinJumpLinks = maxHeight >= 640.dp
        val searchHeader: @Composable () -> Unit = {
            // Sticky search bar (always visible on tall/tablet viewports) + pinned jump links
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.background,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("word_detail_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr(appLanguage, "Back", "رجوع"),
                            tint = colors.onBackground
                        )
                    }

                    OutlinedTextField(
                        value = inlineQuery,
                        onValueChange = { viewModel.onInlineQueryChanged(it) },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("word_detail_search_field"),
                        placeholder = {
                            Text(
                                text = searchPlaceholder,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        },
                        leadingIcon = {
                            IconButton(
                                onClick = {
                                    if (viewModel.inlineQuery.value.isNotBlank()) {
                                        keyboardController?.hide()
                                        viewModel.submitInlineDirectSearch()
                                    } else {
                                        runCatching { focusRequester.requestFocus() }
                                        keyboardController?.show()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("word_detail_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = colors.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        trailingIcon = {
                            if (inlineQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        viewModel.clearInlineSearch()
                                        runCatching { focusRequester.requestFocus() }
                                        keyboardController?.show()
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("word_detail_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = colors.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = adaptiveInputTextStyle(
                            text = inlineQuery,
                            color = colors.onSurface,
                            englishStyle = MaterialTheme.typography.bodyMedium,
                            arabicStyle = ArabicBodyStyle
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.secondary,
                            unfocusedBorderColor = semantic.divider,
                            cursorColor = colors.secondary
                        ),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Search,
                            hintLocales = androidx.compose.ui.text.intl.LocaleList(
                                androidx.compose.ui.text.intl.Locale(
                                    if (direction == LanguageDirection.AR_TO_EN) "ar" else "en"
                                )
                            )
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (viewModel.inlineQuery.value.isNotBlank()) {
                                    keyboardController?.hide()
                                    viewModel.submitInlineDirectSearch()
                                }
                            }
                        )
                    )

                    DirectionToggleChip(
                        direction = direction,
                        onToggle = onToggleDirection,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    }
                    if (pinJumpLinks && !isSearchingInline && searchMode != SearchScreenMode.TYPING && uiState is WordLoadState.Success && currentJumpTargets.isNotEmpty()) {
                        WordPageJumpLinksBar(
                            targets = currentJumpTargets,
                            onJump = { idx ->
                                coroutineScope.launch {
                                    resultListState.animateScrollToItem(idx)
                                }
                            }
                        )
                    } else {
                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                    }
                }
            }
        }
        val mainBody: @Composable (Modifier) -> Unit = { bodyModifier ->
            AnimatedContent(
                targetState = isSearchingInline || searchMode == SearchScreenMode.TYPING,
                transitionSpec = {
                    if (animationsEnabled) {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "word_detail_search_swap",
                modifier = bodyModifier
            ) { searchingInline ->
            if (searchingInline) {
                // Typing immediately hides old entry and shows ONLY live results
                val collapseLiveList: (() -> Unit)? = if (isExpandedAllInline) {
                    {
                        viewModel.collapseInlineSuggestions()
                        coroutineScope.launch { liveListState.animateScrollToItem(0) }
                    }
                } else {
                    null
                }
                val liveInteraction = remember { MutableInteractionSource() }
                LazyColumn(
                    state = liveListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (collapseLiveList != null) {
                                Modifier.combinedClickable(
                                    interactionSource = liveInteraction,
                                    indication = null,
                                    onClick = {},
                                    onDoubleClick = collapseLiveList
                                )
                            } else {
                                Modifier
                            }
                        )
                        .testTag("word_detail_live_search_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (inlineQuery.isNotBlank()) {
                        val trimmedInline = inlineQuery.trim()
                        if (ArabicTextUtils.isMultiWordQuery(trimmedInline) &&
                            !CompoundWordEngine.isKnownCompoundQuery(trimmedInline)
                        ) {
                            item(key = "word_direct_sentence_row") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable {
                                            keyboardController?.hide()
                                            onOpenSentence(inlineQuery.trim())
                                        },
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, semantic.divider)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val sentQueryText = if (appLanguage == AppLanguage.ARABIC) {
                                            "ترجمة الجملة: \"${inlineQuery.trim()}\""
                                        } else {
                                            "Translate sentence: \"${inlineQuery.trim()}\""
                                        }
                                        Text(
                                            text = sentQueryText,
                                            style = adaptiveTextStyle(
                                                text = inlineQuery,
                                                englishStyle = MaterialTheme.typography.labelLarge,
                                                arabicStyle = ArabicBodyStyle
                                            ),
                                            color = colors.secondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = tr(appLanguage, "Translate", "ترجم"),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            items = inlineSuggestions,
                            key = { idx, item -> "wd_sug_${idx}_${item.word}" }
                        ) { idx, item ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                LiveSearchSuggestionRow(
                                    suggestion = item,
                                    audioManager = audioManager,
                                    onOpenWord = { viewModel.openWordReady(item.word) },
                                    onDoubleTapCollapse = collapseLiveList
                                )
                                if (idx < inlineSuggestions.lastIndex) {
                                    HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                }
                            }
                        }

                        if (hasMoreInlineSuggestions || isExpandedAllInline) {
                            item(key = "word_detail_see_more_footer") {
                                Spacer(modifier = Modifier.height(6.dp))
                                FullWidthSeeMoreFooter(
                                    isExpanded = isExpandedAllInline,
                                    onClick = {
                                        if (isExpandedAllInline) {
                                            viewModel.collapseInlineSuggestions()
                                            coroutineScope.launch { liveListState.animateScrollToItem(0) }
                                        } else {
                                            viewModel.expandAllInlineSuggestions()
                                        }
                                    },
                                    testTag = "word_detail_live_see_more",
                                    onDoubleTapCollapse = collapseLiveList
                                )
                            }
                        }
                    }
                }
            } else {
                when (val state = uiState) {
                    is WordLoadState.Loading -> {
                        var showSpinner by remember(currentQuery) { mutableStateOf(false) }
                        var showSlowRetry by remember(currentQuery) { mutableStateOf(false) }
                        LaunchedEffect(currentQuery) {
                            showSpinner = false
                            showSlowRetry = false
                            kotlinx.coroutines.delay(250L)
                            showSpinner = true
                            kotlinx.coroutines.delay(5_750L)
                            showSlowRetry = true
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.background)
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (showSpinner) {
                                Column(
                                    modifier = Modifier.testTag("word_detail_loading_state"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.secondary,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = if (showSlowRetry) {
                                            tr(appLanguage, "Taking longer than usual", "يستغرق التحميل وقتًا أطول من المعتاد")
                                        } else {
                                            "Loading… / جاري التحميل…"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant
                                    )
                                    if (showSlowRetry) {
                                        Button(
                                            onClick = { viewModel.loadWord(currentQuery, forceRefresh = true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                            modifier = Modifier.testTag("word_detail_retry_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = tr(appLanguage, "Retry", "إعادة المحاولة"),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(tr(appLanguage, "Retry", "إعادة المحاولة"))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is WordLoadState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                                .testTag("word_detail_error_state"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (state.isOffline) {
                                Icon(
                                    imageVector = AppIcons.WifiOff,
                                    contentDescription = tr(appLanguage, "Offline", "غير متصل"),
                                    tint = colors.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onBackground
                            )
                            if (state.needsLanguagePack && !isOnline) {
                                MissingArabicPackTopBanner(
                                    isDownloading = isDownloadingPack,
                                    errorMessage = packDownloadMessage,
                                    onDownloadClick = { viewModel.requestDownloadArabicPack() },
                                    onOpenLanguages = onOpenLanguages
                                )
                            } else {
                                OfflineDictionaryPackBanner(
                                    isOnline = isOnline,
                                    packState = offlinePackState,
                                    onDownloadClick = { viewModel.requestOfflinePackDownload() }
                                )
                                Button(
                                    onClick = { viewModel.loadWord(currentQuery, forceRefresh = true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = tr(appLanguage, "Retry", "إعادة المحاولة"),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr(appLanguage, "Retry", "إعادة المحاولة"), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    is WordLoadState.Success -> {
                        val entry = state.entry
                        val expandedPosGroups = remember(entry.word) { mutableStateMapOf<String, Boolean>() }

                        // Section card expand/collapse
                        var verbFormsExpanded by remember(entry.word) { mutableStateOf(true) }
                        var verbPatternsExpanded by remember(entry.word) { mutableStateOf(true) }
                        var colloquialExpanded by remember(entry.word) { mutableStateOf(true) }
                        var slangExpanded by remember(entry.word) { mutableStateOf(true) }
                        var synonymsExpanded by remember(entry.word) { mutableStateOf(true) }
                        var antonymsExpanded by remember(entry.word) { mutableStateOf(false) }
                        var collocationsExpanded by remember(entry.word) { mutableStateOf(false) }
                        var phrasalVerbsExpanded by remember(entry.word) { mutableStateOf(true) }
                        var idiomsExpanded by remember(entry.word) { mutableStateOf(true) }
                        var usefulPhrasesExpanded by remember(entry.word) { mutableStateOf(true) }
                        var bothConfusableExpanded by remember(entry.word) { mutableStateOf(false) }
                        var homophonesExpanded by remember(entry.word) { mutableStateOf(false) }
                        var lookAlikeExpanded by remember(entry.word) { mutableStateOf(false) }
                        var soundAlikeExpanded by remember(entry.word) { mutableStateOf(false) }
                        var compoundsExpanded by remember(entry.word) { mutableStateOf(false) }
                        var compoundAdjExpanded by remember(entry.word) { mutableStateOf(true) }
                        var compoundNounExpanded by remember(entry.word) { mutableStateOf(true) }
                        var compoundVerbExpanded by remember(entry.word) { mutableStateOf(true) }
                        var phrasesExpanded by remember(entry.word, highlightedChip) {
                            mutableStateOf(!highlightedChip.isNullOrBlank())
                        }
                        var familyExpanded by remember(entry.word) { mutableStateOf(false) }
                        var generalSpecExpanded by remember(entry.word) { mutableStateOf(false) }
                        var relatedExpanded by remember(entry.word) { mutableStateOf(false) }
                        var expressionsExpanded by remember(entry.word) { mutableStateOf(true) }
                        var nearbyExpanded by remember(entry.word) { mutableStateOf(true) }
                        var tatoebaExpanded by remember(entry.word) { mutableStateOf(true) }

                        // Per-section >10 "See more / See less" state
                        var colloquialShowAll by remember(entry.word) { mutableStateOf(false) }
                        var slangShowAll by remember(entry.word) { mutableStateOf(false) }
                        var synonymsShowAll by remember(entry.word) { mutableStateOf(false) }
                        var antonymsShowAll by remember(entry.word) { mutableStateOf(false) }
                        var collocationsShowAll by remember(entry.word) { mutableStateOf(false) }
                        var phrasalVerbsShowAll by remember(entry.word) { mutableStateOf(false) }
                        var idiomsShowAll by remember(entry.word) { mutableStateOf(false) }
                        var usefulPhrasesShowAll by remember(entry.word) { mutableStateOf(false) }
                        var homophonesShowAll by remember(entry.word) { mutableStateOf(false) }
                        var lookAlikeShowAll by remember(entry.word) { mutableStateOf(false) }
                        var soundAlikeShowAll by remember(entry.word) { mutableStateOf(false) }
                        var compoundsShowAll by remember(entry.word) { mutableStateOf(false) }
                        var compoundAdjShowAll by remember(entry.word) { mutableStateOf(false) }
                        var compoundNounShowAll by remember(entry.word) { mutableStateOf(false) }
                        var compoundVerbShowAll by remember(entry.word) { mutableStateOf(false) }
                        var phrasesShowAll by remember(entry.word) { mutableStateOf(false) }
                        var familyShowAll by remember(entry.word) { mutableStateOf(false) }
                        var generalSpecShowAll by remember(entry.word) { mutableStateOf(false) }
                        var relatedShowAll by remember(entry.word) { mutableStateOf(false) }
                        var tatoebaShowAll by remember(entry.word) { mutableStateOf(false) }

                        var bothConfusableShowAll by remember(entry.word) { mutableStateOf(false) }
                        val attestedVerbPatterns = remember(entry.word, entry.posGroups) {
                            if (!entry.isArabicWord && entry.posGroups.any { it.partOfSpeech.equals("verb", ignoreCase = true) }) {
                                VerbPatternCatalog.lookup(entry.word)
                            } else {
                                emptyList()
                            }
                        }
                        val bothSoundAndSpellCandidates = remember(entry.confusableCandidates) {
                            entry.confusableCandidates.filter {
                                PhoneticSimilarityEngine.classifyLabels(it.labels) == PhoneticSimilarityEngine.MatchKind.BOTH
                            }
                        }
                        val homophoneCandidates = remember(entry.confusableCandidates) {
                            entry.confusableCandidates.filter {
                                "نفس النطق" in it.labels &&
                                    PhoneticSimilarityEngine.classifyLabels(it.labels) != PhoneticSimilarityEngine.MatchKind.BOTH
                            }
                        }
                        val lookAlikeCandidates = remember(entry.confusableCandidates) {
                            entry.confusableCandidates.filter {
                                "كتابة مشابهة" in it.labels &&
                                    PhoneticSimilarityEngine.classifyLabels(it.labels) != PhoneticSimilarityEngine.MatchKind.BOTH
                            }
                        }
                        val soundAlikeCandidates = remember(entry.confusableCandidates) {
                            entry.confusableCandidates.filter {
                                "نفس النطق" !in it.labels &&
                                    "كتابة مشابهة" !in it.labels &&
                                    PhoneticSimilarityEngine.classifyLabels(it.labels) != PhoneticSimilarityEngine.MatchKind.BOTH
                            }
                        }

                        val displayPhrasals = remember(phrasalDetails, entry.phrasalVerbsAndIdioms) {
                            if (phrasalDetails.isEmpty()) {
                                entry.phrasalVerbsAndIdioms
                            } else {
                                (phrasalDetails + entry.phrasalVerbsAndIdioms)
                                    .distinctBy { it.phrase.trim().lowercase(Locale.US) }
                            }
                        }
                        val phrasalVerbItems = remember(displayPhrasals) {
                            displayPhrasals
                                .filter { !it.isIdiom && it.category != "IDIOM" && it.category != "COMPOUND" }
                                .sortedByDescending { it.arabicVerified }
                        }
                        val idiomItems = remember(displayPhrasals) {
                            displayPhrasals
                                .filter { it.isIdiom || it.category == "IDIOM" }
                                .sortedByDescending { it.arabicVerified }
                        }
                        val compoundDetailItems = remember(displayPhrasals) {
                            displayPhrasals.filter { it.category == "COMPOUND" }
                        }
                        val remainingCompoundChips = remember(entry.compoundExpressions, compoundDetailItems) {
                            val detailedKeys = compoundDetailItems.map { it.phrase.trim().lowercase(Locale.US) }.toSet()
                            entry.compoundExpressions.filter { it.trim().lowercase(Locale.US) !in detailedKeys }
                        }

                        val compoundAdjItems = remember(entry.baseCompoundAdjectives, entry.compoundAdjectives) {
                            entry.baseCompoundAdjectives.ifEmpty {
                                entry.compoundAdjectives.map { CompoundSummaryItem(word = it, category = "compound adjective") }
                            }
                        }
                        val compoundNounItems = remember(entry.baseCompoundNouns, entry.compoundNouns) {
                            entry.baseCompoundNouns.ifEmpty {
                                entry.compoundNouns.map { CompoundSummaryItem(word = it, category = "compound noun") }
                            }
                        }
                        val compoundVerbItems = remember(entry.baseCompoundVerbs, entry.compoundVerbs) {
                            entry.baseCompoundVerbs.ifEmpty {
                                entry.compoundVerbs.map { CompoundSummaryItem(word = it, category = "compound verb") }
                            }
                        }

                        val hiddenVulgarCount by remember(entry, showVulgarMeanings) {
                            derivedStateOf {
                                if (showVulgarMeanings) 0
                                else entry.posGroups.sumOf { g -> g.senses.count { LinguisticRanker.isVulgarOrOffensive(it) } }
                            }
                        }

                        val visibleBasePosGroups by remember(entry, showVulgarMeanings) {
                            derivedStateOf {
                                if (showVulgarMeanings) {
                                    entry.posGroups
                                } else {
                                    entry.posGroups.mapNotNull { group ->
                                        val kept = group.senses.filterNot { LinguisticRanker.isVulgarOrOffensive(it) }
                                        if (kept.isEmpty()) null else group.copy(senses = kept)
                                    }
                                }
                            }
                        }

                        val hasAnyUsageLabels by remember(visibleBasePosGroups) {
                            derivedStateOf {
                                visibleBasePosGroups.any { g ->
                                    g.senses.any { it.usageLabels.isNotEmpty() || it.spellingVariantLabel != null }
                                }
                            }
                        }

                        val domainCounts by remember(entry, entry.expressions) {
                            derivedStateOf {
                                DomainCatalog.computeNonEmptyDomainCounts(entry, entry.expressions)
                            }
                        }

                        val filteredExpressions by remember(entry.expressions, selectedDomain) {
                            derivedStateOf {
                                if (selectedDomain == null) entry.expressions
                                else entry.expressions.filter { DomainCatalog.domainForExpression(it) == selectedDomain }
                            }
                        }

                        val filteredExamples by remember(entry.tatoebaSentences, selectedDomain) {
                            derivedStateOf {
                                if (selectedDomain == null) entry.tatoebaSentences
                                else entry.tatoebaSentences.filter { DomainCatalog.domainForExample(it) == selectedDomain }
                            }
                        }

                        val filteredPosGroups by remember(visibleBasePosGroups, usageFilter, selectedDomain) {
                            derivedStateOf {
                                visibleBasePosGroups.mapNotNull { group ->
                                    val kept = group.senses.filter { sense ->
                                        matchesUsageFilter(sense, usageFilter) &&
                                            (selectedDomain == null || selectedDomain in DomainCatalog.domainsForSense(sense))
                                    }
                                    if (kept.isEmpty()) null else group.copy(senses = kept)
                                }
                            }
                        }

                        val hasEnglishSentencesRequiringTts by remember(entry) {
                            derivedStateOf {
                                entry.posGroups.any { g ->
                                    g.senses.any { s ->
                                        s.examples.any { ex ->
                                            !ArabicTextUtils.containsArabicLetters(ex) &&
                                                s.exampleAudioUrls[ex].isNullOrBlank()
                                        }
                                    }
                                } || entry.tatoebaSentences.any { it.audioUrl.isNullOrBlank() }
                            }
                        }

                        val hasArabicContentRequiringTts by remember(entry) {
                            derivedStateOf {
                                entry.isArabicWord ||
                                    entry.machineTranslations.any { ArabicTextUtils.containsArabicLetters(it) } ||
                                    entry.tatoebaSentences.any { ArabicTextUtils.containsArabicLetters(it.arabic) } ||
                                    entry.posGroups.any { g -> g.senses.any { !it.definitionArabic.isNullOrBlank() } }
                            }
                        }

                        val showOfflinePackBanner = offlinePackState is OfflinePackState.Downloading ||
                            (!isOnline && ((offlinePackState is OfflinePackState.Ready && !offlinePackState.isInstalled) ||
                                (offlinePackState is OfflinePackState.Paused) ||
                                (offlinePackState is OfflinePackState.Error && !offlinePackState.isInstalled)))
                        val showMissingArBanner = entry.missingTranslationPack && !isOnline
                        val showMissingTtsBanner = ttsMissingEnglishVoice && hasEnglishSentencesRequiringTts
                        val showMissingArTtsBanner = ttsMissingArabicVoice && hasArabicContentRequiringTts
                        val showReverseGroups = entry.isArabicWord && entry.reverseArabicGroups.isNotEmpty()
                        val showDomainFilter = domainCounts.isNotEmpty()
                        val showEmptyFilterNotice = filteredPosGroups.isEmpty() && (usageFilter != UsageFilterOption.ALL || selectedDomain != null)
                        val showNearbyWords = nearbyWords.isNotEmpty()

                        val showInlineJumpLinks = !pinJumpLinks && (
                            filteredPosGroups.isNotEmpty() ||
                                filteredExpressions.isNotEmpty() ||
                                entry.wordFamily.isNotEmpty() ||
                                entry.relatedTerms.isNotEmpty() ||
                                entry.relatedWords.isNotEmpty() ||
                                entry.synonyms.isNotEmpty() ||
                                showNearbyWords ||
                                filteredExamples.isNotEmpty()
                            )

                        // Precompute LazyColumn item indices so jump links & double-tap collapse scroll cleanly
                        var curIdx = 0
                        if (showInlineJumpLinks) curIdx++
                        if (showOfflinePackBanner) curIdx++
                        if (showMissingArBanner) curIdx++
                        if (showMissingTtsBanner) curIdx++
                        if (showMissingArTtsBanner) curIdx++
                        if (entry.inflectedFormHeader != null) curIdx++
                        curIdx++ // headword
                        if (entry.compoundInfo != null) curIdx++
                        val reverseGroupsIdx = if (showReverseGroups) curIdx++ else -1
                        if (showDomainFilter) curIdx++
                        if (hasAnyUsageLabels) curIdx++
                        if (hiddenVulgarCount > 0) curIdx++
                        if (showEmptyFilterNotice) curIdx++
                        val showVerbForms = entry.verbForms.isNotEmpty()
                        val verbFormsIdx = if (showVerbForms) curIdx++ else -1
                        val showVerbPatterns = attestedVerbPatterns.isNotEmpty()
                        val verbPatternsIdx = if (showVerbPatterns) curIdx++ else -1
                        val posStartIdx = curIdx
                        curIdx += filteredPosGroups.size
                        val expressionsTableIdx = if (filteredExpressions.isNotEmpty()) curIdx++ else -1
                        val colloquialIdx = if (entry.colloquialArabic.isNotEmpty()) curIdx++ else -1
                        val slangIdx = if (entry.informalSlang.isNotEmpty()) curIdx++ else -1
                        val synonymsIdx = if (entry.synonyms.isNotEmpty()) curIdx++ else -1
                        val antonymsIdx = if (entry.antonyms.isNotEmpty()) curIdx++ else -1
                        val phrasalsIdx = if (phrasalVerbItems.isNotEmpty()) curIdx++ else -1
                        val idiomsIdx = if (idiomItems.isNotEmpty()) curIdx++ else -1
                        val usefulPhrasesIdx = if (entry.usefulPhrases.isNotEmpty()) curIdx++ else -1
                        val collocationsIdx = if (entry.collocations.isNotEmpty()) curIdx++ else -1
                        val bothConfusableIdx = if (bothSoundAndSpellCandidates.isNotEmpty()) curIdx++ else -1
                        val homophonesIdx = if (homophoneCandidates.isNotEmpty()) curIdx++ else -1
                        val lookAlikeIdx = if (lookAlikeCandidates.isNotEmpty()) curIdx++ else -1
                        val soundAlikeIdx = if (soundAlikeCandidates.isNotEmpty()) curIdx++ else -1
                        val compoundsIdx = if (compoundDetailItems.isNotEmpty() || remainingCompoundChips.isNotEmpty()) curIdx++ else -1
                        val compoundAdjIdx = if (compoundAdjItems.isNotEmpty()) curIdx++ else -1
                        val compoundNounIdx = if (compoundNounItems.isNotEmpty()) curIdx++ else -1
                        val compoundVerbIdx = if (compoundVerbItems.isNotEmpty()) curIdx++ else -1
                        val phrasesIdx = if (entry.prepositionsAndPhrases.isNotEmpty()) curIdx++ else -1
                        val familyIdx = if (entry.wordFamily.isNotEmpty()) curIdx++ else -1
                        val genSpecIdx = if (entry.generalTerms.isNotEmpty() || entry.specificTerms.isNotEmpty()) curIdx++ else -1
                        val relatedIdx = if (entry.relatedTerms.isNotEmpty() || entry.relatedWords.isNotEmpty()) curIdx++ else -1
                        val nearbyIdx = if (showNearbyWords) curIdx++ else -1
                        val tatoebaIdx = if (filteredExamples.isNotEmpty()) curIdx else -1

                        val computedJumpTargets = buildList {
                            if (filteredPosGroups.isNotEmpty()) {
                                add(JumpLinkTarget("meanings", "Meanings", "المعاني", posStartIdx))
                            }
                            if (expressionsTableIdx >= 0) {
                                add(JumpLinkTarget("expressions", "Expressions", "التعبيرات", expressionsTableIdx))
                            }
                            val firstRelatedIdx = listOf(familyIdx, relatedIdx, synonymsIdx, nearbyIdx).firstOrNull { it >= 0 } ?: -1
                            if (firstRelatedIdx >= 0) {
                                add(JumpLinkTarget("related", "Related words", "كلمات ذات صلة", firstRelatedIdx))
                            }
                            if (tatoebaIdx >= 0) {
                                add(JumpLinkTarget("examples", "Examples", "الأمثلة", tatoebaIdx))
                            }
                        }
                        LaunchedEffect(computedJumpTargets) {
                            currentJumpTargets = computedJumpTargets
                        }

                        LazyColumn(
                            state = resultListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("word_detail_result_list"),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (showInlineJumpLinks) {
                                item(key = "inline_jump_links", contentType = "jump_links") {
                                    WordPageJumpLinksBar(
                                        targets = computedJumpTargets,
                                        onJump = { idx ->
                                            coroutineScope.launch {
                                                resultListState.animateScrollToItem(idx)
                                            }
                                        }
                                    )
                                }
                            }
                            if (showOfflinePackBanner) {
                                item(key = "offline_pack_banner", contentType = "banner") {
                                    OfflineDictionaryPackBanner(
                                        isOnline = isOnline,
                                        packState = offlinePackState,
                                        onDownloadClick = { viewModel.requestOfflinePackDownload() }
                                    )
                                }
                            }

                            if (showMissingArBanner) {
                                item(key = "missing_ar_pack_top", contentType = "banner") {
                                    MissingArabicPackTopBanner(
                                        isDownloading = isDownloadingPack,
                                        errorMessage = packDownloadMessage,
                                        onDownloadClick = { viewModel.requestDownloadArabicPack() },
                                        onOpenLanguages = onOpenLanguages
                                    )
                                }
                            }

                            if (showMissingTtsBanner) {
                                item(key = "missing_tts_voice", contentType = "banner") {
                                    MissingEnglishTtsVoiceBanner(
                                        missingAccentLabel = ttsMissingAccentLabel,
                                        onInstallVoiceClick = {
                                            runCatching {
                                                context.startActivity(audioManager.buildInstallTtsDataIntent())
                                            }
                                        }
                                    )
                                }
                            }

                            if (showMissingArTtsBanner) {
                                item(key = "missing_ar_tts_voice", contentType = "banner") {
                                    MissingArabicTtsVoiceBanner(
                                        onInstallVoiceClick = {
                                            runCatching {
                                                context.startActivity(audioManager.buildInstallTtsDataIntent())
                                            }
                                        }
                                    )
                                }
                            }

                            entry.inflectedFormHeader?.let { inflectedHeader ->
                                item(key = "inflected_header_${entry.word}", contentType = "inflected_header") {
                                    InflectedFormHeaderCard(
                                        header = inflectedHeader,
                                        onOpenBaseWord = { baseWord -> viewModel.openWordReady(baseWord) }
                                    )
                                }
                            }

                            item(key = "headword_${entry.word}", contentType = "headword") {
                                HeadwordCard(
                                    entry = entry,
                                    isFavorite = isFavorite,
                                    audioManager = audioManager,
                                    audioSpeed = audioSpeed,
                                    showArabicTranslations = showArabicTranslations,
                                    chipMeanings = chipMeanings,
                                    onSelectSpeed = { audioManager.setAudioSpeed(it) },
                                    onToggleFavorite = onToggleFavorite,
                                    onOpenAwlInfo = { showAwlDialog = true },
                                    onOpenWord = { w -> viewModel.openWordReady(w) },
                                    onSpeak = speakChip,
                                    onSelectVocalizedForm = { vocalized -> viewModel.loadWord(vocalized) }
                                )
                            }

                            entry.compoundInfo?.let { compInfo ->
                                item(key = "compound_header_${entry.word}", contentType = "compound_header") {
                                    CompoundWordHeaderCard(
                                        info = compInfo,
                                        audioManager = audioManager,
                                        showArabicTranslations = showArabicTranslations,
                                        playingKey = playingKey,
                                        onOpenWord = { w -> viewModel.openWordReady(w) },
                                        onStopAudio = { audioManager.stopPlayback() }
                                    )
                                }
                            }

                            if (showReverseGroups) {
                                item(key = "reverse_arabic_groups_${entry.word}", contentType = "reverse_arabic_groups") {
                                    ReverseArabicGroupsCard(
                                        groups = entry.reverseArabicGroups,
                                        audioManager = audioManager,
                                        onOpenEnglishWord = { engWord -> viewModel.openWordReady(engWord) },
                                        onScrollToSection = {
                                            coroutineScope.launch {
                                                resultListState.animateScrollToItem(reverseGroupsIdx)
                                            }
                                        }
                                    )
                                }
                            }

                            if (showDomainFilter) {
                                item(key = "domain_filter_row", contentType = "filter_row") {
                                    DomainFilterBar(
                                        domainCounts = domainCounts,
                                        selectedDomain = selectedDomain,
                                        onSelectDomain = { viewModel.selectDomain(it) }
                                    )
                                }
                            }

                            if (hasAnyUsageLabels) {
                                item(key = "usage_filter_row", contentType = "filter_row") {
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(
                                            items = UsageFilterOption.entries,
                                            key = { it.name },
                                            contentType = { "usage_filter_chip" }
                                        ) { option ->
                                            val selected = option == usageFilter
                                            FilterChip(
                                                selected = selected,
                                                onClick = { onSelectUsageFilter(option) },
                                                label = {
                                                    Text(
                                                        text = option.labelFor(appLanguage),
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = colors.primaryContainer,
                                                    selectedLabelColor = colors.primary
                                                ),
                                                modifier = Modifier.testTag("usage_filter_${option.name}")
                                            )
                                        }
                                    }
                                }
                            }

                            if (hiddenVulgarCount > 0) {
                                item(key = "vulgar_hidden_notice", contentType = "notice") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("vulgar_hidden_notice"),
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, semantic.divider)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    text = "Vulgar or offensive meanings ($hiddenVulgarCount) are hidden. Enable them in More → Audio & Translation.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant
                                                )
                                            }
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                Text(
                                                    text = "تم إخفاء المعاني البذيئة أو المسيئة ($hiddenVulgarCount). يمكنك إظهارها من المزيد ← الصوت والترجمة.",
                                                    style = ArabicSublineStyle,
                                                    color = colors.onSurfaceVariant,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (showEmptyFilterNotice) {
                                item(key = "empty_filter_notice", contentType = "notice") {
                                    val filterLabel = usageFilter.labelFor(appLanguage)
                                    Text(
                                        text = if (appLanguage == AppLanguage.ARABIC) {
                                            "لا توجد معانٍ تطابق \"$filterLabel\"."
                                        } else {
                                            "No meanings match \"$filterLabel\"."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }

                            if (showVerbForms) {
                                item(key = "sec_verb_forms", contentType = "verb_forms_section") {
                                    VerbFormsSection(
                                        verbForms = entry.verbForms,
                                        expanded = verbFormsExpanded,
                                        onToggle = { verbFormsExpanded = !verbFormsExpanded },
                                        showArabicTranslations = showArabicTranslations,
                                        playingKey = playingKey,
                                        onSpeak = { sentence, url, key, accentOverride ->
                                            audioManager.playSentenceAudio(sentence, url, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() },
                                        onOpenWord = { viewModel.openWordReady(it) },
                                        extraWordForms = entry.wordForms,
                                        posList = entry.posGroups.map { it.partOfSpeech },
                                        onDoubleCollapse = if (verbFormsExpanded) {
                                            {
                                                verbFormsExpanded = false
                                                val _scrollJob = coroutineScope.launch {
                                                    resultListState.animateScrollToItem(verbFormsIdx)
                                                }
                                            }
                                        } else null
                                    )
                                }
                            }

                            if (showVerbPatterns && verbPatternsIdx >= 0) {
                                item(key = "sec_verb_patterns", contentType = "verb_patterns_section") {
                                    VerbPatternsSection(
                                        verb = entry.word,
                                        patterns = attestedVerbPatterns,
                                        expanded = verbPatternsExpanded,
                                        onToggle = { verbPatternsExpanded = !verbPatternsExpanded },
                                        showArabic = showArabicTranslations
                                    )
                                }
                            }

                            filteredPosGroups.forEachIndexed { posOffset, group ->
                                val itemIndex = posStartIdx + posOffset
                                item(key = "pos_${group.partOfSpeech}", contentType = "pos_group") {
                                    PosGroupCard(
                                        word = entry.word,
                                        group = group,
                                        showAll = expandedPosGroups[group.partOfSpeech] == true,
                                        onToggleShowAll = {
                                            val cur = expandedPosGroups[group.partOfSpeech] == true
                                            expandedPosGroups[group.partOfSpeech] = !cur
                                            if (cur) {
                                                coroutineScope.launch { resultListState.animateScrollToItem(itemIndex) }
                                            }
                                        },
                                        onCollapseToTen = {
                                            expandedPosGroups[group.partOfSpeech] = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(itemIndex) }
                                        },
                                        showArabicTranslations = showArabicTranslations,
                                        playingKey = playingKey,
                                        chipMeanings = chipMeanings,
                                        onSpeakSentence = { sentence, url, key, accentOverride ->
                                            audioManager.playSentenceAudio(sentence, url, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() },
                                        onChipClick = { viewModel.onChipTapped(it) },
                                        onOpenWord = { viewModel.openWordReady(it) },
                                        onSpeakChip = speakChip
                                    )
                                }
                            }

                            // Two-column paginated Expressions & Collocations table
                            if (expressionsTableIdx >= 0) {
                                item(key = "sec_expressions_table", contentType = "expressions_table_section") {
                                    ExpressionsTableSection(
                                        headword = entry.word,
                                        isArabicHeadword = entry.isArabicWord,
                                        expressions = filteredExpressions,
                                        expanded = expressionsExpanded,
                                        onToggleExpanded = { expressionsExpanded = !expressionsExpanded },
                                        playingKey = playingKey,
                                        onSpeak = { text, key, accentOverride ->
                                            audioManager.playSentenceAudio(text, null, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() },
                                        onTapPhrase = { phrase -> viewModel.onChipTapped(phrase) }
                                    )
                                }
                            }

                            // 0a. Colloquial Egyptian & Arabic Dialects
                            if (colloquialIdx >= 0) {
                                item(key = "sec_colloquial_arabic", contentType = "colloquial_section") {
                                    val onCollapse = if (colloquialShowAll && entry.colloquialArabic.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            colloquialShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(colloquialIdx) }
                                            Unit
                                        }
                                    } else null
                                    ColloquialArabicSectionCard(
                                        variants = entry.colloquialArabic,
                                        expanded = colloquialExpanded,
                                        onToggle = { colloquialExpanded = !colloquialExpanded },
                                        showAll = colloquialShowAll,
                                        onToggleShowAll = {
                                            val next = !colloquialShowAll
                                            colloquialShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(colloquialIdx) }
                                        },
                                        showArabicTranslations = showArabicTranslations,
                                        playingKey = playingKey,
                                        onSpeak = { text, url, key, accentOverride ->
                                            if (playingKey == key) audioManager.stopPlayback()
                                            else audioManager.playSentenceAudio(text, url, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() },
                                        onOpenWord = { w -> viewModel.openWordReady(w) },
                                        onDoubleCollapse = onCollapse
                                    )
                                }
                            }

                            // 0b. Informal / Slang
                            if (slangIdx >= 0) {
                                item(key = "sec_informal_slang", contentType = "slang_section") {
                                    val onCollapse = if (slangShowAll && entry.informalSlang.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            slangShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(slangIdx) }
                                            Unit
                                        }
                                    } else null
                                    InformalSlangSectionCard(
                                        items = entry.informalSlang,
                                        expanded = slangExpanded,
                                        onToggle = { slangExpanded = !slangExpanded },
                                        showAll = slangShowAll,
                                        onToggleShowAll = {
                                            val next = !slangShowAll
                                            slangShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(slangIdx) }
                                        },
                                        showArabicTranslations = showArabicTranslations,
                                        playingKey = playingKey,
                                        onSpeak = { text, url, key, accentOverride ->
                                            if (playingKey == key) audioManager.stopPlayback()
                                            else audioManager.playSentenceAudio(text, url, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() },
                                        onOpenWord = { w -> viewModel.openWordReady(w) },
                                        onDoubleCollapse = onCollapse
                                    )
                                }
                            }

                            // 1. Synonyms
                            if (synonymsIdx >= 0) {
                                item(key = "sec_synonyms", contentType = "chips_section") {
                                    val onCollapse = if (synonymsShowAll && entry.synonyms.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            synonymsShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(synonymsIdx) }
                                            Unit
                                        }
                                    } else null
                                    CollapsibleChipsSection(
                                        title = "Synonyms",
                                        expanded = synonymsExpanded,
                                        onToggle = { synonymsExpanded = !synonymsExpanded },
                                        showAll = synonymsShowAll,
                                        onToggleShowAll = {
                                            val next = !synonymsShowAll
                                            synonymsShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(synonymsIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        items = entry.synonyms,
                                        chipMeanings = chipMeanings,
                                        onChipClick = { viewModel.onChipTapped(it) },
                                        onSpeak = speakChip
                                    )
                                }
                            }

                            // 2. Antonyms
                            if (antonymsIdx >= 0) {
                                item(key = "sec_antonyms", contentType = "chips_section") {
                                    val onCollapse = if (antonymsShowAll && entry.antonyms.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            antonymsShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(antonymsIdx) }
                                            Unit
                                        }
                                    } else null
                                    CollapsibleChipsSection(
                                        title = "Antonyms",
                                        expanded = antonymsExpanded,
                                        onToggle = { antonymsExpanded = !antonymsExpanded },
                                        showAll = antonymsShowAll,
                                        onToggleShowAll = {
                                            val next = !antonymsShowAll
                                            antonymsShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(antonymsIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        items = entry.antonyms,
                                        chipMeanings = chipMeanings,
                                        onChipClick = { viewModel.onChipTapped(it) },
                                        onSpeak = speakChip
                                    )
                                }
                            }

                            // 3. Phrasal Verbs
                            if (phrasalsIdx >= 0) {
                                item(key = "sec_phrasal_verbs", contentType = "phrasals_section") {
                                    val onCollapse = if (phrasalVerbsShowAll && phrasalVerbItems.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            phrasalVerbsShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(phrasalsIdx) }
                                            Unit
                                        }
                                    } else null
                                    val visibleItems = if (phrasalVerbsShowAll) phrasalVerbItems else phrasalVerbItems.take(WORD_DETAIL_INITIAL_VISIBLE)
                                    CollapsibleSectionCard(
                                        title = "Phrasal Verbs",
                                        count = phrasalVerbItems.size,
                                        expanded = phrasalVerbsExpanded,
                                        onToggle = { phrasalVerbsExpanded = !phrasalVerbsExpanded },
                                        onDoubleCollapse = onCollapse,
                                        sectionKind = SectionKind.PHRASAL_VERBS
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            visibleItems.forEachIndexed { idx, item ->
                                                val showMorePhrasalsHeader = !item.arabicVerified &&
                                                    (idx == 0 || visibleItems[idx - 1].arabicVerified)
                                                if (showMorePhrasalsHeader) {
                                                    MoreUnverifiedPhrasesHeader(
                                                        titleEn = "More phrasal verbs",
                                                        titleAr = StaticLabels.arabicFor("more phrasal verbs"),
                                                        testTag = "more_phrasals_header"
                                                    )
                                                }
                                                PhrasalIdiomDetailCard(
                                                    item = item,
                                                    showArabicTranslations = showArabicTranslations,
                                                    playingKey = playingKey,
                                                    onTapPhrase = { viewModel.onChipTapped(item.phrase) },
                                                    onSpeak = { text, url, key, accentOverride ->
                                                        if (playingKey == key) audioManager.stopPlayback()
                                                        else audioManager.playSentenceAudio(text, url, key, accentOverride)
                                                    },
                                                    onStop = { audioManager.stopPlayback() },
                                                    onDoubleCollapse = onCollapse,
                                                    sectionKind = SectionKind.PHRASAL_VERBS,
                                                    index = idx
                                                )
                                                if (idx < visibleItems.lastIndex) {
                                                    HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                                }
                                            }
                                            if (phrasalVerbItems.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                                FullWidthSeeMoreFooter(
                                                    isExpanded = phrasalVerbsShowAll,
                                                    remainingCount = phrasalVerbItems.size - WORD_DETAIL_INITIAL_VISIBLE,
                                                    onClick = {
                                                        val next = !phrasalVerbsShowAll
                                                        phrasalVerbsShowAll = next
                                                        if (!next) coroutineScope.launch { resultListState.animateScrollToItem(phrasalsIdx) }
                                                    },
                                                    onDoubleTapCollapse = onCollapse,
                                                    testTag = "phrasal_verbs_see_more"
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Idioms & Expressions (single disclaimer ONCE at top + strict 5-step Idiom cards)
                            if (idiomsIdx >= 0) {
                                item(key = "sec_idioms", contentType = "idioms_section") {
                                    val onCollapse = if (idiomsShowAll && idiomItems.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            idiomsShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(idiomsIdx) }
                                            Unit
                                        }
                                    } else null
                                    val visibleItems = if (idiomsShowAll) idiomItems else idiomItems.take(WORD_DETAIL_INITIAL_VISIBLE)
                                    CollapsibleSectionCard(
                                        title = "Idioms & Expressions",
                                        count = idiomItems.size,
                                        expanded = idiomsExpanded,
                                        onToggle = { idiomsExpanded = !idiomsExpanded },
                                        onDoubleCollapse = onCollapse,
                                        sectionKind = SectionKind.IDIOMS
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("idioms_single_disclaimer"),
                                                color = colors.surfaceVariant,
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, semantic.divider)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(
                                                            text = "Idioms carry figurative meanings that differ from literal word-for-word translation.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = colors.onSurfaceVariant
                                                        )
                                                    }
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                        Text(
                                                            text = "التعبيرات الاصطلاحية تحمل معاني مجازية تختلف عن الترجمة الحرفية.",
                                                            style = ArabicSublineStyle,
                                                            color = colors.onSurfaceVariant,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                }
                                            }
                                            visibleItems.forEachIndexed { idx, item ->
                                                val showMoreIdiomsHeader = !item.arabicVerified &&
                                                    (idx == 0 || visibleItems[idx - 1].arabicVerified)
                                                if (showMoreIdiomsHeader) {
                                                    MoreUnverifiedPhrasesHeader(
                                                        titleEn = "More idioms",
                                                        titleAr = StaticLabels.arabicFor("more idioms"),
                                                        testTag = "more_idioms_header"
                                                    )
                                                }
                                                PhrasalIdiomDetailCard(
                                                    item = item,
                                                    showArabicTranslations = showArabicTranslations,
                                                    playingKey = playingKey,
                                                    onTapPhrase = { viewModel.onChipTapped(item.phrase) },
                                                    onSpeak = { text, url, key, accentOverride ->
                                                        if (playingKey == key) audioManager.stopPlayback()
                                                        else audioManager.playSentenceAudio(text, url, key, accentOverride)
                                                    },
                                                    onStop = { audioManager.stopPlayback() },
                                                    onDoubleCollapse = onCollapse,
                                                    sectionKind = SectionKind.IDIOMS,
                                                    index = idx
                                                )
                                                if (idx < visibleItems.lastIndex) {
                                                    HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                                }
                                            }
                                            if (idiomItems.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                                FullWidthSeeMoreFooter(
                                                    isExpanded = idiomsShowAll,
                                                    remainingCount = idiomItems.size - WORD_DETAIL_INITIAL_VISIBLE,
                                                    onClick = {
                                                        val next = !idiomsShowAll
                                                        idiomsShowAll = next
                                                        if (!next) coroutineScope.launch { resultListState.animateScrollToItem(idiomsIdx) }
                                                    },
                                                    onDoubleTapCollapse = onCollapse,
                                                    testTag = "idioms_see_more"
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 4b. Useful Phrases (ordinary everyday sentences separated from idioms)
                            if (usefulPhrasesIdx >= 0) {
                                item(key = "sec_useful_phrases", contentType = "useful_phrases_section") {
                                    val onCollapse = if (usefulPhrasesShowAll && entry.usefulPhrases.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            usefulPhrasesShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(usefulPhrasesIdx) }
                                            Unit
                                        }
                                    } else null
                                    UsefulPhrasesSectionCard(
                                        phrases = entry.usefulPhrases,
                                        expanded = usefulPhrasesExpanded,
                                        onToggle = { usefulPhrasesExpanded = !usefulPhrasesExpanded },
                                        showAll = usefulPhrasesShowAll,
                                        onToggleShowAll = {
                                            val next = !usefulPhrasesShowAll
                                            usefulPhrasesShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(usefulPhrasesIdx) }
                                        },
                                        showArabicTranslations = showArabicTranslations,
                                        playingKey = playingKey,
                                        onSpeak = { text, url, key, accentOverride ->
                                            if (playingKey == key) audioManager.stopPlayback()
                                            else audioManager.playSentenceAudio(text, url, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() },
                                        onOpenPhrase = { viewModel.onChipTapped(it) },
                                        onDoubleCollapse = onCollapse
                                    )
                                }
                            }

                            // 5. Collocations
                            if (collocationsIdx >= 0) {
                                item(key = "sec_collocations", contentType = "chips_section") {
                                    val onCollapse = if (collocationsShowAll && entry.collocations.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            collocationsShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(collocationsIdx) }
                                            Unit
                                        }
                                    } else null
                                    CollapsibleChipsSection(
                                        title = "Collocations",
                                        expanded = collocationsExpanded,
                                        onToggle = { collocationsExpanded = !collocationsExpanded },
                                        showAll = collocationsShowAll,
                                        onToggleShowAll = {
                                            val next = !collocationsShowAll
                                            collocationsShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(collocationsIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        items = entry.collocations,
                                        chipMeanings = chipMeanings,
                                        onChipClick = { viewModel.onChipTapped(it) },
                                        onSpeak = speakChip
                                    )
                                }
                            }

                            // 5b. Similar Sound & Spelling (Both)
                            if (bothConfusableIdx >= 0) {
                                item(key = "sec_confusable_both", contentType = "confusables_section") {
                                    val onCollapse = if (bothConfusableShowAll && bothSoundAndSpellCandidates.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            bothConfusableShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(bothConfusableIdx) }
                                            Unit
                                        }
                                    } else null
                                    ConfusableCategorySection(
                                        title = if (showArabicTranslations) "Similar Sound & Spelling · نطق وكتابة" else "Similar Sound & Spelling",
                                        candidates = bothSoundAndSpellCandidates,
                                        expanded = bothConfusableExpanded,
                                        onToggle = {
                                            val next = !bothConfusableExpanded
                                            bothConfusableExpanded = next
                                            if (next) viewModel.loadConfusablesIfNeeded()
                                        },
                                        showAll = bothConfusableShowAll,
                                        onToggleShowAll = {
                                            val next = !bothConfusableShowAll
                                            bothConfusableShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(bothConfusableIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        confusableDetails = confusableDetails,
                                        chipMeanings = chipMeanings,
                                        audioManager = audioManager,
                                        onLoadNeeded = { viewModel.loadConfusablesIfNeeded() },
                                        onTapCandidate = { viewModel.onChipTapped(it) },
                                        onSpeakChip = speakChip
                                    )
                                }
                            }

                            // 6. Homophones
                            if (homophonesIdx >= 0) {
                                item(key = "sec_homophones", contentType = "confusables_section") {
                                    val onCollapse = if (homophonesShowAll && homophoneCandidates.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            homophonesShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(homophonesIdx) }
                                            Unit
                                        }
                                    } else null
                                    ConfusableCategorySection(
                                        title = "Homophones",
                                        candidates = homophoneCandidates,
                                        expanded = homophonesExpanded,
                                        onToggle = {
                                            val next = !homophonesExpanded
                                            homophonesExpanded = next
                                            if (next) viewModel.loadConfusablesIfNeeded()
                                        },
                                        showAll = homophonesShowAll,
                                        onToggleShowAll = {
                                            val next = !homophonesShowAll
                                            homophonesShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(homophonesIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        confusableDetails = confusableDetails,
                                        chipMeanings = chipMeanings,
                                        audioManager = audioManager,
                                        onLoadNeeded = { viewModel.loadConfusablesIfNeeded() },
                                        onTapCandidate = { viewModel.onChipTapped(it) },
                                        onSpeakChip = speakChip
                                    )
                                }
                            }

                            // 7. Look-alike Words
                            if (lookAlikeIdx >= 0) {
                                item(key = "sec_look_alike", contentType = "confusables_section") {
                                    val onCollapse = if (lookAlikeShowAll && lookAlikeCandidates.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            lookAlikeShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(lookAlikeIdx) }
                                            Unit
                                        }
                                    } else null
                                    ConfusableCategorySection(
                                        title = "Look-alike Words",
                                        candidates = lookAlikeCandidates,
                                        expanded = lookAlikeExpanded,
                                        onToggle = {
                                            val next = !lookAlikeExpanded
                                            lookAlikeExpanded = next
                                            if (next) viewModel.loadConfusablesIfNeeded()
                                        },
                                        showAll = lookAlikeShowAll,
                                        onToggleShowAll = {
                                            val next = !lookAlikeShowAll
                                            lookAlikeShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(lookAlikeIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        confusableDetails = confusableDetails,
                                        chipMeanings = chipMeanings,
                                        audioManager = audioManager,
                                        onLoadNeeded = { viewModel.loadConfusablesIfNeeded() },
                                        onTapCandidate = { viewModel.onChipTapped(it) },
                                        onSpeakChip = speakChip
                                    )
                                }
                            }

                            // 8. Sound-alike Words
                            if (soundAlikeIdx >= 0) {
                                item(key = "sec_sound_alike", contentType = "confusables_section") {
                                    val onCollapse = if (soundAlikeShowAll && soundAlikeCandidates.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            soundAlikeShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(soundAlikeIdx) }
                                            Unit
                                        }
                                    } else null
                                    ConfusableCategorySection(
                                        title = "Sound-alike Words",
                                        candidates = soundAlikeCandidates,
                                        expanded = soundAlikeExpanded,
                                        onToggle = {
                                            val next = !soundAlikeExpanded
                                            soundAlikeExpanded = next
                                            if (next) viewModel.loadConfusablesIfNeeded()
                                        },
                                        showAll = soundAlikeShowAll,
                                        onToggleShowAll = {
                                            val next = !soundAlikeShowAll
                                            soundAlikeShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(soundAlikeIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        confusableDetails = confusableDetails,
                                        chipMeanings = chipMeanings,
                                        audioManager = audioManager,
                                        onLoadNeeded = { viewModel.loadConfusablesIfNeeded() },
                                        onTapCandidate = { viewModel.onChipTapped(it) },
                                        onSpeakChip = speakChip
                                    )
                                }
                            }

                            // 9. Compound Expressions
                            if (compoundsIdx >= 0) {
                                item(key = "sec_compounds", contentType = "compounds_section") {
                                    val totalCompounds = compoundDetailItems.size + remainingCompoundChips.size
                                    val onCollapse = if (compoundsShowAll && totalCompounds > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            compoundsShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(compoundsIdx) }
                                            Unit
                                        }
                                    } else null
                                    val visibleDetailCompounds = if (compoundsShowAll) compoundDetailItems else compoundDetailItems.take(WORD_DETAIL_INITIAL_VISIBLE)
                                    val chipCap = if (compoundsShowAll) Int.MAX_VALUE else (WORD_DETAIL_INITIAL_VISIBLE - visibleDetailCompounds.size).coerceAtLeast(0)
                                    val visibleChipCompounds = remainingCompoundChips.take(chipCap)

                                    val idiomsStyle = semantic.sections.styleFor(SectionKind.IDIOMS)
                                    val idiomsTypo = sectionTypographyFor(AppSectionTypographyKind.IDIOMS)
                                    CollapsibleSectionCard(
                                        title = "Compound Expressions",
                                        count = totalCompounds,
                                        expanded = compoundsExpanded,
                                        onToggle = { compoundsExpanded = !compoundsExpanded },
                                        onDoubleCollapse = onCollapse,
                                        sectionKind = SectionKind.IDIOMS
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            visibleDetailCompounds.forEachIndexed { idx, item ->
                                                PhrasalIdiomDetailCard(
                                                    item = item,
                                                    showArabicTranslations = showArabicTranslations,
                                                    playingKey = playingKey,
                                                    onTapPhrase = { viewModel.onChipTapped(item.phrase) },
                                                    onSpeak = { text, url, key, accentOverride ->
                                                        if (playingKey == key) audioManager.stopPlayback()
                                                        else audioManager.playSentenceAudio(text, url, key, accentOverride)
                                                    },
                                                    onStop = { audioManager.stopPlayback() },
                                                    onDoubleCollapse = onCollapse,
                                                    sectionKind = SectionKind.IDIOMS,
                                                    index = idx
                                                )
                                                if (idx < visibleDetailCompounds.lastIndex || visibleChipCompounds.isNotEmpty()) {
                                                    HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                                }
                                            }
                                            if (visibleChipCompounds.isNotEmpty()) {
                                                ChipWrapRow(
                                                    items = visibleChipCompounds,
                                                    chipMeanings = chipMeanings,
                                                    onChipClick = { viewModel.onChipTapped(it) },
                                                    onSpeak = speakChip,
                                                    onDoubleClick = onCollapse,
                                                    accentColor = idiomsStyle.accent,
                                                    termStyle = idiomsTypo.termEn
                                                )
                                            }
                                            if (totalCompounds > WORD_DETAIL_INITIAL_VISIBLE) {
                                                FullWidthSeeMoreFooter(
                                                    isExpanded = compoundsShowAll,
                                                    remainingCount = totalCompounds - WORD_DETAIL_INITIAL_VISIBLE,
                                                    onClick = {
                                                        val next = !compoundsShowAll
                                                        compoundsShowAll = next
                                                        if (!next) coroutineScope.launch { resultListState.animateScrollToItem(compoundsIdx) }
                                                    },
                                                    onDoubleTapCollapse = onCollapse,
                                                    testTag = "compounds_see_more"
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 9b. Base-word Compound Adjectives / Nouns / Verbs (Rule B3)
                            if (compoundAdjIdx >= 0) {
                                item(key = "sec_compound_adjectives", contentType = "compound_category_section") {
                                    val onCollapse = if (compoundAdjShowAll && compoundAdjItems.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            compoundAdjShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(compoundAdjIdx) }
                                            Unit
                                        }
                                    } else null
                                    CompoundCategorySection(
                                        title = "Compound Adjectives",
                                        items = compoundAdjItems,
                                        expanded = compoundAdjExpanded,
                                        onToggle = { compoundAdjExpanded = !compoundAdjExpanded },
                                        showAll = compoundAdjShowAll,
                                        onToggleShowAll = {
                                            val next = !compoundAdjShowAll
                                            compoundAdjShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(compoundAdjIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        showArabicTranslations = showArabicTranslations,
                                        audioManager = audioManager,
                                        onOpenCompound = { w -> viewModel.openWordReady(w) },
                                        sectionKind = SectionKind.IDIOMS,
                                        testTagPrefix = "compound_adj"
                                    )
                                }
                            }

                            if (compoundNounIdx >= 0) {
                                item(key = "sec_compound_nouns", contentType = "compound_category_section") {
                                    val onCollapse = if (compoundNounShowAll && compoundNounItems.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            compoundNounShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(compoundNounIdx) }
                                            Unit
                                        }
                                    } else null
                                    CompoundCategorySection(
                                        title = "Compound Nouns",
                                        items = compoundNounItems,
                                        expanded = compoundNounExpanded,
                                        onToggle = { compoundNounExpanded = !compoundNounExpanded },
                                        showAll = compoundNounShowAll,
                                        onToggleShowAll = {
                                            val next = !compoundNounShowAll
                                            compoundNounShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(compoundNounIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        showArabicTranslations = showArabicTranslations,
                                        audioManager = audioManager,
                                        onOpenCompound = { w -> viewModel.openWordReady(w) },
                                        sectionKind = SectionKind.COLLOCATIONS,
                                        testTagPrefix = "compound_noun"
                                    )
                                }
                            }

                            if (compoundVerbIdx >= 0) {
                                item(key = "sec_compound_verbs", contentType = "compound_category_section") {
                                    val onCollapse = if (compoundVerbShowAll && compoundVerbItems.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            compoundVerbShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(compoundVerbIdx) }
                                            Unit
                                        }
                                    } else null
                                    CompoundCategorySection(
                                        title = "Compound Verbs",
                                        items = compoundVerbItems,
                                        expanded = compoundVerbExpanded,
                                        onToggle = { compoundVerbExpanded = !compoundVerbExpanded },
                                        showAll = compoundVerbShowAll,
                                        onToggleShowAll = {
                                            val next = !compoundVerbShowAll
                                            compoundVerbShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(compoundVerbIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        showArabicTranslations = showArabicTranslations,
                                        audioManager = audioManager,
                                        onOpenCompound = { w -> viewModel.openWordReady(w) },
                                        sectionKind = SectionKind.PHRASAL_VERBS,
                                        testTagPrefix = "compound_verb"
                                    )
                                }
                            }

                            // 10. Phrases
                            if (phrasesIdx >= 0) {
                                item(key = "sec_phrases", contentType = "chips_section") {
                                    val onCollapse = if (phrasesShowAll && entry.prepositionsAndPhrases.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            phrasesShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(phrasesIdx) }
                                            Unit
                                        }
                                    } else null
                                    CollapsibleChipsSection(
                                        title = "Phrases",
                                        expanded = phrasesExpanded,
                                        onToggle = { phrasesExpanded = !phrasesExpanded },
                                        showAll = phrasesShowAll,
                                        onToggleShowAll = {
                                            val next = !phrasesShowAll
                                            phrasesShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(phrasesIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        items = entry.prepositionsAndPhrases,
                                        chipMeanings = chipMeanings,
                                        highlightedChip = highlightedChip,
                                        onChipClick = { phrase ->
                                            viewModel.clearHighlightedChip()
                                            viewModel.onChipTapped(phrase)
                                        },
                                        onSpeak = speakChip
                                    )
                                }
                            }

                            // 11. Word Family
                            if (familyIdx >= 0) {
                                item(key = "sec_word_family", contentType = "word_family_section") {
                                    val onCollapse = if (familyShowAll && entry.wordFamily.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            familyShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(familyIdx) }
                                            Unit
                                        }
                                    } else null
                                    val visibleFamily = if (familyShowAll) entry.wordFamily else entry.wordFamily.take(WORD_DETAIL_INITIAL_VISIBLE)
                                    val wordFamilyStyle = semantic.sections.styleFor(SectionKind.WORD_FAMILY)
                                    val wordFamilyTypo = sectionTypographyFor(AppSectionTypographyKind.WORD_FAMILY)
                                    CollapsibleSectionCard(
                                        title = "Word Family",
                                        count = entry.wordFamily.size,
                                        expanded = familyExpanded,
                                        onToggle = { familyExpanded = !familyExpanded },
                                        onDoubleCollapse = onCollapse,
                                        sectionKind = SectionKind.WORD_FAMILY
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            visibleFamily.forEachIndexed { idx, member ->
                                                val memberArabic = chipMeanings[member.word.trim().lowercase(Locale.US)]
                                                val memberIsArabic = ArabicTextUtils.containsArabicLetters(member.word)
                                                CompositionLocalProvider(
                                                    LocalLayoutDirection provides if (memberIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .staggeredFadeSlideIn(idx, animationsEnabled)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickableOrDoubleTap(
                                                                onClick = { viewModel.onChipTapped(member.word) },
                                                                onDoubleClick = onCollapse
                                                            )
                                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.weight(1f, fill = false),
                                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            Text(
                                                                text = member.word,
                                                                style = if (memberIsArabic) {
                                                                    ArabicBodyStyle.copy(fontWeight = FontWeight.Bold)
                                                                } else {
                                                                    wordFamilyTypo.termEn
                                                                },
                                                                color = wordFamilyStyle.accent
                                                            )
                                                            if (!memberArabic.isNullOrBlank()) {
                                                                val memberTransIsArabic = ArabicTextUtils.containsArabicLetters(memberArabic)
                                                                CompositionLocalProvider(
                                                                    LocalLayoutDirection provides if (memberTransIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                                                                ) {
                                                                    Text(
                                                                        text = if (memberTransIsArabic) ArabicTextUtils.isolateBidiTokens(memberArabic) else memberArabic,
                                                                        style = if (memberTransIsArabic) ArabicSublineStyle else wordFamilyTypo.explanationEn,
                                                                        color = if (memberTransIsArabic) wordFamilyStyle.accent else colors.onSurfaceVariant
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            if (member.partOfSpeechArabic.isNotBlank()) {
                                                                PosBadgeWithArabic(
                                                                    partOfSpeech = member.partOfSpeechArabic,
                                                                    partOfSpeechArabic = member.partOfSpeechArabic,
                                                                    accentColor = wordFamilyStyle.accent
                                                                )
                                                            }
                                                            IconButton(
                                                                onClick = { speakChip(member.word) },
                                                                modifier = Modifier.size(40.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = AppIcons.VolumeUp,
                                                                    contentDescription = "Pronounce ${member.word}",
                                                                    tint = wordFamilyStyle.accent,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                if (idx < visibleFamily.lastIndex) {
                                                    HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                                }
                                            }
                                            if (entry.wordFamily.size > WORD_DETAIL_INITIAL_VISIBLE) {
                                                FullWidthSeeMoreFooter(
                                                    isExpanded = familyShowAll,
                                                    remainingCount = entry.wordFamily.size - WORD_DETAIL_INITIAL_VISIBLE,
                                                    onClick = {
                                                        val next = !familyShowAll
                                                        familyShowAll = next
                                                        if (!next) coroutineScope.launch { resultListState.animateScrollToItem(familyIdx) }
                                                    },
                                                    onDoubleTapCollapse = onCollapse,
                                                    testTag = "word_family_see_more"
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 12. Broader & Narrower Terms
                            if (genSpecIdx >= 0) {
                                item(key = "sec_general_specific", contentType = "general_specific_section") {
                                    val totalTerms = entry.generalTerms.size + entry.specificTerms.size
                                    val onCollapse = if (generalSpecShowAll && totalTerms > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            generalSpecShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(genSpecIdx) }
                                            Unit
                                        }
                                    } else null
                                    val visibleGen = if (generalSpecShowAll) entry.generalTerms else entry.generalTerms.take(WORD_DETAIL_INITIAL_VISIBLE)
                                    val specBudget = if (generalSpecShowAll) Int.MAX_VALUE else (WORD_DETAIL_INITIAL_VISIBLE - visibleGen.size).coerceAtLeast(0)
                                    val visibleSpec = entry.specificTerms.take(specBudget)
                                    val wordFamilyStyle = semantic.sections.styleFor(SectionKind.WORD_FAMILY)
                                    val wordFamilyTypo = sectionTypographyFor(AppSectionTypographyKind.WORD_FAMILY)

                                    CollapsibleSectionCard(
                                        title = "Broader & Narrower Terms",
                                        count = totalTerms,
                                        expanded = generalSpecExpanded,
                                        onToggle = { generalSpecExpanded = !generalSpecExpanded },
                                        onDoubleCollapse = onCollapse,
                                        sectionKind = SectionKind.WORD_FAMILY
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            if (visibleGen.isNotEmpty()) {
                                                Text(
                                                    text = tr(appLanguage, "Broader terms", "مصطلحات أعم"),
                                                    style = wordFamilyTypo.chipEn,
                                                    color = wordFamilyStyle.accent
                                                )
                                                ChipWrapRow(
                                                    items = visibleGen,
                                                    chipMeanings = chipMeanings,
                                                    onChipClick = { viewModel.onChipTapped(it) },
                                                    onSpeak = speakChip,
                                                    onDoubleClick = onCollapse,
                                                    accentColor = wordFamilyStyle.accent,
                                                    termStyle = wordFamilyTypo.termEn
                                                )
                                            }
                                            if (visibleSpec.isNotEmpty()) {
                                                Text(
                                                    text = tr(appLanguage, "Narrower terms", "مصطلحات أخص"),
                                                    style = wordFamilyTypo.chipEn,
                                                    color = wordFamilyStyle.accent
                                                )
                                                ChipWrapRow(
                                                    items = visibleSpec,
                                                    chipMeanings = chipMeanings,
                                                    onChipClick = { viewModel.onChipTapped(it) },
                                                    onSpeak = speakChip,
                                                    onDoubleClick = onCollapse,
                                                    accentColor = wordFamilyStyle.accent,
                                                    termStyle = wordFamilyTypo.termEn
                                                )
                                            }
                                            if (totalTerms > WORD_DETAIL_INITIAL_VISIBLE) {
                                                FullWidthSeeMoreFooter(
                                                    isExpanded = generalSpecShowAll,
                                                    remainingCount = totalTerms - WORD_DETAIL_INITIAL_VISIBLE,
                                                    onClick = {
                                                        val next = !generalSpecShowAll
                                                        generalSpecShowAll = next
                                                        if (!next) coroutineScope.launch { resultListState.animateScrollToItem(genSpecIdx) }
                                                    },
                                                    onDoubleTapCollapse = onCollapse,
                                                    testTag = "general_specific_see_more"
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 13. Related Terms
                            if (relatedIdx >= 0) {
                                item(key = "sec_related", contentType = "related_terms_section") {
                                    val totalRelated = entry.relatedTerms.size + entry.relatedWords.count { w ->
                                        entry.relatedTerms.none { rt -> rt.term.equals(w, ignoreCase = true) }
                                    }
                                    val onCollapse = if (relatedShowAll && totalRelated > WORD_DETAIL_INITIAL_VISIBLE) {
                                        {
                                            relatedShowAll = false
                                            coroutineScope.launch { resultListState.animateScrollToItem(relatedIdx) }
                                            Unit
                                        }
                                    } else null
                                    RelatedTermsSectionCard(
                                        relatedTerms = entry.relatedTerms,
                                        relatedWords = entry.relatedWords,
                                        expanded = relatedExpanded,
                                        onToggle = { relatedExpanded = !relatedExpanded },
                                        showAll = relatedShowAll,
                                        onToggleShowAll = {
                                            val next = !relatedShowAll
                                            relatedShowAll = next
                                            if (!next) coroutineScope.launch { resultListState.animateScrollToItem(relatedIdx) }
                                        },
                                        onDoubleCollapse = onCollapse,
                                        showArabicTranslations = showArabicTranslations,
                                        playingKey = playingKey,
                                        chipMeanings = chipMeanings,
                                        onOpenWord = { viewModel.openWordReady(it) },
                                        onChipClick = { viewModel.onChipTapped(it) },
                                        onSpeak = { text, url, key, accentOverride ->
                                            if (playingKey == key) audioManager.stopPlayback()
                                            else audioManager.playSentenceAudio(text, url, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() },
                                        onSpeakChip = speakChip
                                    )
                                }
                            }

                            // Nearby alphabetical words
                            if (nearbyIdx >= 0) {
                                item(key = "sec_nearby_words", contentType = "nearby_words_section") {
                                    NearbyWordsSectionCard(
                                        words = nearbyWords,
                                        expanded = nearbyExpanded,
                                        onToggle = { nearbyExpanded = !nearbyExpanded },
                                        onOpenWord = { w -> viewModel.openWordReady(w) },
                                        onSpeak = speakChip
                                    )
                                }
                            }

                            // Contextual Examples (OPUS + Tatoeba, side-by-side on tablet, paginated)
                            if (tatoebaIdx >= 0) {
                                item(key = "sec_tatoeba", contentType = "tatoeba_section") {
                                    ContextualExamplesPaginatedSection(
                                        headword = entry.displayWord.ifBlank { entry.word },
                                        isArabicHeadword = entry.isArabicWord,
                                        sentences = filteredExamples,
                                        expanded = tatoebaExpanded,
                                        onToggleExpanded = { tatoebaExpanded = !tatoebaExpanded },
                                        playingKey = playingKey,
                                        onSpeak = { text, audioUrl, key, accentOverride ->
                                            audioManager.playSentenceAudio(text, audioUrl, key, accentOverride)
                                        },
                                        onStopAudio = { audioManager.stopPlayback() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        if (pinJumpLinks) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
            ) {
                searchHeader()
                mainBody(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            // Floating quick-search + Back to top buttons (shown after scrolling past the headword)
            if (!isSearchingInline && searchMode != SearchScreenMode.TYPING && showBackToTop) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    FloatingActionButton(
                        onClick = {
                            coroutineScope.launch { resultListState.animateScrollToItem(0) }
                        },
                        containerColor = colors.surfaceVariant,
                        contentColor = colors.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("word_detail_back_to_top")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = tr(appLanguage, "Back to top", "العودة إلى الأعلى")
                        )
                    }
                    FloatingActionButton(
                        onClick = {
                            runCatching { focusRequester.requestFocus() }
                            keyboardController?.show()
                        },
                        containerColor = colors.primaryContainer,
                        contentColor = colors.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("floating_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = tr(appLanguage, "Search", "بحث")
                        )
                    }
                }
            }
        } else {
            CollapsingHeaderContainer(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                headerState = headerState,
                listState = if (isSearchingInline || searchMode == SearchScreenMode.TYPING) liveListState else resultListState,
                onSearchAction = {
                    runCatching { focusRequester.requestFocus() }
                    keyboardController?.show()
                },
                searchTag = "floating_search_button",
                topTag = "word_detail_back_to_top",
                header = searchHeader,
                content = mainBody
            )
        }
    }

    phraseSheet?.let { sheetData ->
        PhraseFallbackBottomSheet(
            sheetData = sheetData,
            audioManager = audioManager,
            playingKey = playingKey,
            onOpenSentenceLookup = { phrase -> onOpenSentence(phrase) },
            onDismiss = { viewModel.dismissPhraseSheet() }
        )
    }

    if (showAwlDialog) {
        AlertDialog(
            onDismissRequest = { showAwlDialog = false },
            containerColor = colors.surface,
            title = {
                Text(
                    tr(appLanguage, "Academic Word (AWL)", "كلمة أكاديمية (AWL)"),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = tr(
                        appLanguage,
                        "From the Academic Word List (AWL), commonly studied for TOEFL and IELTS preparation. Not an official ETS or IELTS list.",
                        "من قائمة الكلمات الأكاديمية (AWL) المستخدمة في التحضير لاختباري التوفل والآيلتس. ليست قائمة رسمية من ETS أو IELTS."
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showAwlDialog = false }) {
                    Text(tr(appLanguage, "OK", "حسناً"), color = colors.primary)
                }
            }
        )
    }

    if (showCellularConfirm) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCellularDownload() },
            containerColor = colors.surface,
            title = {
                Text(
                    tr(appLanguage, "Download over mobile data?", "التحميل عبر بيانات الجوال؟"),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    tr(
                        appLanguage,
                        "You are currently on mobile data. Continue downloading the Arabic & English packs?",
                        "أنت تستخدم بيانات الجوال حالياً. هل تريد متابعة تحميل حزم العربية والإنجليزية؟"
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmCellularDownload() }) {
                    Text(tr(appLanguage, "Continue", "متابعة"))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCellularDownload() }) {
                    Text(tr(appLanguage, "Cancel", "إلغاء"), color = colors.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun MoreUnverifiedPhrasesHeader(
    titleEn: String,
    titleAr: String,
    testTag: String
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp)
            .testTag(testTag),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, semantic.divider)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = titleEn,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
                if (titleAr.isNotBlank()) {
                    Text(
                        text = titleAr,
                        style = ArabicSublineStyle,
                        color = semantic.definitionTranslation
                    )
                }
            }
        }
    }
}

private fun matchesUsageFilter(sense: SenseItem, filter: UsageFilterOption): Boolean {
    return when (filter) {
        UsageFilterOption.ALL -> true
        UsageFilterOption.FORMAL -> "رسمي" in sense.usageLabels
        UsageFilterOption.INFORMAL -> "غير رسمي" in sense.usageLabels || "مصري / عامي" in sense.usageLabels || "عامي" in sense.usageLabels
        UsageFilterOption.SLANG -> "عامية" in sense.usageLabels || "مصري / عامي" in sense.usageLabels || "عامي" in sense.usageLabels
        UsageFilterOption.US -> "أمريكي" in sense.usageLabels || sense.spellingVariantLabel == "إملاء أمريكي"
        UsageFilterOption.UK -> "بريطاني" in sense.usageLabels || sense.spellingVariantLabel == "إملاء بريطاني"
    }
}
