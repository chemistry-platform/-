package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AdminUserRecord
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.containsArabicScript
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.staggeredFadeSlideIn
import com.example.ui.viewmodel.AdminPanelUiState
import com.example.ui.viewmodel.AdminPanelViewModel
import com.example.ui.viewmodel.AdminUserSort

@Composable
fun AdminPanelScreen(
    viewModel: AdminPanelViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accountSession by viewModel.accountSession.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    LaunchedEffect(accountSession) {
        if (accountSession?.isAdmin != true) {
            onBack()
        }
    }

    AdminPanelScreenContent(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onClearSearch = viewModel::clearSearch,
        onSelectSort = viewModel::setSort,
        onPreviousPage = viewModel::goToPreviousPage,
        onNextPage = viewModel::goToNextPage,
        onPhoneCopied = viewModel::notifyPhoneCopied,
        onDismissCopiedNotice = viewModel::dismissCopiedNotice,
        modifier = modifier
    )
}

@Composable
fun AdminPanelScreenContent(
    state: AdminPanelUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectSort: (AdminUserSort) -> Unit,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onPhoneCopied: (String) -> Unit,
    onDismissCopiedNotice: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val clipboardManager = LocalClipboardManager.current

    val totalCardStyle = semantic.sections.phrasalVerbs
    val searchAccent = semantic.sections.meanings.accent
    val sortStyle = semantic.sections.idioms
    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()
    val animationsEnabled = rememberAnimationsEnabled()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("admin_panel_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        CollapsingHeaderContainer(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            headerState = headerState,
            listState = listState,
            topTag = "admin_floating_top",
            header = {
                // Top bar with Back arrow, title "Admin Panel" + Arabic "لوحة الإدارة", and Refresh
                Surface(
                    color = colors.surface,
                    border = BorderStroke(1.dp, semantic.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("admin_panel_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.onSurface
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "Admin Panel",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.onSurface
                            )
                            Text(
                                text = "لوحة الإدارة",
                                style = ArabicSublineStyle,
                                color = semantic.arabicText
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !state.isLoading,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("admin_panel_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh users",
                                tint = searchAccent
                            )
                        }
                    }
                }
            }
        ) { contentModifier ->
            LazyColumn(
                state = listState,
                modifier = contentModifier.testTag("admin_panel_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Short "Copied" banner
                val copied = state.copiedNotice
                if (copied != null) {
                    item(key = "copied_notice") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_copied_banner"),
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(semantic.borderWidth, semantic.sections.synonyms.accent)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = copied.en,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = semantic.sections.synonyms.accent
                                    )
                                    Text(
                                        text = copied.ar,
                                        style = ArabicSublineStyle,
                                        color = semantic.arabicText
                                    )
                                }
                                IconButton(
                                    onClick = onDismissCopiedNotice,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        tint = semantic.sections.synonyms.accent
                                    )
                                }
                            }
                        }
                    }
                }

                // a) Total registered users at the top in large readable numbers
                item(key = "total_users") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .staggeredFadeSlideIn(0, animationsEnabled)
                            .testTag("admin_total_users_card"),
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(semantic.borderWidth, totalCardStyle.accent)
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
                                    .background(totalCardStyle.accent)
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Registered users",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onSurface
                                    )
                                    Text(
                                        text = "إجمالي المستخدمين المسجلين",
                                        style = ArabicSublineStyle,
                                        color = semantic.arabicText
                                    )
                                }
                                Text(
                                    text = state.totalRegisteredUsers?.toString() ?: "—",
                                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                                    color = totalCardStyle.accent,
                                    modifier = Modifier.testTag("admin_total_users_value")
                                )
                            }
                        }
                    }
                }

                // b) Search bar with clear (X) button
                item(key = "search_bar") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Search users",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurface
                        )
                        Text(
                            text = "ابحث بالاسم أو الهاتف أو تاريخ الميلاد",
                            style = ArabicSublineStyle,
                            color = semantic.arabicText
                        )
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_search_input"),
                            singleLine = true,
                            textStyle = adaptiveInputTextStyle(
                                text = state.searchQuery,
                                color = colors.onSurface,
                                englishStyle = MaterialTheme.typography.bodyLarge,
                                arabicStyle = ArabicBodyStyle
                            ),
                            placeholder = {
                                Text(
                                    text = "Name, phone (+20...), or 1998",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = searchAccent
                                )
                            },
                            trailingIcon = {
                                if (state.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = onClearSearch,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("admin_search_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            tint = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surface,
                                unfocusedContainerColor = colors.surface,
                                focusedBorderColor = searchAccent,
                                unfocusedBorderColor = semantic.divider
                            )
                        )
                    }
                }

                // c) Sort switch: Newest first (default) / Name
                item(key = "sort_switch") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Sort by",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                            Text(
                                text = "الترتيب",
                                style = ArabicSublineStyle,
                                color = semantic.arabicText
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdminUserSort.entries.forEach { sortOption ->
                                val selected = state.sortBy == sortOption
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectSort(sortOption) },
                                    label = {
                                        Column(
                                            modifier = Modifier.padding(vertical = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = sortOption.labelEn,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (selected) sortStyle.accent else colors.onSurface
                                            )
                                            Text(
                                                text = sortOption.labelAr,
                                                style = ArabicButtonStyle,
                                                color = semantic.arabicText
                                            )
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = colors.surface,
                                        selectedContainerColor = colors.surfaceVariant,
                                        selectedLabelColor = sortStyle.accent
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = semantic.divider,
                                        selectedBorderColor = sortStyle.accent
                                    ),
                                    modifier = Modifier.testTag("admin_sort_${sortOption.rpcValue}")
                                )
                            }
                        }
                    }
                }

                if (state.isLoading) {
                    item(key = "loading_notice") {
                        Row(
                            modifier = Modifier.testTag("admin_panel_please_wait"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Please wait",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                            Text(
                                text = "يرجى الانتظار",
                                style = ArabicButtonStyle,
                                color = semantic.arabicText
                            )
                        }
                    }
                }

                val err = state.error
                if (err != null) {
                    item(key = "error_banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_panel_error"),
                            color = colors.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.error)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = err.en,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onErrorContainer
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = err.ar,
                                        style = ArabicBodyStyle,
                                        color = semantic.arabicText,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                if (!state.isLoading && err == null && state.users.isEmpty()) {
                    item(key = "empty_users") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .testTag("admin_empty_users"),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (state.searchQuery.isBlank()) "No registered users yet." else "No matching users found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = if (state.searchQuery.isBlank()) "لا يوجد مستخدمون مسجلون بعد." else "لم يتم العثور على نتائج مطابقة.",
                                    style = ArabicBodyStyle,
                                    color = semantic.arabicText,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = state.users,
                        key = { it.id.ifBlank { it.phoneE164 } }
                    ) { user ->
                        AdminUserCard(
                            user = user,
                            onCopyPhone = { phone ->
                                clipboardManager.setText(AnnotatedString(phone))
                                onPhoneCopied(phone)
                            }
                        )
                    }
                }

                // d) Pagination controls (20 per page)
                item(key = "pagination_footer") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OutlinedButton(
                            onClick = onPreviousPage,
                            enabled = !state.isLoading && state.page > 1,
                            border = BorderStroke(1.dp, semantic.divider),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 56.dp)
                                .testTag("admin_prev_page_button")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Previous", style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                                Text("السابق", style = ArabicButtonStyle, color = semantic.arabicText)
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Page ${state.page} of ${state.totalPages}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurface,
                                modifier = Modifier.testTag("admin_page_indicator")
                            )
                            Text(
                                text = "صفحة ${state.page} من ${state.totalPages} (${state.filteredCount})",
                                style = ArabicSublineStyle,
                                color = semantic.arabicText
                            )
                        }

                        OutlinedButton(
                            onClick = onNextPage,
                            enabled = !state.isLoading && state.page < state.totalPages,
                            border = BorderStroke(1.dp, semantic.divider),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 56.dp)
                                .testTag("admin_next_page_button")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Next", style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                                Text("التالي", style = ArabicButtonStyle, color = semantic.arabicText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUserCard(
    user: AdminUserRecord,
    onCopyPhone: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val phoneStyle = semantic.sections.collocations
    val isBlocked = user.status.equals("blocked", ignoreCase = true)
    val statusStyle = if (isBlocked) semantic.sections.antonyms else semantic.sections.synonyms

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_user_card_${user.phoneE164}"),
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(semantic.borderWidth, semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Full name
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Full name",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = "الاسم الكامل",
                        style = ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                }
                val isArabicUser = containsArabicScript(user.fullName)
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isArabicUser) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = user.fullName,
                        style = adaptiveTextStyle(
                            text = user.fullName,
                            englishStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            arabicStyle = ArabicBodyStyle.copy(fontWeight = FontWeight.SemiBold)
                        ),
                        color = colors.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Phone number (tap-to-copy)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onCopyPhone(user.phoneE164) }
                    .padding(vertical = 4.dp)
                    .testTag("admin_copy_phone_${user.phoneE164}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Phone number (tap to copy)",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = "رقم الهاتف",
                            style = ArabicSublineStyle,
                            color = semantic.arabicText
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = user.phoneE164,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = phoneStyle.accent
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfaceVariant,
                    border = BorderStroke(1.dp, phoneStyle.accent)
                ) {
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelMedium,
                        color = phoneStyle.accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Birth date + Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Birth date",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = "تاريخ الميلاد",
                            style = ArabicSublineStyle,
                            color = semantic.arabicText
                        )
                    }
                    Text(
                        text = user.birthDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Status",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = "الحالة",
                            style = ArabicSublineStyle,
                            color = semantic.arabicText
                        )
                    }
                    Surface(
                        color = statusStyle.accent,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = user.status,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = semantic.onSectionAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Registered at + Last seen
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Registered at",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = "تاريخ التسجيل",
                            style = ArabicSublineStyle,
                            color = semantic.arabicText
                        )
                    }
                    Text(
                        text = formatAdminTimestamp(user.createdAtIso),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Last seen",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = "آخر ظهور",
                            style = ArabicSublineStyle,
                            color = semantic.arabicText
                        )
                    }
                    Text(
                        text = formatAdminTimestamp(user.lastSeenAtIso),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatAdminTimestamp(rawIso: String): String {
    val clean = rawIso.trim()
    if (clean.isEmpty()) return "—"
    return if (clean.length >= 16) {
        clean.substring(0, 16).replace('T', ' ')
    } else {
        clean
    }
}
