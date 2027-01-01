package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.Accent
import com.example.core.AppLanguage
import com.example.core.ArabicTextUtils
import com.example.core.DomainCatalog
import com.example.core.LocalAppLanguage
import com.example.core.tr
import com.example.domain.model.DictionaryDomain
import com.example.domain.model.ExpressionRow
import com.example.domain.model.RelatedTermItem
import com.example.domain.model.TatoebaSentence
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.SectionKind
import com.example.ui.theme.adaptiveTextStyle

private const val RICH_PAGE_SIZE = 10

data class JumpLinkTarget(
    val id: String,
    val labelEn: String,
    val labelAr: String,
    val itemIndex: Int
)

/**
 * Horizontal jump-link bar under the sticky search bar:
 * Meanings | Expressions | Related words | Examples
 */
@Composable
fun WordPageJumpLinksBar(
    targets: List<JumpLinkTarget>,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (targets.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val appLanguage = LocalAppLanguage.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("word_page_jump_links"),
        color = colors.background,
        tonalElevation = 1.dp
    ) {
        Column {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(targets, key = { it.id }) { target ->
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onJump(target.itemIndex) }
                            .testTag("jump_link_${target.id}"),
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, semantic.divider)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tr(appLanguage, target.labelEn, target.labelAr),
                                style = if (appLanguage == AppLanguage.ARABIC) {
                                    ArabicSublineStyle.copy(fontWeight = FontWeight.Medium)
                                } else {
                                    MaterialTheme.typography.labelLarge
                                },
                                color = colors.secondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = semantic.divider, thickness = 1.dp)
        }
    }
}

/**
 * Domain filter bar displaying ONLY non-empty canonical domains with real counts:
 * general, medical, legal, political, media, psychology.
 */
@Composable
fun DomainFilterBar(
    domainCounts: List<Pair<DictionaryDomain, Int>>,
    selectedDomain: DictionaryDomain?,
    onSelectDomain: (DictionaryDomain?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (domainCounts.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val appLanguage = LocalAppLanguage.current
    val totalCount = domainCounts.sumOf { it.second }
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("domain_filter_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "all") {
            FilterChip(
                selected = selectedDomain == null,
                onClick = { onSelectDomain(null) },
                label = {
                    Text(
                        text = tr(appLanguage, "All ($totalCount)", "الكل ($totalCount)"),
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.primaryContainer,
                    selectedLabelColor = colors.primary
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("domain_filter_all")
            )
        }
        items(domainCounts, key = { it.first.key }) { (domain, count) ->
            val selected = selectedDomain == domain
            FilterChip(
                selected = selected,
                onClick = { onSelectDomain(if (selected) null else domain) },
                label = {
                    val label = tr(appLanguage, domain.labelEn, domain.labelAr)
                    Text(
                        text = "$label ($count)",
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.primaryContainer,
                    selectedLabelColor = colors.primary
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("domain_filter_${domain.key}")
            )
        }
    }
}

/**
 * Clean 2-column RTL-aware Expressions table:
 * Source beside Translation, domain tag pill per row (only when tagged),
 * speaker buttons in both columns, paginated.
 */
@Composable
fun ExpressionsTableSection(
    headword: String,
    isArabicHeadword: Boolean,
    expressions: List<ExpressionRow>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    playingKey: String?,
    onSpeak: (text: String, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onTapPhrase: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (expressions.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val appLanguage = LocalAppLanguage.current
    var currentPage by remember(headword, expressions.size) { mutableIntStateOf(0) }
    var showAll by remember(headword, expressions.size) { mutableStateOf(false) }

    val pageCount = ((expressions.size + RICH_PAGE_SIZE - 1) / RICH_PAGE_SIZE).coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, pageCount - 1)
    val visibleRows = if (showAll) {
        expressions
    } else {
        expressions.drop(safePage * RICH_PAGE_SIZE).take(RICH_PAGE_SIZE)
    }

    Box(modifier = modifier.testTag("expressions_table_section")) {
    CollapsibleSectionCard(
        title = "Expressions & Collocations",
        count = expressions.size,
        expanded = expanded,
        onToggle = onToggleExpanded,
        onDoubleCollapse = null,
        sectionKind = SectionKind.COLLOCATIONS
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            // Table header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr(appLanguage, "Expression", "التعبير"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = tr(appLanguage, "Translation", "الترجمة"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = semantic.divider, thickness = 1.dp)

            visibleRows.forEachIndexed { idx, row ->
                val srcIsAr = ArabicTextUtils.containsArabicLetters(row.source) || isArabicHeadword
                val trIsAr = ArabicTextUtils.containsArabicLetters(row.translation)
                val srcKey = "expr_src_${safePage}_${idx}_${row.source.hashCode()}"
                val trKey = "expr_tr_${safePage}_${idx}_${row.translation.hashCode()}"
                val domainEnum = DomainCatalog.domainForExpression(row)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (idx % 2 == 1) colors.surfaceVariant else colors.surface)
                        .clickable { onTapPhrase(row.source) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("expression_row_${safePage * RICH_PAGE_SIZE + idx}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Source cell
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SentenceSpeakerButton(
                            isPlaying = playingKey == srcKey,
                            onClick = {
                                if (playingKey == srcKey) onStopAudio()
                                else onSpeak(row.source, srcKey, if (srcIsAr) Accent.AR else Accent.US)
                            },
                            contentDescription = "Speak expression ${row.source}"
                        )
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (srcIsAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Text(
                                text = row.source,
                                style = adaptiveTextStyle(
                                    row.source,
                                    MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    ArabicBodyStyle.copy(fontWeight = FontWeight.Medium)
                                ),
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Translation cell + optional real domain/source pill
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (trIsAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                            ) {
                                Text(
                                    text = row.translation,
                                    style = adaptiveTextStyle(
                                        row.translation,
                                        MaterialTheme.typography.bodyMedium,
                                        ArabicBodyStyle
                                    ),
                                    color = if (trIsAr) semantic.arabicText else colors.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            SentenceSpeakerButton(
                                isPlaying = playingKey == trKey,
                                onClick = {
                                    if (playingKey == trKey) onStopAudio()
                                    else onSpeak(row.translation, trKey, if (trIsAr) Accent.AR else Accent.US)
                                },
                                contentDescription = "Speak translation ${row.translation}"
                            )
                        }
                        if (domainEnum != null || row.corpusSource.isNotBlank() || row.isMachine) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (domainEnum != null) {
                                    SmallMetaPill(
                                        text = tr(appLanguage, domainEnum.labelEn, domainEnum.labelAr),
                                        accent = colors.secondary
                                    )
                                }
                                if (row.isMachine) {
                                    SmallMetaPill(text = "MT", accent = semantic.cautionHighlight)
                                } else if (row.corpusSource.isNotBlank()) {
                                    SmallMetaPill(text = row.corpusSource, accent = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                if (idx < visibleRows.lastIndex) {
                    HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                }
            }

            if (expressions.size > RICH_PAGE_SIZE) {
                PaginationControlsRow(
                    currentPage = safePage,
                    pageCount = pageCount,
                    showAll = showAll,
                    onPrev = { currentPage = (safePage - 1).coerceAtLeast(0) },
                    onNext = { currentPage = (safePage + 1).coerceAtMost(pageCount - 1) },
                    onToggleShowAll = { showAll = !showAll },
                    testTagPrefix = "expressions"
                )
            }
        }
    }
    }
}

/**
 * Contextual examples section: side-by-side EN/AR pairs on tablet (>= 600dp),
 * stacked on phone. Highlights headword in source and highlights Arabic equivalent
 * ONLY when reliably aligned (`highlightedTarget` non-blank). Paginated.
 */
@Composable
fun ContextualExamplesPaginatedSection(
    headword: String,
    isArabicHeadword: Boolean,
    sentences: List<TatoebaSentence>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    playingKey: String?,
    onSpeak: (text: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (sentences.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val appLanguage = LocalAppLanguage.current
    var currentPage by remember(headword, sentences.size) { mutableIntStateOf(0) }
    var showAll by remember(headword, sentences.size) { mutableStateOf(false) }

    val pageCount = ((sentences.size + RICH_PAGE_SIZE - 1) / RICH_PAGE_SIZE).coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, pageCount - 1)
    val visible = if (showAll) {
        sentences
    } else {
        sentences.drop(safePage * RICH_PAGE_SIZE).take(RICH_PAGE_SIZE)
    }

    Box(modifier = modifier.testTag("contextual_examples_section")) {
    CollapsibleSectionCard(
        title = "Contextual Examples",
        count = sentences.size,
        expanded = expanded,
        onToggle = onToggleExpanded,
        onDoubleCollapse = null,
        sectionKind = SectionKind.EXAMPLES
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            visible.forEachIndexed { idx, sent ->
                val globalIdx = safePage * RICH_PAGE_SIZE + idx
                val enKey = "ctx_en_${globalIdx}_${sent.english.hashCode()}"
                val arKey = "ctx_ar_${globalIdx}_${sent.arabic.hashCode()}"
                val domainEnum = DomainCatalog.domainForExample(sent)

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contextual_example_row_$globalIdx"),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth >= 600.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    ExampleEnglishSide(
                                        english = sent.english,
                                        headword = if (isArabicHeadword) "" else headword,
                                        isPlaying = playingKey == enKey,
                                        onSpeak = {
                                            if (playingKey == enKey) onStopAudio()
                                            else onSpeak(sent.english, sent.audioUrl, enKey, Accent.US)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ExampleArabicSide(
                                        arabic = sent.arabic,
                                        highlightedEquivalent = sent.highlightedTarget.ifBlank {
                                            if (isArabicHeadword) headword else ""
                                        },
                                        isPlaying = playingKey == arKey,
                                        onSpeak = {
                                            if (playingKey == arKey) onStopAudio()
                                            else onSpeak(sent.arabic, null, arKey, Accent.AR)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ExampleEnglishSide(
                                        english = sent.english,
                                        headword = if (isArabicHeadword) "" else headword,
                                        isPlaying = playingKey == enKey,
                                        onSpeak = {
                                            if (playingKey == enKey) onStopAudio()
                                            else onSpeak(sent.english, sent.audioUrl, enKey, Accent.US)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    ExampleArabicSide(
                                        arabic = sent.arabic,
                                        highlightedEquivalent = sent.highlightedTarget.ifBlank {
                                            if (isArabicHeadword) headword else ""
                                        },
                                        isPlaying = playingKey == arKey,
                                        onSpeak = {
                                            if (playingKey == arKey) onStopAudio()
                                            else onSpeak(sent.arabic, null, arKey, Accent.AR)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        // Provenance / Domain / MT metadata pills
                        if (sent.source.isNotBlank() || domainEnum != null || sent.isMachine) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (sent.source.isNotBlank()) {
                                    SmallMetaPill(text = sent.source, accent = colors.onSurfaceVariant)
                                }
                                if (domainEnum != null) {
                                    SmallMetaPill(
                                        text = tr(appLanguage, domainEnum.labelEn, domainEnum.labelAr),
                                        accent = colors.secondary
                                    )
                                }
                                if (sent.isMachine) {
                                    SmallMetaPill(text = tr(appLanguage, "Machine translated", "ترجمة آلية"), accent = semantic.cautionHighlight)
                                }
                            }
                        }
                    }
                }
            }

            if (sentences.size > RICH_PAGE_SIZE) {
                PaginationControlsRow(
                    currentPage = safePage,
                    pageCount = pageCount,
                    showAll = showAll,
                    onPrev = { currentPage = (safePage - 1).coerceAtLeast(0) },
                    onNext = { currentPage = (safePage + 1).coerceAtMost(pageCount - 1) },
                    onToggleShowAll = { showAll = !showAll },
                    testTagPrefix = "examples"
                )
            }
        }
    }
    }
}

@Composable
private fun ExampleEnglishSide(
    english: String,
    headword: String,
    isPlaying: Boolean,
    onSpeak: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Top
    ) {
        SentenceSpeakerButton(
            isPlaying = isPlaying,
            onClick = onSpeak,
            contentDescription = "Listen to English example"
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (headword.isNotBlank()) {
                HighlightedEnglishText(
                    sentence = english,
                    targetWord = headword,
                    highlightColor = colors.primary,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f).padding(top = 10.dp)
                )
            } else {
                Text(
                    text = english,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f).padding(top = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun ExampleArabicSide(
    arabic: String,
    highlightedEquivalent: String,
    isPlaying: Boolean,
    onSpeak: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val annotated = remember(arabic, highlightedEquivalent, colors.primary) {
        buildAnnotatedString {
            if (highlightedEquivalent.isNotBlank()) {
                val start = arabic.indexOf(highlightedEquivalent)
                if (start >= 0) {
                    append(arabic.substring(0, start))
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                            background = colors.primaryContainer
                        )
                    ) {
                        append(arabic.substring(start, start + highlightedEquivalent.length))
                    }
                    append(arabic.substring(start + highlightedEquivalent.length))
                } else {
                    append(arabic)
                }
            } else {
                append(arabic)
            }
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Top
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = annotated,
                style = ArabicBodyStyle,
                color = semantic.arabicText,
                modifier = Modifier.weight(1f).padding(top = 8.dp)
            )
        }
        SentenceSpeakerButton(
            isPlaying = isPlaying,
            onClick = onSpeak,
            contentDescription = "Listen to Arabic example"
        )
    }
}

/**
 * Nearby alphabetical words section (before & after the headword in the dictionary index),
 * each with its short meaning, speaker button, and tappable lookup.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NearbyWordsSectionCard(
    words: List<RelatedTermItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenWord: (String) -> Unit,
    onSpeak: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (words.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    Box(modifier = modifier.testTag("nearby_words_section")) {
    CollapsibleSectionCard(
        title = "Nearby Words",
        count = words.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = null,
        sectionKind = SectionKind.WORD_FAMILY
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            words.forEachIndexed { idx, item ->
                val isAr = ArabicTextUtils.containsArabicLetters(item.term)
                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenWord(item.term) }
                        .testTag("nearby_word_chip_$idx"),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column {
                            Text(
                                text = item.term,
                                style = adaptiveTextStyle(
                                    item.term,
                                    MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    ArabicSublineStyle.copy(fontWeight = FontWeight.Medium)
                                ),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.arabicMeaning.isNotBlank()) {
                                Text(
                                    text = item.arabicMeaning,
                                    style = adaptiveTextStyle(
                                        item.arabicMeaning,
                                        MaterialTheme.typography.labelSmall,
                                        ArabicSublineStyle
                                    ),
                                    color = if (isAr) colors.onSurfaceVariant else semantic.arabicText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onSpeak(item.term) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.VolumeUp,
                                contentDescription = "Pronounce ${item.term}",
                                tint = colors.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * Reusable per-sentence audio playback list for Text Translation and File Translation screens.
 * Each sentence has its own 48dp speaker button; tapping a new sentence stops the previous audio.
 */
@Composable
fun PerSentenceAudioList(
    text: String,
    keyPrefix: String,
    playingKey: String?,
    onSpeakSentence: (sentence: String, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sentences = remember(text) { DomainCatalog.splitIntoSentences(text).take(40) }
    if (sentences.size <= 1) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${keyPrefix}_sentence_audio_list"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = tr(LocalAppLanguage.current, "Listen sentence by sentence", "استمع جملة بجملة"),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
        sentences.forEachIndexed { idx, sentence ->
            val key = "${keyPrefix}_sent_$idx"
            val isAr = ArabicTextUtils.containsArabicLetters(sentence)
            val isPlaying = playingKey == key
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isPlaying) colors.primaryContainer else colors.surfaceVariant,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SentenceSpeakerButton(
                    isPlaying = isPlaying,
                    onClick = {
                        if (isPlaying) onStopAudio()
                        else onSpeakSentence(sentence, key, if (isAr) Accent.AR else Accent.US)
                    },
                    contentDescription = "Play sentence ${idx + 1}",
                    modifier = Modifier.testTag("${keyPrefix}_sent_speaker_$idx")
                )
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = sentence,
                        style = adaptiveTextStyle(sentence, MaterialTheme.typography.bodySmall, ArabicBodyStyle),
                        color = if (isAr) semantic.arabicText else colors.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallMetaPill(
    text: String,
    accent: androidx.compose.ui.graphics.Color
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, accent)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun PaginationControlsRow(
    currentPage: Int,
    pageCount: Int,
    showAll: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShowAll: () -> Unit,
    testTagPrefix: String
) {
    val colors = MaterialTheme.colorScheme
    val appLanguage = LocalAppLanguage.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (!showAll) {
            OutlinedButton(
                onClick = onPrev,
                enabled = currentPage > 0,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("${testTagPrefix}_prev_page")
            ) {
                Text(tr(appLanguage, "Prev", "السابق"), style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = tr(
                    appLanguage,
                    "Page ${currentPage + 1} / $pageCount",
                    "صفحة ${currentPage + 1} / $pageCount"
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onNext,
                enabled = currentPage < pageCount - 1,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("${testTagPrefix}_next_page")
            ) {
                Text(tr(appLanguage, "Next", "التالي"), style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        OutlinedButton(
            onClick = onToggleShowAll,
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("${testTagPrefix}_toggle_all")
        ) {
            Text(
                text = if (showAll) tr(appLanguage, "Paginate", "صفحات") else tr(appLanguage, "Show all", "عرض الكل"),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}
