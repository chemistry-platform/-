package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.Accent
import com.example.core.AppLanguage
import com.example.core.AudioDebugEntry
import com.example.core.LocalAppLanguage
import com.example.core.OfflinePackState
import com.example.core.OfflineVoicePackState
import com.example.core.SearchTraceEvent
import com.example.core.StaticLabels
import com.example.core.UpdateUiState
import com.example.core.tr
import com.example.ui.components.AppIcons
import com.example.ui.components.AudioSpeedSelector
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.SectionHeaderWithArabic
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.SectionKind
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.containsArabicScript
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.respectfulAnimateContentSize
import com.example.ui.theme.staggeredFadeSlideIn
import com.example.ui.viewmodel.MoreViewModel
import java.util.Locale

@Composable
fun MoreScreen(
    viewModel: MoreViewModel,
    onOpenLanguages: () -> Unit,
    onOpenTranslation: () -> Unit,
    onOpenFileTranslation: () -> Unit,
    onOpenToeflIelts: () -> Unit,
    onOpenSourcesCredits: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenWord: (String) -> Unit,
    onOpenAdminPanel: () -> Unit = {},
    onOpenColors: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val cachedCount by viewModel.cachedWordCount.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updateUiState.collectAsStateWithLifecycle()
    val offlinePackState by viewModel.offlinePackState.collectAsStateWithLifecycle()
    val offlineVoicePackState by viewModel.offlineVoicePackState.collectAsStateWithLifecycle()
    val audioDebugHistory by viewModel.audioDebugHistory.collectAsStateWithLifecycle()
    val lastAudioBytes by viewModel.lastAudioNetworkBytes.collectAsStateWithLifecycle()
    val totalAudioBytes by viewModel.totalAudioNetworkBytes.collectAsStateWithLifecycle()
    val searchTraceEvents by viewModel.searchTraceEvents.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val highContrast by viewModel.highContrast.collectAsStateWithLifecycle()
    val audioSpeed by viewModel.audioSpeed.collectAsStateWithLifecycle()
    val sentenceAccent by viewModel.sentenceAccent.collectAsStateWithLifecycle()
    val showArabicTranslations by viewModel.showArabicTranslations.collectAsStateWithLifecycle()
    val literalTranslation by viewModel.literalTranslation.collectAsStateWithLifecycle()
    val showVulgarMeanings by viewModel.showVulgarMeanings.collectAsStateWithLifecycle()
    val autoDownloadPacksOnWifi by viewModel.autoDownloadPacksOnWifi.collectAsStateWithLifecycle()
    val accountSession by viewModel.accountSession.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val showDeleteAccountConfirm by viewModel.showDeleteAccountConfirm.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showAudioDebugDialog by remember { mutableStateOf(false) }
    var showSearchTraceDialog by remember { mutableStateOf(false) }
    var debugTapCount by remember { mutableIntStateOf(0) }

    val onVersionOrHeaderTap = {
        val next = debugTapCount + 1
        if (next >= 5) {
            debugTapCount = 0
            showAudioDebugDialog = true
        } else {
            debugTapCount = next
        }
    }

    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()
    val animationsEnabled = rememberAnimationsEnabled()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        CollapsingHeaderContainer(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            headerState = headerState,
            listState = listState,
            topTag = "more_floating_top",
            header = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onVersionOrHeaderTap() }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("more_settings_header"),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (appLanguage == AppLanguage.ARABIC) {
                        Text(
                            text = StaticLabels.arabicFor("Settings"),
                            style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                            color = colors.onBackground
                        )
                        Text(
                            text = "Settings & More",
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.arabicText
                        )
                    } else {
                        Text(
                            text = "Settings & More",
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.onBackground
                        )
                        Text(
                            text = StaticLabels.arabicFor("Settings"),
                            style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                            color = semantic.arabicText
                        )
                    }
                    Text(
                        text = tr(
                            appLanguage,
                            "Language, theme, Pro Pack, Voice Pack, history, and updates",
                            "اللغة والمظهر والحزمة الاحترافية وحزمة الصوت والسجل والتحديثات"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        ) { contentModifier ->
            LazyColumn(
                state = listState,
                modifier = contentModifier.testTag("more_settings_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

            if (!actionMessage.isNullOrBlank()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("more_action_message_banner"),
                        color = colors.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.secondary)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = actionMessage.orEmpty(),
                                color = colors.onSecondaryContainer,
                                style = adaptiveTextStyle(
                                    text = actionMessage.orEmpty(),
                                    englishStyle = MaterialTheme.typography.bodySmall,
                                    arabicStyle = ArabicBodyStyle
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.dismissActionMessage() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("more_action_message_dismiss")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss message",
                                    tint = colors.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // Account Profile & Controls Card
            accountSession?.let { session ->
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("more_account_card"),
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, semantic.divider)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = "Account",
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                SectionHeaderWithArabic(
                                    englishTitle = "Account",
                                    arabicSublineOverride = StaticLabels.arabicFor("Account"),
                                    titleColor = colors.onSurface
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                                val isArabicName = containsArabicScript(session.fullName)
                                CompositionLocalProvider(
                                    LocalLayoutDirection provides if (isArabicName) LayoutDirection.Rtl else LayoutDirection.Ltr
                                ) {
                                    Text(
                                        text = session.fullName,
                                        style = adaptiveTextStyle(
                                            text = session.fullName,
                                            englishStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                            arabicStyle = ArabicBodyStyle.copy(fontWeight = FontWeight.Medium)
                                        ),
                                        color = colors.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("more_account_full_name")
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Phone number",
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
                                        text = session.phoneE164,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.secondary,
                                        modifier = Modifier.testTag("more_account_phone")
                                    )
                                }
                            }

                            HorizontalDivider(color = semantic.divider)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(onClick = onOpenPrivacyPolicy)
                                    .padding(vertical = 6.dp)
                                    .testTag("more_open_privacy_policy"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Policy,
                                        contentDescription = "Privacy Policy",
                                        tint = colors.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Privacy Policy",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.onSurface
                                        )
                                        Text(
                                            text = StaticLabels.arabicFor("Privacy Policy"),
                                            style = ArabicSublineStyle,
                                            color = semantic.arabicText
                                        )
                                    }
                                }
                                Text(
                                    text = "Open",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.signOut() },
                                    border = BorderStroke(1.dp, semantic.divider),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .testTag("more_sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Logout,
                                        contentDescription = "Sign out",
                                        tint = colors.onSurface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "Sign out",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.onSurface
                                        )
                                        Text(
                                            text = StaticLabels.arabicFor("Sign out"),
                                            style = ArabicButtonStyle,
                                            color = semantic.arabicText
                                        )
                                    }
                                }

                                if (!session.isAdmin) {
                                    OutlinedButton(
                                        onClick = { viewModel.openDeleteAccountConfirm() },
                                        border = BorderStroke(1.dp, colors.error),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 56.dp)
                                            .testTag("more_delete_account_button")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.DeleteOutline,
                                            contentDescription = "Delete my account",
                                            tint = colors.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "Delete my account",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.error,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = StaticLabels.arabicFor("Delete my account"),
                                                style = ArabicButtonStyle,
                                                color = semantic.arabicText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Admin Panel Settings row (visible ONLY in an admin session; opens full separate screen)
            if (accountSession?.isAdmin == true) {
                item(key = "admin_panel_settings_row") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenAdminPanel)
                            .testTag("more_open_admin_panel"),
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, semantic.divider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Policy,
                                    contentDescription = "Admin Panel",
                                    tint = semantic.sections.styleFor(SectionKind.IDIOMS).accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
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
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // App Language Switcher
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Language,
                                contentDescription = "App Language",
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            SectionHeaderWithArabic(
                                englishTitle = "App Language",
                                arabicSublineOverride = "لغة التطبيق",
                                titleColor = colors.onSurface
                            )
                        }
                        Text(
                            text = tr(
                                appLanguage,
                                "Choose default helper language preference",
                                "اختر لغة الواجهة الافتراضية للتطبيق"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = appLanguage == AppLanguage.ENGLISH,
                                onClick = { viewModel.setAppLanguage(AppLanguage.ENGLISH) },
                                label = {
                                    Text(text = tr(appLanguage, "English", "الإنجليزية"), style = MaterialTheme.typography.labelMedium)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = colors.primary
                                ),
                                modifier = Modifier.testTag("app_lang_en")
                            )
                            FilterChip(
                                selected = appLanguage == AppLanguage.ARABIC,
                                onClick = { viewModel.setAppLanguage(AppLanguage.ARABIC) },
                                label = {
                                    Text(text = tr(appLanguage, "Arabic", "العربية"), style = MaterialTheme.typography.labelMedium)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = colors.primary
                                ),
                                modifier = Modifier.testTag("app_lang_ar")
                            )
                        }
                    }
                }
            }

            // Theme Switcher (Dark / Light / System)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Palette,
                                contentDescription = tr(appLanguage, "Appearance", "المظهر"),
                                tint = colors.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            SectionHeaderWithArabic(
                                englishTitle = "Appearance",
                                arabicSublineOverride = "المظهر",
                                titleColor = colors.onSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = mode == themeMode
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = {
                                        Text(
                                            text = mode.labelFor(appLanguage),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primaryContainer,
                                        selectedLabelColor = colors.primary
                                    ),
                                    modifier = Modifier.testTag("theme_${mode.key}")
                                )
                            }
                        }

                        HorizontalDivider(color = semantic.divider)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { viewModel.setHighContrast(!highContrast) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val isArabicUi = appLanguage == AppLanguage.ARABIC
                                Text(
                                    text = if (isArabicUi) "التباين العالي" else "High contrast",
                                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (isArabicUi) "High contrast" else "التباين العالي",
                                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                                Text(
                                    text = tr(
                                        appLanguage,
                                        "Pure black/white surfaces, 2dp borders & AAA+ text",
                                        "خلفيات سوداء/بيضاء نقية وحدود واضحة وتباين فائق للنصوص"
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = highContrast,
                                onCheckedChange = { viewModel.setHighContrast(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onSecondary,
                                    checkedTrackColor = colors.secondary
                                ),
                                modifier = Modifier.testTag("setting_high_contrast_switch")
                            )
                        }

                        HorizontalDivider(color = semantic.divider)

                        SettingsNavRow(
                            icon = AppIcons.Palette,
                            iconTint = semantic.sections.idioms.accent,
                            title = "Colors",
                            arabicTitle = "الألوان",
                            subtitle = tr(
                                appLanguage,
                                "Customize section colors, saved palettes & contrast",
                                "تخصيص ألوان الأقسام والسمات المحفوظة والتباين"
                            ),
                            onClick = onOpenColors,
                            testTag = "more_open_colors"
                        )
                    }
                }
            }

            // Audio & Translation Settings (includes Literal Translation toggle - OFF by default)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.VolumeUp,
                                contentDescription = "Audio & Translation Settings",
                                tint = colors.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            SectionHeaderWithArabic(
                                englishTitle = "Audio & Translation",
                                arabicSublineOverride = "إعدادات الصوت والترجمة",
                                titleColor = colors.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                val isArabicUi = appLanguage == AppLanguage.ARABIC
                                Text(
                                    text = if (isArabicUi) "سرعة النطق" else "Speech Speed",
                                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (isArabicUi) "Speech Speed" else "سرعة النطق",
                                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                            }
                            AudioSpeedSelector(
                                currentSpeed = audioSpeed,
                                onSelectSpeed = { viewModel.setAudioSpeed(it) }
                            )
                        }

                        HorizontalDivider(color = semantic.divider)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val isArabicUi = appLanguage == AppLanguage.ARABIC
                            Text(
                                text = if (isArabicUi) "لهجة نطق الجمل (US / UK)" else "Sentence Speech Accent",
                                style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface
                            )
                            Text(
                                text = if (isArabicUi) "Sentence Speech Accent" else "لهجة نطق الجمل (US / UK)",
                                style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                                color = semantic.arabicText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = sentenceAccent == Accent.US,
                                    onClick = { viewModel.setSentenceAccent(Accent.US) },
                                    label = {
                                        Text(text = tr(appLanguage, "US English", "إنجليزية أمريكية"), style = MaterialTheme.typography.labelMedium)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primaryContainer,
                                        selectedLabelColor = colors.primary
                                    ),
                                    modifier = Modifier.testTag("accent_pref_us")
                                )
                                FilterChip(
                                    selected = sentenceAccent == Accent.UK,
                                    onClick = { viewModel.setSentenceAccent(Accent.UK) },
                                    label = {
                                        Text(text = tr(appLanguage, "UK English", "إنجليزية بريطانية"), style = MaterialTheme.typography.labelMedium)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primaryContainer,
                                        selectedLabelColor = colors.primary
                                    ),
                                    modifier = Modifier.testTag("accent_pref_uk")
                                )
                            }
                        }

                        HorizontalDivider(color = semantic.divider)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                val isArabicUi = appLanguage == AppLanguage.ARABIC
                                Text(
                                    text = if (isArabicUi) "إظهار المعاني والترجمات أسفل كل تعريف ومثال" else "Show Translations",
                                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (isArabicUi) "Show Translations" else "إظهار المعاني والترجمات أسفل كل تعريف ومثال",
                                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                            }
                            Switch(
                                checked = showArabicTranslations,
                                onCheckedChange = { viewModel.setShowArabicTranslations(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                                modifier = Modifier.testTag("setting_show_arabic_switch")
                            )
                        }

                        HorizontalDivider(color = semantic.divider)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                val isArabicUi = appLanguage == AppLanguage.ARABIC
                                val arLit = StaticLabels.arabicFor("Literal Translation")
                                Text(
                                    text = if (isArabicUi) arLit else "Literal Translation",
                                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (isArabicUi) "Literal Translation" else arLit,
                                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                                Text(
                                    text = tr(
                                        appLanguage,
                                        "Word-by-word instead of contextual translation (default OFF)",
                                        "ترجمة حرفية كلمة بكلمة بدلاً من السياقية (معطّلة افتراضياً)"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = literalTranslation,
                                onCheckedChange = { viewModel.setLiteralTranslation(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                                modifier = Modifier.testTag("setting_literal_translation_switch")
                            )
                        }

                        HorizontalDivider(color = semantic.divider)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                val isArabicUi = appLanguage == AppLanguage.ARABIC
                                val arVulgar = StaticLabels.arabicFor("Show vulgar and offensive meanings")
                                Text(
                                    text = if (isArabicUi) arVulgar else "Show vulgar and offensive meanings",
                                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (isArabicUi) "Show vulgar and offensive meanings" else arVulgar,
                                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                                Text(
                                    text = tr(
                                        appLanguage,
                                        "Hidden by default for safer reading (default OFF)",
                                        "مخفية افتراضياً لقراءة أكثر أماناً (معطّلة افتراضياً)"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = showVulgarMeanings,
                                onCheckedChange = { viewModel.setShowVulgarMeanings(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                                modifier = Modifier.testTag("setting_show_vulgar_switch")
                            )
                        }
                    }
                }
            }

            // Gemini API Key Settings (user-provided free-tier key, encrypted locally; separate from Account/Sign-In)
            item(key = "gemini_api_key_settings") {
                GeminiApiKeySettingsCard(appLanguage = appLanguage)
            }

            // Tools navigation
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column {
                        SettingsNavRow(
                            icon = AppIcons.Language,
                            iconTint = semantic.accentAt(0),
                            title = "Languages",
                            arabicTitle = "اللغات",
                            subtitle = tr(
                                appLanguage,
                                "Download and manage offline ML Kit language packs",
                                "تحميل وإدارة حزم اللغات للعمل دون إنترنت"
                            ),
                            onClick = onOpenLanguages,
                            testTag = "more_open_languages"
                        )
                        HorizontalDivider(color = semantic.divider)
                        SettingsNavRow(
                            icon = AppIcons.Translate,
                            iconTint = semantic.accentAt(1),
                            title = "Text Translation",
                            arabicTitle = "ترجمة النصوص",
                            subtitle = tr(
                                appLanguage,
                                "Translate sentences and long text offline",
                                "ترجمة الجمل والنصوص الطويلة دون إنترنت"
                            ),
                            onClick = onOpenTranslation,
                            testTag = "more_open_translation"
                        )
                        HorizontalDivider(color = semantic.divider)
                        SettingsNavRow(
                            icon = AppIcons.Description,
                            iconTint = semantic.accentAt(2),
                            title = "File Translation",
                            arabicTitle = "ترجمة الملفات",
                            subtitle = tr(
                                appLanguage,
                                "PDF • Images • TXT with page-by-page OCR",
                                "ملفات PDF والصور والنصوص مع قراءة ضوئية صفحة بصفحة"
                            ),
                            onClick = onOpenFileTranslation,
                            testTag = "more_open_file_translation"
                        )
                        HorizontalDivider(color = semantic.divider)
                        SettingsNavRow(
                            icon = AppIcons.Lightbulb,
                            iconTint = semantic.accentAt(3),
                            title = "TOEFL & IELTS",
                            arabicTitle = "التوفل والآيلتس",
                            subtitle = tr(
                                appLanguage,
                                "Exam guide and Academic Word List (AWL)",
                                "دليل الاختبارين وقائمة الكلمات الأكاديمية (AWL)"
                            ),
                            onClick = onOpenToeflIelts,
                            testTag = "more_open_toefl_ielts"
                        )
                    }
                }
            }

            // Item 2: Pro Pack (Offline Dictionary Pack with Pause/Resume & Check Updates)
            item {
                ProPackCard(
                    state = offlinePackState,
                    autoDownloadOnWifi = autoDownloadPacksOnWifi,
                    onToggleAutoDownloadOnWifi = { viewModel.setAutoDownloadPacksOnWifi(it) },
                    onDownload = { viewModel.startOfflinePackDownload() },
                    onPause = { viewModel.pauseOfflinePackDownload() },
                    onCheckUpdates = { viewModel.checkOfflinePackForUpdates() },
                    onCancel = { viewModel.cancelOfflinePackDownload() },
                    onDelete = { viewModel.deleteOfflinePack() }
                )
            }

            // Item 4: Optional Offline Voice Pack (~30 MB, top 5,000 English words US/UK Kokoro .opus)
            item {
                OfflineVoicePackCard(
                    state = offlineVoicePackState,
                    onDownload = { viewModel.startVoicePackDownload() },
                    onPause = { viewModel.pauseVoicePackDownload() },
                    onDelete = { viewModel.deleteVoicePack() }
                )
            }

            // App Self-Update Card
            item {
                val isChecking = updateUiState is UpdateUiState.Checking
                val updateStatusText = (updateUiState as? UpdateUiState.Message)?.text
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.SystemUpdate,
                                    contentDescription = "App Update",
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                SectionHeaderWithArabic(
                                    englishTitle = "App Update",
                                    arabicSublineOverride = "تحديث التطبيق",
                                    titleColor = colors.onSurface
                                )
                            }
                            if (!updateStatusText.isNullOrBlank()) {
                                Text(
                                    text = updateStatusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondary,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .testTag("update_status_message")
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { viewModel.checkForUpdateNow() },
                            enabled = !isChecking,
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier.testTag("check_update_button")
                        ) {
                            Text(
                                text = if (isChecking) {
                                    tr(appLanguage, "Checking...", "جارٍ التحقق...")
                                } else {
                                    tr(appLanguage, "Check Updates", "التحقق من التحديثات")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurface
                            )
                        }
                    }
                }
            }

            // Search History Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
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
                                    contentDescription = tr(appLanguage, "Search History", "سجل البحث"),
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                SectionHeaderWithArabic(
                                    englishTitle = "History",
                                    count = recentHistory.size,
                                    titleColor = colors.onSurface
                                )
                            }
                            if (recentHistory.isNotEmpty()) {
                                TextButton(
                                    onClick = { showClearHistoryDialog = true },
                                    modifier = Modifier.testTag("more_clear_history_button")
                                ) {
                                    Text(
                                        text = tr(appLanguage, "Clear", "مسح"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.primary
                                    )
                                }
                            }
                        }

                        if (recentHistory.isEmpty()) {
                            Text(
                                text = tr(appLanguage, "Search history is empty.", "سجل البحث فارغ."),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        } else {
                            recentHistory.take(15).forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenWord(item.resolvedEnglishWord) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val isArabicHistory = containsArabicScript(item.displayQuery)
                                    CompositionLocalProvider(
                                        LocalLayoutDirection provides if (isArabicHistory) LayoutDirection.Rtl else LayoutDirection.Ltr
                                    ) {
                                        Text(
                                            text = item.displayQuery,
                                            style = adaptiveTextStyle(
                                                text = item.displayQuery,
                                                englishStyle = MaterialTheme.typography.bodyMedium,
                                                arabicStyle = ArabicBodyStyle
                                            ),
                                            color = if (isArabicHistory) colors.onSurface else colors.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteHistoryItem(item.queryKey) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Delete",
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                if (idx < recentHistory.take(15).lastIndex) {
                                    HorizontalDivider(color = semantic.divider)
                                }
                            }
                        }
                    }
                }
            }

            // Local Cache Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = AppIcons.Storage,
                                contentDescription = "Dictionary Cache",
                                tint = colors.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                SectionHeaderWithArabic(
                                    englishTitle = "Saved Entries",
                                    arabicSublineOverride = "الكلمات المحفوظة في الجهاز",
                                    titleColor = colors.onSurface
                                )
                                Text(
                                    text = tr(
                                        appLanguage,
                                        "$cachedCount entries stored locally",
                                        "$cachedCount مدخل مخزن محلياً"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearCache() },
                            border = BorderStroke(1.dp, semantic.divider)
                        ) {
                            Icon(
                                imageVector = AppIcons.DeleteOutline,
                                contentDescription = tr(appLanguage, "Clear", "مسح"),
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr(appLanguage, "Clear", "مسح"), color = colors.onSurface)
                        }
                    }
                }
            }

            // Sources & Licenses Screen Trigger
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSourcesCredits)
                        .testTag("more_open_sources"),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = tr(appLanguage, "Sources & Licenses", "المصادر والتراخيص"),
                                tint = colors.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                SectionHeaderWithArabic(
                                    englishTitle = "Sources & Licenses",
                                    titleColor = colors.onSurface
                                )
                                Text(
                                    text = "Wiktionary, FreeDict, Lingua Libre, Kokoro-82M, Tatoeba & WordNet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                        Text(tr(appLanguage, "Open", "فتح"), color = colors.secondary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Diagnostics: Search Trace
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    SettingsNavRow(
                        icon = Icons.Rounded.Info,
                        iconTint = colors.secondary,
                        title = "Search trace",
                        arabicTitle = StaticLabels.arabicFor("search trace"),
                        subtitle = tr(
                            appLanguage,
                            "Last ${searchTraceEvents.size} search & state transitions",
                            "آخر ${searchTraceEvents.size} عمليات بحث وانتقال"
                        ),
                        onClick = { showSearchTraceDialog = true },
                        testTag = "more_search_trace_button"
                    )
                }
            }

            // Version footer (tap 5x to open Audio Debug Dialog)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onVersionOrHeaderTap() }
                        .padding(vertical = 8.dp)
                        .testTag("more_version_footer"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Almakhzanji Dictionary v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = colors.surface,
            title = { Text(tr(appLanguage, "Clear History", "مسح السجل"), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(tr(appLanguage, "Clear your entire search history?", "هل تريد مسح سجل البحث بالكامل؟"), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearHistory()
                    showClearHistoryDialog = false
                }) {
                    Text(tr(appLanguage, "Clear", "مسح"), color = colors.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(tr(appLanguage, "Cancel", "إلغاء"), color = colors.onSurfaceVariant)
                }
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteAccountConfirm() },
            containerColor = colors.surface,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Delete my account",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.error
                    )
                    Text(
                        text = StaticLabels.arabicFor("Delete my account"),
                        style = ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This will permanently delete your account from the server and erase your local session and saved app data. You will need to register again to use the app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = "سيتم حذف حسابك نهائياً من الخادم ومسح الجلسة والبيانات المحفوظة على جهازك. ستحتاج إلى التسجيل مجدداً لاستخدام التطبيق.",
                            style = ArabicBodyStyle,
                            color = semantic.arabicText,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (isDeletingAccount) {
                        Row(
                            modifier = Modifier.testTag("delete_account_wait_text"),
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
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmDeleteAccount() },
                    enabled = !isDeletingAccount,
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    if (isDeletingAccount) {
                        Text("Please wait", color = colors.error)
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Delete", color = colors.error)
                            Text("حذف", style = ArabicButtonStyle, color = semantic.arabicText)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissDeleteAccountConfirm() },
                    enabled = !isDeletingAccount,
                    modifier = Modifier.testTag("cancel_delete_account_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Cancel", color = colors.onSurfaceVariant)
                        Text("إلغاء", style = ArabicButtonStyle, color = semantic.arabicText)
                    }
                }
            }
        )
    }

    if (showAudioDebugDialog) {
        AudioDebugDialog(
            entries = audioDebugHistory,
            lastAudioBytes = lastAudioBytes,
            totalAudioBytes = totalAudioBytes,
            onDismiss = { showAudioDebugDialog = false }
        )
    }

    if (showSearchTraceDialog) {
        SearchTraceDialog(
            events = searchTraceEvents,
            dumpText = viewModel.dumpSearchTraceText(),
            onClear = { viewModel.clearSearchTrace() },
            onDismiss = { showSearchTraceDialog = false }
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    arabicTitle: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val appLanguage = LocalAppLanguage.current
    val isArabicUi = appLanguage == AppLanguage.ARABIC
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (isArabicUi) arabicTitle else title,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = if (isArabicUi) arabicTitle else title,
                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface
                )
                Text(
                    text = if (isArabicUi) title else arabicTitle,
                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                    color = semantic.arabicText
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        Text(tr(appLanguage, "Open", "فتح"), color = colors.secondary, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ProPackCard(
    state: OfflinePackState,
    autoDownloadOnWifi: Boolean,
    onToggleAutoDownloadOnWifi: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCheckUpdates: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .respectfulAnimateContentSize(animationsEnabled),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.CloudDownload,
                    contentDescription = "Pro Pack",
                    tint = colors.secondary,
                    modifier = Modifier.size(20.dp)
                )
                SectionHeaderWithArabic(
                    englishTitle = "Pro Pack",
                    titleColor = colors.onSurface
                )
            }
            val appLanguage = LocalAppLanguage.current
            Text(
                text = tr(
                    appLanguage,
                    "Full offline EN↔AR dictionary, reverse meanings, idioms, and phrasal verbs.",
                    "قاموس كامل دون إنترنت بين الإنجليزية والعربية مع المعاني العكسية والتعبيرات والأفعال المركبة."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )

            when (state) {
                is OfflinePackState.Ready -> {
                    Text(
                        text = if (state.isInstalled) {
                            tr(
                                appLanguage,
                                "Installed (${state.wordCount} words • ${formatBytes(state.diskSizeBytes)})",
                                "مثبتة (${state.wordCount} كلمة • ${formatBytes(state.diskSizeBytes)})"
                            )
                        } else {
                            tr(appLanguage, "Not installed", "غير مثبتة")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isInstalled) colors.secondary else colors.onSurfaceVariant
                    )
                    val metaParts = if (state.isInstalled) {
                        listOfNotNull(
                            tr(appLanguage, "Schema v${state.schemaVersion}", "إصدار البنية v${state.schemaVersion}"),
                            state.buildId.takeIf { it.isNotBlank() },
                            state.generatedAt.takeIf { it.isNotBlank() }
                        )
                    } else {
                        listOf(
                            tr(
                                appLanguage,
                                "Schema v${com.example.core.OfflinePackManager.REQUIRED_PACK_SCHEMA_VERSION} • Ready to download",
                                "إصدار البنية v${com.example.core.OfflinePackManager.REQUIRED_PACK_SCHEMA_VERSION} • جاهز للتحميل"
                            )
                        )
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isOutdated) colors.error else colors.onSurfaceVariant,
                        modifier = Modifier.testTag("pro_pack_schema_info")
                    )
                    if (!state.updateCheckedMessage.isNullOrBlank()) {
                        Text(
                            text = state.updateCheckedMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isOutdated) colors.error else colors.secondary,
                            modifier = Modifier.testTag("pro_pack_update_message")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.secondary,
                                contentColor = colors.onSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_offline_pack_button")
                        ) {
                            Text(
                                text = when {
                                    state.updateAvailable -> tr(appLanguage, "Update Pack", "تحديث الحزمة")
                                    state.isInstalled -> tr(appLanguage, "Reinstall", "إعادة التثبيت")
                                    else -> tr(appLanguage, "Download", "تحميل")
                                }
                            )
                        }
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier.testTag("check_offline_pack_updates_button")
                        ) {
                            Text(tr(appLanguage, "Check Updates", "التحقق من التحديثات"), color = colors.onSurface)
                        }
                        if (state.isInstalled) {
                            OutlinedButton(
                                onClick = onDelete,
                                border = BorderStroke(1.dp, semantic.divider),
                                modifier = Modifier.testTag("delete_offline_pack_button")
                            ) {
                                Text(tr(appLanguage, "Delete", "حذف"), color = colors.primary)
                            }
                        }
                    }
                }

                is OfflinePackState.Downloading -> {
                    Text(
                        text = state.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary
                    )
                    if (state.indeterminate) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.secondary,
                            trackColor = semantic.divider
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.secondary,
                            trackColor = semantic.divider
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPause,
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pause_offline_pack_button")
                        ) {
                            Text("Pause", color = colors.secondary)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cancel_offline_pack_button")
                        ) {
                            Text("Cancel", color = colors.primary)
                        }
                    }
                }

                is OfflinePackState.Paused -> {
                    Text(
                        text = "Paused at ${(state.progress * 100).toInt()}% (${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary
                    )
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.secondary,
                        trackColor = semantic.divider
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("resume_offline_pack_button")
                        ) {
                            Text("Resume")
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = colors.onSurface)
                        }
                    }
                }

                is OfflinePackState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.secondary,
                                contentColor = colors.onSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Retry")
                        }
                        if (state.isInstalled) {
                            OutlinedButton(
                                onClick = onDelete,
                                border = BorderStroke(1.dp, semantic.divider),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete", color = colors.onSurface)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = semantic.divider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Auto-download Pro Pack on Wi-Fi",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface
                    )
                    Text(
                        text = "التحميل والتحديث التلقائي للحزمة الاحترافية عبر الواي فاي",
                        style = ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                }
                Switch(
                    checked = autoDownloadOnWifi,
                    onCheckedChange = onToggleAutoDownloadOnWifi,
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.secondary),
                    modifier = Modifier.testTag("pro_pack_auto_wifi_switch")
                )
            }
        }
    }
}

@Composable
private fun OfflineVoicePackCard(
    state: OfflineVoicePackState,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .respectfulAnimateContentSize(animationsEnabled)
            .testTag("offline_voice_pack_card"),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.VolumeUp,
                    contentDescription = "Offline Voice Pack",
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                SectionHeaderWithArabic(
                    englishTitle = "Offline Voice Pack",
                    titleColor = colors.onSurface
                )
            }
            val appLanguage = LocalAppLanguage.current
            Text(
                text = tr(
                    appLanguage,
                    "Optional ~30 MB pack with US & UK natural voice clips for the top 5,000 English words.",
                    "حزمة اختيارية (~30 MB) تضم نطقاً طبيعياً أمريكياً وبريطانياً لأشهر 5,000 كلمة إنجليزية."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )

            when (state) {
                is OfflineVoicePackState.Ready -> {
                    Text(
                        text = if (state.isInstalled) {
                            tr(
                                appLanguage,
                                "Installed (${state.clipCount} clips • ${formatBytes(state.diskSizeBytes)})",
                                "مثبتة (${state.clipCount} مقطع • ${formatBytes(state.diskSizeBytes)})"
                            )
                        } else {
                            tr(appLanguage, "Not installed", "غير مثبتة")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isInstalled) colors.secondary else colors.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_voice_pack_button")
                        ) {
                            Text(
                                if (state.isInstalled) {
                                    tr(appLanguage, "Update Voice Pack", "تحديث حزمة الصوت")
                                } else {
                                    tr(appLanguage, "Download (~30 MB)", "تحميل (~30 MB)")
                                }
                            )
                        }
                        if (state.isInstalled) {
                            OutlinedButton(
                                onClick = onDelete,
                                border = BorderStroke(1.dp, semantic.divider),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("delete_voice_pack_button")
                            ) {
                                Text(tr(appLanguage, "Delete", "حذف"), color = colors.onSurface)
                            }
                        }
                    }
                }

                is OfflineVoicePackState.Downloading -> {
                    Text(
                        text = state.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary
                    )
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                        trackColor = semantic.divider
                    )
                    OutlinedButton(
                        onClick = onPause,
                        border = BorderStroke(1.dp, semantic.divider),
                        modifier = Modifier.testTag("pause_voice_pack_button")
                    ) {
                        Text("Pause", color = colors.secondary)
                    }
                }

                is OfflineVoicePackState.Paused -> {
                    Text(
                        text = "Paused at ${(state.progress * 100).toInt()}% (${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary
                    )
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.secondary,
                        trackColor = semantic.divider
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Resume")
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Delete", color = colors.onSurface)
                        }
                    }
                }

                is OfflineVoicePackState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Retry")
                        }
                        if (state.isInstalled) {
                            OutlinedButton(
                                onClick = onDelete,
                                border = BorderStroke(1.dp, semantic.divider),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete", color = colors.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioDebugDialog(
    entries: List<AudioDebugEntry>,
    lastAudioBytes: Long,
    totalAudioBytes: Long,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column {
                Text("Audio Source Debug (Last 20)", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Last: ${formatBytes(lastAudioBytes)} • Total session: ${formatBytes(totalAudioBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        },
        text = {
            if (entries.isEmpty()) {
                Text(
                    text = "No pronunciations played yet in this session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries) { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${entry.queryWord} (${entry.accent.code.uppercase()})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onSurface
                                )
                                Text(
                                    text = "${entry.sourceKind.label} • ${formatBytes(entry.networkBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondary
                                )
                            }
                            if (entry.detail.isNotBlank()) {
                                Text(
                                    text = entry.detail,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider(color = semantic.divider)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = colors.primary)
            }
        }
    )
}

@Composable
private fun SearchTraceDialog(
    events: List<SearchTraceEvent>,
    dumpText: String,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val clipboard = LocalClipboardManager.current
    var copiedFeedback by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        modifier = Modifier.testTag("search_trace_dialog"),
        title = {
            Column {
                Text("Search trace (Last ${events.size})", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = StaticLabels.arabicFor("search trace"),
                    style = ArabicSublineStyle,
                    color = semantic.arabicText
                )
            }
        },
        text = {
            if (events.isEmpty()) {
                Text(
                    text = "No search trace events recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .testTag("search_trace_list"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(events) { ev ->
                        Text(
                            text = ev.formattedLine(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = colors.onSurface
                        )
                        HorizontalDivider(color = semantic.divider)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(dumpText))
                        copiedFeedback = true
                    },
                    modifier = Modifier.testTag("search_trace_copy")
                ) {
                    Text(if (copiedFeedback) "Copied" else "Copy", color = colors.secondary)
                }
                TextButton(
                    onClick = {
                        copiedFeedback = false
                        onClear()
                    },
                    modifier = Modifier.testTag("search_trace_clear")
                ) {
                    Text("Clear", color = colors.error)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("search_trace_close")
                ) {
                    Text("Close", color = colors.primary)
                }
            }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    }
}
