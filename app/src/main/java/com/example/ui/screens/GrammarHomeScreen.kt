package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.sectionTypographyFor
import com.example.ui.theme.staggeredFadeSlideIn
import com.example.ui.viewmodel.GrammarHomeViewModel

private val CEFR_LEVELS = listOf("A1", "A2", "B1", "B2", "C1", "C2")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GrammarHomeScreen(
    viewModel: GrammarHomeViewModel,
    onBack: () -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenQuestions: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val grammarTypo = remember { sectionTypographyFor(AppSectionTypographyKind.GRAMMAR_LESSONS) }

    val isLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedLevel by viewModel.selectedLevel.collectAsStateWithLifecycle()
    val selectedCurriculum by viewModel.selectedCurriculum.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val lessons by viewModel.lessons.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Explanation, 1 = Questions
    var showFiltersSheet by remember { mutableStateOf(false) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()

    val activeFilterCount = listOfNotNull(selectedCurriculum, selectedLevel, selectedCategory).size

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
            searchTag = "grammar_floating_search",
            topTag = "grammar_floating_top",
            header = {
                val searchInputBlock: @Composable (Modifier) -> Unit = { boxModifier ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, semantic.divider),
                        modifier = boxModifier.height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = colors.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search English or Arabic (e.g. if, لو)...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { viewModel.updateSearchQuery(it) },
                                    singleLine = true,
                                    cursorBrush = SolidColor(colors.secondary),
                                    textStyle = adaptiveInputTextStyle(
                                        text = searchQuery,
                                        color = colors.onSurface,
                                        englishStyle = MaterialTheme.typography.bodyMedium,
                                        arabicStyle = ArabicBodyStyle
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            keyboardController?.hide()
                                            lessons.firstOrNull()?.let { topMatch ->
                                                if (selectedTab == 0) onOpenLesson(topMatch.id)
                                                else onOpenQuestions(topMatch.id)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .testTag("grammar_search_field")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.updateSearchQuery("") },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("grammar_search_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                val tabsBlock: @Composable (Modifier) -> Unit = { tabMod ->
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = colors.surface,
                        contentColor = colors.primary,
                        modifier = tabMod
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Explanation", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    Text("الشرح", style = ArabicButtonStyle, color = semantic.arabicText, maxLines = 1)
                                }
                            },
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("tab_explanation")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Questions", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    Text("الأسئلة", style = ArabicButtonStyle, color = semantic.arabicText, maxLines = 1)
                                }
                            },
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("tab_questions")
                        )
                    }
                }

                val filterBarBlock: @Composable (Modifier) -> Unit = { barMod ->
                    LazyRow(
                        modifier = barMod.testTag("grammar_compact_filter_bar"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "filters_button") {
                            FilterChip(
                                selected = activeFilterCount > 0,
                                onClick = { showFiltersSheet = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = "Open Filters",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters",
                                        style = grammarTypo.chipEn,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = colors.surfaceVariant,
                                    labelColor = colors.onSurface,
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = colors.primary
                                ),
                                modifier = Modifier.testTag("grammar_filters_button")
                            )
                        }
                        item(key = "curr_eg") {
                            FilterChip(
                                selected = selectedCurriculum == "Egyptian Secondary",
                                onClick = {
                                    viewModel.setCurriculum(
                                        if (selectedCurriculum == "Egyptian Secondary") null else "Egyptian Secondary"
                                    )
                                },
                                label = { Text("ثانوية عامة • EG", style = grammarTypo.chipEn, maxLines = 1) },
                                modifier = Modifier.testTag("filter_curriculum_egypt")
                            )
                        }
                        item(key = "curr_uk") {
                            FilterChip(
                                selected = selectedCurriculum == "British",
                                onClick = {
                                    viewModel.setCurriculum(if (selectedCurriculum == "British") null else "British")
                                },
                                label = { Text("British (IGCSE)", style = grammarTypo.chipEn, maxLines = 1) },
                                modifier = Modifier.testTag("filter_curriculum_british")
                            )
                        }
                        if (selectedLevel != null) {
                            item(key = "active_lvl_chip") {
                                FilterChip(
                                    selected = true,
                                    onClick = { viewModel.setLevel(null) },
                                    label = { Text("Level: $selectedLevel", style = grammarTypo.chipEn, maxLines = 1) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove level filter",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                        }
                        if (selectedCategory != null) {
                            val activeCatAccent = semantic.categoryColorFor(selectedCategory.orEmpty())
                            item(key = "active_cat_chip") {
                                FilterChip(
                                    selected = true,
                                    onClick = { viewModel.setCategory(null) },
                                    label = { Text(selectedCategory.orEmpty(), style = grammarTypo.chipEn, maxLines = 1) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove category filter",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = activeCatAccent,
                                        selectedLabelColor = semantic.onSectionAccent
                                    )
                                )
                            }
                        }
                        if (activeFilterCount > 0 || searchQuery.isNotBlank()) {
                            item(key = "clear_filters") {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.clearFilters() },
                                    label = { Text("Clear", style = grammarTypo.chipEn, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(containerColor = colors.errorContainer),
                                    modifier = Modifier.testTag("filter_clear_all")
                                )
                            }
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isWide = maxWidth >= 600.dp
                    if (isWide) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("grammar_back")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = colors.onBackground
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Grammar",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onBackground,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "القواعد",
                                        style = ArabicSublineStyle,
                                        color = semantic.arabicText,
                                        maxLines = 1
                                    )
                                }
                                searchInputBlock(Modifier.weight(1f))
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, semantic.divider)
                                ) {
                                    Text(
                                        text = "${lessons.size} lessons",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.secondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tabsBlock(Modifier.weight(0.42f))
                                filterBarBlock(Modifier.weight(0.58f))
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("grammar_back")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = colors.onBackground
                                    )
                                }
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Grammar",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onBackground,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "القواعد",
                                        style = ArabicSublineStyle,
                                        color = semantic.arabicText,
                                        maxLines = 1
                                    )
                                }
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, semantic.divider)
                                ) {
                                    Text(
                                        text = "${lessons.size} lessons",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.secondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                            searchInputBlock(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                            tabsBlock(Modifier.fillMaxWidth())
                            filterBarBlock(Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        ) { contentModifier ->
            if (!isLoaded && lessons.size <= 5) {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }
            } else if (lessons.isEmpty()) {
                Box(
                    modifier = contentModifier.padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No grammar lessons match your search.",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = "لا توجد دروس قواعد مطابقة لبحثك الحالي.",
                            style = ArabicBodyStyle,
                            color = semantic.arabicText
                        )
                        Button(
                            onClick = { viewModel.clearFilters() },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("grammar_empty_clear")
                        ) {
                            Text("Reset Search & Filters")
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = contentModifier.testTag("grammar_lesson_list"),
                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = lessons,
                        key = { _, it -> it.id },
                        contentType = { _, _ -> "grammar_lesson_card" }
                    ) { index, lesson ->
                        val questionCount = remember(lesson.id, isLoaded) {
                            viewModel.questionCountForLesson(lesson.id)
                        }
                        val catAccent = semantic.categoryColorFor(lesson.category)
                        val cardInteraction = remember { MutableInteractionSource() }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .staggeredFadeSlideIn(index, animationsEnabled)
                                .pressableScale(cardInteraction, animationsEnabled)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(
                                    interactionSource = cardInteraction,
                                    indication = LocalIndication.current
                                ) {
                                    if (selectedTab == 0) onOpenLesson(lesson.id)
                                    else onOpenQuestions(lesson.id)
                                }
                                .testTag("grammar_lesson_${lesson.id}"),
                            color = colors.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                semantic.borderWidth,
                                if (semantic.isHighContrast) semantic.divider else catAccent
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .background(catAccent)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = lesson.titleEn,
                                            style = grammarTypo.sectionTitleEn,
                                            color = catAccent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (selectedTab == 1) {
                                            Surface(
                                                color = colors.surfaceVariant,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, catAccent)
                                            ) {
                                                Text(
                                                    text = "$questionCount Q",
                                                    style = grammarTypo.chipEn,
                                                    color = catAccent,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            color = catAccent,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = lesson.level,
                                                style = grammarTypo.chipEn,
                                                color = semantic.onSectionAccent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = lesson.titleAr,
                                        style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                                        color = catAccent
                                    )
                                    Text(
                                        text = "${lesson.category} • ${lesson.curriculum}",
                                        style = grammarTypo.chipEn,
                                        color = catAccent
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = lesson.overviewEn,
                                        style = grammarTypo.explanationEn,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = lesson.overviewAr,
                                        style = grammarTypo.arabicPrimary,
                                        color = catAccent,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFiltersSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("grammar_filters_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Filter Lessons", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Text("تصفية دروس القواعد", style = ArabicSublineStyle, color = semantic.arabicText)
                    }
                    TextButton(
                        onClick = { viewModel.clearFilters() },
                        modifier = Modifier.testTag("sheet_clear_filters_button")
                    ) {
                        Text("Reset", color = colors.secondary)
                    }
                }

                HorizontalDivider(color = semantic.divider)

                Text("Curriculum • المنهج", style = grammarTypo.chipEn, color = colors.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCurriculum == "Egyptian Secondary",
                        onClick = {
                            viewModel.setCurriculum(
                                if (selectedCurriculum == "Egyptian Secondary") null else "Egyptian Secondary"
                            )
                        },
                        label = { Text("Egyptian Secondary • ثانوية عامة", style = ArabicButtonStyle) }
                    )
                    FilterChip(
                        selected = selectedCurriculum == "British",
                        onClick = {
                            viewModel.setCurriculum(if (selectedCurriculum == "British") null else "British")
                        },
                        label = { Text("British (IGCSE/GCSE)", style = grammarTypo.chipEn) }
                    )
                }

                Text("CEFR Level • المستوى", style = grammarTypo.chipEn, color = colors.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CEFR_LEVELS.forEach { lvl ->
                        FilterChip(
                            selected = selectedLevel == lvl,
                            onClick = { viewModel.setLevel(if (selectedLevel == lvl) null else lvl) },
                            label = { Text(lvl, style = grammarTypo.chipEn) },
                            modifier = Modifier.testTag("filter_level_$lvl")
                        )
                    }
                }

                if (categories.isNotEmpty()) {
                    Text("Category • التصنيف", style = grammarTypo.chipEn, color = colors.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val catAccent = semantic.categoryColorFor(cat)
                            val isSelected = selectedCategory == cat
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.setCategory(if (isSelected) null else cat) },
                                label = {
                                    Text(
                                        text = cat,
                                        style = grammarTypo.chipEn,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = colors.surfaceVariant,
                                    labelColor = catAccent,
                                    selectedContainerColor = catAccent,
                                    selectedLabelColor = semantic.onSectionAccent
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = catAccent,
                                    selectedBorderColor = catAccent
                                ),
                                modifier = Modifier.testTag("filter_category_$cat")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { showFiltersSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sheet_apply_filters_button")
                ) {
                    Text("Show ${lessons.size} Lessons")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
