package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.viewmodel.GrammarHomeViewModel

private val CEFR_LEVELS = listOf("A1", "A2", "B1", "B2", "C1", "C2")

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
    val isLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedLevel by viewModel.selectedLevel.collectAsStateWithLifecycle()
    val selectedCurriculum by viewModel.selectedCurriculum.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val lessons by viewModel.lessons.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Explanation (الشرح), 1 = Questions (الأسئلة)
    val keyboardController = LocalSoftwareKeyboardController.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Grammar",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground
                    )
                    Text(
                        text = "القواعد — الشرح والأسئلة",
                        style = ArabicSublineStyle,
                        color = semantic.arabicText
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Search Bar with Clear Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("grammar_search_field"),
                    placeholder = {
                        Text(
                            text = "Search English or Arabic (e.g. if, لو, passive, شرط)...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = colors.secondary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.updateSearchQuery("") },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("grammar_search_clear")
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
                        text = searchQuery,
                        color = colors.onSurface,
                        englishStyle = MaterialTheme.typography.bodyLarge,
                        arabicStyle = ArabicBodyStyle
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedBorderColor = colors.secondary,
                        unfocusedBorderColor = semantic.divider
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
                    )
                )
            }

            // Tabs: Explanation vs Questions
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = colors.surface,
                contentColor = colors.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Explanation", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            Text("الشرح", style = ArabicButtonStyle, color = semantic.arabicText, maxLines = 1)
                        }
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 56.dp)
                        .testTag("tab_explanation")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Questions", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            Text("الأسئلة", style = ArabicButtonStyle, color = semantic.arabicText, maxLines = 1)
                        }
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 56.dp)
                        .testTag("tab_questions")
                )
            }

            // Filter Chips: Curriculum & Levels
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "curr_eg") {
                    FilterChip(
                        selected = selectedCurriculum == "Egyptian Secondary",
                        onClick = {
                            viewModel.setCurriculum(
                                if (selectedCurriculum == "Egyptian Secondary") null else "Egyptian Secondary"
                            )
                        },
                        label = { Text("Egyptian Secondary • ثانوية عامة", style = ArabicButtonStyle) },
                        modifier = Modifier.testTag("filter_curriculum_egypt")
                    )
                }
                item(key = "curr_uk") {
                    FilterChip(
                        selected = selectedCurriculum == "British",
                        onClick = {
                            viewModel.setCurriculum(if (selectedCurriculum == "British") null else "British")
                        },
                        label = { Text("British (IGCSE/GCSE)") },
                        modifier = Modifier.testTag("filter_curriculum_british")
                    )
                }
                items(items = CEFR_LEVELS, key = { "lvl_$it" }) { lvl ->
                    FilterChip(
                        selected = selectedLevel == lvl,
                        onClick = { viewModel.setLevel(if (selectedLevel == lvl) null else lvl) },
                        label = { Text(lvl) },
                        modifier = Modifier.testTag("filter_level_$lvl")
                    )
                }
                if (selectedCurriculum != null || selectedCategory != null || selectedLevel != null || searchQuery.isNotBlank()) {
                    item(key = "clear_filters") {
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.clearFilters() },
                            label = { Text("Clear Filters • إزالة الفلاتر", style = ArabicButtonStyle) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = colors.errorContainer),
                            modifier = Modifier.testTag("filter_clear_all")
                        )
                    }
                }
            }

            // Category Filter Strip
            if (categories.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = categories, key = { "cat_$it" }) { cat ->
                        val catAccent = semantic.categoryColorFor(cat)
                        val isSelected = selectedCategory == cat
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.setCategory(if (isSelected) null else cat) },
                            label = { Text(cat, maxLines = 1, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceVariant,
                                labelColor = colors.onSurface,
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

            if (!isLoaded && lessons.size <= 5) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }
            } else if (lessons.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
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
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("grammar_lesson_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = lessons,
                        key = { it.id },
                        contentType = { "grammar_lesson_card" }
                    ) { lesson ->
                        val questionCount = remember(lesson.id, isLoaded) {
                            viewModel.questionCountForLesson(lesson.id)
                        }
                        val catAccent = semantic.categoryColorFor(lesson.category)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (selectedTab == 0) onOpenLesson(lesson.id)
                                    else onOpenQuestions(lesson.id)
                                }
                                .testTag("grammar_lesson_${lesson.id}"),
                            color = colors.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(semantic.borderWidth, if (semantic.isHighContrast) semantic.divider else catAccent)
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
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colors.onSurface,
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
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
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
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = semantic.onSectionAccent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = lesson.titleAr,
                                        style = ArabicSublineStyle,
                                        color = semantic.arabicText
                                    )
                                    Text(
                                        text = "${lesson.category} • ${lesson.curriculum}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = catAccent
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = lesson.overviewEn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = lesson.overviewAr,
                                        style = ArabicBodyStyle,
                                        color = semantic.arabicText,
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
}
