package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.LocalAppLanguage
import com.example.core.OfflinePackState
import com.example.core.StaticLabels
import com.example.core.tr
import com.example.domain.model.LanguageDirection
import com.example.ui.components.AppIcons
import com.example.ui.components.ChipWrapRow
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.LanguageSwapBar
import com.example.ui.components.NoInternetBanner
import com.example.ui.components.OfflineDictionaryPackBanner
import com.example.ui.components.SectionHeaderWithArabic
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.staggeredFadeSlideIn
import com.example.ui.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenQuickTranslate: (initialQuery: String, isArabicSource: Boolean) -> Unit,
    onOpenTranslation: () -> Unit,
    onOpenFileTranslation: () -> Unit,
    onOpenLanguages: () -> Unit,
    onOpenGrammar: () -> Unit,
    onOpenWord: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val direction by viewModel.languageDirection.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val packState = viewModel.offlinePackState?.collectAsStateWithLifecycle()?.value

    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()
    val animationsEnabled = rememberAnimationsEnabled()

    LaunchedEffect(Unit) {
        viewModel.openWordEvent.collect { targetWord ->
            onOpenWord(targetWord)
        }
    }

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
            onSearchAction = {
                onOpenQuickTranslate("", direction == LanguageDirection.AR_TO_EN)
            },
            searchTag = "home_floating_search",
            topTag = "home_floating_top",
            header = {
                val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isArabicUi) StaticLabels.arabicFor("Almakhzanji Dictionary") else "Almakhzanji Dictionary",
                        style = if (isArabicUi) ArabicSublineStyle else MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground
                    )
                    Text(
                        text = if (isArabicUi) "Almakhzanji Dictionary" else StaticLabels.arabicFor("Almakhzanji Dictionary"),
                        style = if (isArabicUi) MaterialTheme.typography.labelLarge else ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                    Text(
                        text = tr(
                            "Open-Source English–Arabic Dictionary & Translator",
                            "قاموس ومترجم مفتوح المصدر بين الإنجليزية والعربية"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        ) { contentModifier ->
            LazyColumn(
                state = listState,
                modifier = contentModifier,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (packState is OfflinePackState.Downloading ||
                    (!isOnline && ((packState is OfflinePackState.Ready && !packState.isInstalled) ||
                        (packState is OfflinePackState.Paused) ||
                        (packState is OfflinePackState.Error && !packState.isInstalled)))
                ) {
                    item(key = "home_pack_download", contentType = "banner") {
                        OfflineDictionaryPackBanner(
                            isOnline = isOnline,
                            packState = packState,
                            onDownloadClick = { viewModel.requestOfflinePackDownload() }
                        )
                    }
                }

                if (!isOnline) {
                    item(key = "home_offline", contentType = "banner") {
                        NoInternetBanner()
                    }
                }

                // Rounded card containing language switcher & search trigger
                item(key = "home_search", contentType = "search_card") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .staggeredFadeSlideIn(0, animationsEnabled),
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, colors.secondary)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LanguageSwapBar(
                            direction = direction,
                            onSwap = { viewModel.swapLanguages() }
                        )
                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenQuickTranslate("", direction == LanguageDirection.AR_TO_EN)
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                                .testTag("home_search_card"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
                                val arHint = if (direction == LanguageDirection.AR_TO_EN) {
                                    "ابحث عن كلمة أو جملة بالعربية..."
                                } else {
                                    "ابحث عن كلمة أو جملة بالإنجليزية..."
                                }
                                val enHint = if (direction == LanguageDirection.AR_TO_EN) {
                                    "Search an Arabic word or sentence..."
                                } else {
                                    "Search an English word or sentence..."
                                }
                                Text(
                                    text = if (isArabicUi) arHint else enHint,
                                    style = if (isArabicUi) ArabicSublineStyle else MaterialTheme.typography.bodyLarge,
                                    color = if (isArabicUi) semantic.arabicText else colors.onSurfaceVariant
                                )
                                Text(
                                    text = if (isArabicUi) enHint else arHint,
                                    style = if (isArabicUi) MaterialTheme.typography.bodySmall else ArabicSublineStyle,
                                    color = if (isArabicUi) colors.onSurfaceVariant else semantic.arabicText
                                )
                            }
                        }
                    }
                }
            }

            // Functional tool tiles: flat neutral card surface with distinct solid vivid hue accent & 4dp side bar
            item(key = "home_tools_row", contentType = "tools_row") {
                Column(
                    modifier = Modifier.staggeredFadeSlideIn(1, animationsEnabled),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HomeActionTile(
                            title = "Text Translation",
                            arabicTitle = "ترجمة النصوص",
                            subtitle = tr("59 offline languages", "٥٩ لغة دون إنترنت"),
                            icon = AppIcons.Translate,
                            accentColor = semantic.sections.meanings.accent,
                            onClick = onOpenTranslation,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_translation_tile")
                        )
                        HomeActionTile(
                            title = "File Translation",
                            arabicTitle = "ترجمة الملفات",
                            subtitle = tr("PDF • Images • TXT", "PDF • صور • نصوص"),
                            icon = AppIcons.Description,
                            accentColor = semantic.sections.phrasalVerbs.accent,
                            onClick = onOpenFileTranslation,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_files_tile")
                        )
                    }
                    HomeActionTile(
                        title = "Manage Languages & Packs",
                        arabicTitle = "إدارة اللغات وحزم العمل دون إنترنت",
                        subtitle = tr(
                            "Download and update offline translation packs",
                            "تحميل وتحديث حزم الترجمة والعمل دون إنترنت"
                        ),
                        icon = AppIcons.Language,
                        accentColor = semantic.sections.synonyms.accent,
                        onClick = onOpenLanguages,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_languages_tile")
                    )
                    HomeActionTile(
                        title = "Grammar",
                        arabicTitle = "القواعد",
                        subtitle = tr("Explanation • Questions", "شروحات • تدريبات"),
                        icon = AppIcons.Description,
                        accentColor = semantic.sections.verbForms.accent,
                        onClick = onOpenGrammar,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_grammar_tile")
                    )
                }
            }

            // Quick dictionary entry shortcuts (English & Arabic)
            item(key = "home_quick_words", contentType = "quick_chips") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredFadeSlideIn(2, animationsEnabled),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(semantic.borderWidth, semantic.sections.collocations.accent)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeaderWithArabic(
                            englishTitle = "Quick Dictionary Entries",
                            arabicSublineOverride = "مداخل قاموسية سريعة",
                            arabicColorOverride = semantic.sections.collocations.accent,
                            titleColor = semantic.sections.collocations.accent
                        )
                        ChipWrapRow(
                            items = listOf("run", "look after", "resilient", "affect", "كتاب", "حكمة", "سلام"),
                            onChipClick = { word -> viewModel.openWordReady(word) },
                            accentColor = semantic.sections.collocations.accent
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun HomeActionTile(
    title: String,
    arabicTitle: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 112.dp)
            .pressableScale(interactionSource, animationsEnabled)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            ),
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(semantic.borderWidth, accentColor)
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
                    .background(accentColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(5.dp))
                val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
                Text(
                    text = if (isArabicUi) arabicTitle else title,
                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isArabicUi) title else arabicTitle,
                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                    color = accentColor,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = adaptiveTextStyle(subtitle, MaterialTheme.typography.bodySmall, ArabicSublineStyle),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
