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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.OfflinePackState
import com.example.core.StaticLabels
import com.example.data.local.SearchHistoryEntity
import com.example.ui.components.AppIcons
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.DirectionToggleChip
import com.example.ui.components.FullWidthSeeMoreFooter
import com.example.ui.components.InstantTranslationCard
import com.example.ui.components.LanguageSwapBar
import com.example.ui.components.LiveSearchSuggestionRow
import com.example.ui.components.NoInternetBanner
import com.example.ui.components.OfflineDictionaryPackBanner
import com.example.ui.components.SectionHeaderWithArabic
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.AppMotion
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.containsArabicScript
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.staggeredFadeSlideIn
import com.example.ui.viewmodel.QuickTranslateViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickTranslateScreen(
    viewModel: QuickTranslateViewModel,
    audioManager: AudioPlayerManager,
    onBack: () -> Unit,
    onOpenWord: (String) -> Unit,
    onOpenSentence: (String) -> Unit,
    modifier: Modifier = Modifier,
    offlinePackState: OfflinePackState? = null
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()

    val query by viewModel.query.collectAsStateWithLifecycle()
    val direction by viewModel.direction.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val hasMoreSuggestions by viewModel.hasMoreSuggestions.collectAsStateWithLifecycle()
    val isExpandedAll by viewModel.isExpandedAll.collectAsStateWithLifecycle()
    val instantTranslation by viewModel.instantTranslation.collectAsStateWithLifecycle()
    val isSearchSubmitted by viewModel.isSearchSubmitted.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val playingKey by audioManager.playingKey.collectAsStateWithLifecycle()
    val vmPackState = viewModel.offlinePackState?.collectAsStateWithLifecycle()?.value
    val effectivePackState = offlinePackState ?: vmPackState

    var isFieldFocused by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        launch {
            viewModel.openWordEvent.collect { targetWord ->
                onOpenWord(targetWord)
            }
        }
        launch {
            viewModel.openSentenceEvent.collect { targetSentence ->
                onOpenSentence(targetSentence)
            }
        }
    }

    val collapseExpandedList: (() -> Unit)? = remember(isExpandedAll, viewModel, listState) {
        if (isExpandedAll) {
            {
                viewModel.collapseSuggestions()
                coroutineScope.launch {
                    listState.animateScrollToItem(0)
                }
            }
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        CollapsingHeaderContainer(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            headerState = headerState,
            listState = listState,
            onSearchAction = {
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            },
            searchTag = "quick_translate_floating_search",
            topTag = "quick_translate_floating_top",
            header = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("quick_translate_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.onBackground
                            )
                        }
                        LanguageSwapBar(
                            direction = direction,
                            onSwap = {
                                viewModel.swapLanguages()
                                runCatching { focusRequester.requestFocus() }
                                keyboardController?.show()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val quickPlaceholder = if (direction == com.example.domain.model.LanguageDirection.AR_TO_EN) {
                            com.example.core.tr("Search Arabic → English...", "ابحث بالعربية ← الإنجليزية...")
                        } else {
                            com.example.core.tr("Search English → Arabic...", "ابحث بالإنجليزية ← العربية...")
                        }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { viewModel.onQueryChange(it) },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .onFocusChanged { isFieldFocused = it.isFocused }
                                .testTag("quick_translate_input"),
                            placeholder = {
                                Text(
                                    text = quickPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
                                )
                            },
                            leadingIcon = {
                                IconButton(
                                    onClick = {
                                        if (viewModel.query.value.isNotBlank()) {
                                            keyboardController?.hide()
                                            viewModel.submitDirectSearch()
                                        } else {
                                            runCatching { focusRequester.requestFocus() }
                                            keyboardController?.show()
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("quick_translate_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search",
                                        tint = if (query.isNotBlank()) colors.primary else colors.secondary
                                    )
                                }
                            },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            viewModel.onQueryChange("")
                                            runCatching { focusRequester.requestFocus() }
                                            keyboardController?.show()
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("quick_translate_clear")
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
                                text = query,
                                color = colors.onSurface,
                                englishStyle = MaterialTheme.typography.bodyLarge,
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
                                        if (direction == com.example.domain.model.LanguageDirection.AR_TO_EN) "ar" else "en"
                                    )
                                )
                            ),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (viewModel.query.value.isNotBlank()) {
                                        keyboardController?.hide()
                                        viewModel.submitDirectSearch()
                                    }
                                }
                            )
                        )

                        DirectionToggleChip(
                            direction = direction,
                            onToggle = {
                                viewModel.swapLanguages()
                                runCatching { focusRequester.requestFocus() }
                                keyboardController?.show()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OfflineDictionaryPackBanner(
                        isOnline = isOnline,
                        packState = effectivePackState,
                        onDownloadClick = { viewModel.requestOfflinePackDownload() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
        ) { contentModifier ->
            val listInteractionSource = remember { MutableInteractionSource() }
            val hasResultsOrHistory = query.isNotBlank() || (isFieldFocused && recentHistory.isNotEmpty())
            AnimatedContent(
                targetState = hasResultsOrHistory,
                transitionSpec = {
                    if (animationsEnabled) {
                        fadeIn(tween(AppMotion.EXPAND_DURATION_MS)) togetherWith fadeOut(tween(140))
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "quick_translate_content_fade",
                modifier = contentModifier
            ) { showList ->
                if (!showList) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (!isOnline) {
                            NoInternetBanner()
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Type any English or Arabic word",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = "اكتب أي كلمة أو جملة بالإنجليزية أو العربية",
                            style = ArabicBodyStyle,
                            color = semantic.arabicText
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (collapseExpandedList != null) {
                                    Modifier.combinedClickable(
                                        interactionSource = listInteractionSource,
                                        indication = null,
                                        onClick = {},
                                        onDoubleClick = collapseExpandedList
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("quick_translate_list"),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (!isOnline) {
                            item(key = "offline_banner", contentType = "banner") { NoInternetBanner() }
                        }

                        if (query.isNotBlank()) {
                            val trimmedQuery = query.trim()
                            val isSentence = ArabicTextUtils.isMultiWordQuery(trimmedQuery)

                            if (isSearchSubmitted) {
                                instantTranslation?.let { instant ->
                                    item(key = "instant_translation", contentType = "instant_translation") {
                                        InstantTranslationCard(
                                            result = instant,
                                            audioManager = audioManager,
                                            playingKey = playingKey,
                                            onOpenFull = {
                                                viewModel.submitDirectSearch(instant.query)
                                            }
                                        )
                                    }
                                }

                                item(key = "direct_lookup", contentType = "direct_lookup") {
                                    val lookupInteraction = remember { MutableInteractionSource() }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .pressableScale(lookupInteraction, animationsEnabled)
                                            .clickable(
                                                interactionSource = lookupInteraction,
                                                indication = null
                                            ) {
                                                viewModel.submitDirectSearch(trimmedQuery)
                                            }
                                            .testTag("direct_lookup_button"),
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, semantic.divider)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            val promptText = if (isSentence) {
                                                "Translate sentence: \"$trimmedQuery\""
                                            } else {
                                                "Open dictionary entry: \"$trimmedQuery\""
                                            }
                                            Text(
                                                text = promptText,
                                                style = adaptiveTextStyle(
                                                    promptText,
                                                    MaterialTheme.typography.labelLarge,
                                                    ArabicBodyStyle
                                                ),
                                                color = colors.onSurface,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isSentence) "Translate" else "Open",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.secondary
                                            )
                                        }
                                    }
                                }
                            }

                            // Live prefix suggestions (10 rows initially + full-width See more)
                            itemsIndexed(
                                items = suggestions,
                                key = { idx, item -> "sug_${idx}_${item.word}" },
                                contentType = { _, _ -> "suggestion_row" }
                            ) { index, item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .staggeredFadeSlideIn(index, animationsEnabled)
                                ) {
                                    LiveSearchSuggestionRow(
                                        suggestion = item,
                                        audioManager = audioManager,
                                        onOpenWord = { viewModel.openWordReady(item.word) },
                                        onDoubleTapCollapse = collapseExpandedList
                                    )
                                    if (index < suggestions.lastIndex) {
                                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                    }
                                }
                            }

                            if (hasMoreSuggestions || isExpandedAll) {
                                item(key = "see_more_suggestions_footer", contentType = "see_more_footer") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FullWidthSeeMoreFooter(
                                        isExpanded = isExpandedAll,
                                        onClick = {
                                            if (isExpandedAll) {
                                                viewModel.collapseSuggestions()
                                                coroutineScope.launch { listState.animateScrollToItem(0) }
                                            } else {
                                                viewModel.expandAllSuggestions()
                                            }
                                        },
                                        testTag = "quick_translate_see_more",
                                        onDoubleTapCollapse = collapseExpandedList
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        } else if (isFieldFocused && recentHistory.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.History,
                                            contentDescription = "History",
                                            tint = colors.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        SectionHeaderWithArabic(
                                            englishTitle = "Recent Searches",
                                            titleColor = colors.onBackground
                                        )
                                    }
                                    TextButton(
                                        onClick = { showClearConfirm = true },
                                        modifier = Modifier.testTag("clear_search_history_button")
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "Clear",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.onSurfaceVariant
                                            )
                                            Text(
                                                text = StaticLabels.arabicFor("Clear"),
                                                style = ArabicButtonStyle,
                                                color = semantic.arabicText
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = colors.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, semantic.divider)
                                ) {
                                    Column {
                                        recentHistory.forEachIndexed { index, item ->
                                            HistoryRow(
                                                item = item,
                                                onClick = { viewModel.openWordReady(item.resolvedEnglishWord) },
                                                onDelete = { viewModel.deleteHistoryItem(item.queryKey) }
                                            )
                                            if (index < recentHistory.lastIndex) {
                                                HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surface,
            title = {
                Column {
                    Text("Clear History", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = StaticLabels.arabicFor("History"),
                        style = ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                }
            },
            text = {
                Text("Clear your entire search history?", style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearHistory()
                    showClearConfirm = false
                }) {
                    Text("Clear", color = colors.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = colors.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun HistoryRow(
    item: SearchHistoryEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val isArabicQuery = ArabicTextUtils.containsArabicLetters(item.displayQuery)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("history_item_${item.resolvedEnglishWord}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabicQuery) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Text(
                    text = item.displayQuery,
                    style = if (isArabicQuery) {
                        ArabicBodyStyle.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    },
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (item.previewSummary.isNotBlank()) {
                val summaryIsAr = containsArabicScript(item.previewSummary)
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (summaryIsAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = item.previewSummary,
                        style = if (summaryIsAr) ArabicBodyStyle else MaterialTheme.typography.bodySmall,
                        color = if (summaryIsAr) semantic.arabicText else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Delete",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
