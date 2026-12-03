package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.LocalAppLanguage
import com.example.core.tr
import com.example.ui.components.AppIcons
import com.example.ui.components.InteractiveWordChip
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveTextStyle

private data class DiscoverWord(
    val word: String,
    val hintEn: String,
    val hintArabic: String
)

private val curatedWords = listOf(
    DiscoverWord("run", "jog • manage • operate • flow • compete", "يَجْرِي • يُدِيرُ • يَشْتَغِلُ • يَتَرَشَّحُ"),
    DiscoverWord("set", "adjust • determine • group • sunset", "يَضْبُطُ • يُحَدِّدُ • مَجْمُوعَةٌ • غُرُوبٌ"),
    DiscoverWord("eloquent", "fluent • expressive • articulate", "فَصِيحٌ • بَلِيغُ اللِّسَانِ"),
    DiscoverWord("resilient", "adaptable • quick to recover", "مَرِنٌ • سَرِيعُ التَّعَافِي"),
    DiscoverWord("pragmatic", "practical • realistic", "عَمَلِيٌّ • وَاقِعِيٌّ"),
    DiscoverWord("ambiguous", "unclear • open to multiple meanings", "غَامِضٌ • يَحْتَمِلُ أَكْثَرَ مِنْ مَعْنًى")
)

private data class TopicSet(
    val titleEn: String,
    val titleAr: String,
    val words: List<String>
)

private val topicSets = listOf(
    TopicSet("Multi-meaning Verbs", "أَفْعَالٌ مُتَعَدِّدَةُ المَعَانِي", listOf("run", "take", "make", "break", "turn", "get")),
    TopicSet("Business & Technology", "مُفْرَدَاتُ الأَعْمَالِ وَالتِّقْنِيَّةِ", listOf("strategy", "deploy", "scalable", "benchmark", "revenue")),
    TopicSet("Nuanced Adjectives", "صِفَاتٌ دَقِيقَةٌ فِي التَّعْبِيرِ", listOf("subtle", "vivid", "coherent", "profound", "concise"))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    onOpenWord: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val lang = LocalAppLanguage.current
    val isAr = lang == AppLanguage.ARABIC
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = tr("Discover", "اكتشف"),
                        style = if (isAr) ArabicSublineStyle.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineLarge,
                        color = if (isAr) semantic.arabicText else colors.onBackground
                    )
                    Text(
                        text = tr(
                            "Curated words to expand your vocabulary and contextual usage",
                            "كلمات مختارة لتوسيع حصيلتك اللغوية وسياقاتها"
                        ),
                        style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodySmall,
                        color = if (isAr) semantic.arabicText else colors.onSurfaceVariant
                    )
                }
            }

            item {
                val wotdStyle = semantic.sections.collocations
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenWord("run") },
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(semantic.borderWidth, wotdStyle.accent)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Lightbulb,
                                contentDescription = null,
                                tint = wotdStyle.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr("Multi-Context Word of the Day", "كلمة اليوم متعددة السياقات"),
                                style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.labelLarge,
                                color = if (isAr) semantic.arabicText else wotdStyle.accent
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "run",
                                style = MaterialTheme.typography.displayLarge,
                                color = colors.onSurface
                            )
                        }
                        Text(
                            text = tr(
                                "jog; manage; operate; flow; compete — tap to view all meanings and audio examples.",
                                "يجري؛ يدير؛ يشتغل؛ يسيل؛ يترشح — اضغط لاستعراض كافة المعاني والأمثلة الصوتية."
                            ),
                            style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium,
                            color = if (isAr) semantic.arabicText else colors.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Text(
                    text = tr("Suggested Vocabulary", "مفردات مقترحة"),
                    style = if (isAr) ArabicSublineStyle.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineSmall,
                    color = if (isAr) semantic.arabicText else semantic.sections.synonyms.accent
                )
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(semantic.borderWidth, colors.outline)
                ) {
                    val rowAccents = listOf(
                        semantic.sections.meanings.accent,
                        semantic.sections.verbForms.accent,
                        semantic.sections.synonyms.accent,
                        semantic.sections.phrasalVerbs.accent,
                        semantic.sections.idioms.accent,
                        semantic.sections.confusables.accent
                    )
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        curatedWords.forEachIndexed { idx, item ->
                            val rowAccent = rowAccents[idx % rowAccents.size]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenWord(item.word) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (isAr) item.hintArabic else item.hintEn,
                                    style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodySmall,
                                    color = if (isAr) semantic.arabicText else colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = item.word,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = rowAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            topicSets.forEachIndexed { idx, set ->
                item {
                    val topicStyle = when (idx % 3) {
                        0 -> semantic.sections.verbForms
                        1 -> semantic.sections.phrasalVerbs
                        else -> semantic.sections.idioms
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(semantic.borderWidth, topicStyle.accent)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val titleText = tr(lang, set.titleEn, set.titleAr)
                            Text(
                                text = titleText,
                                style = adaptiveTextStyle(titleText, MaterialTheme.typography.headlineSmall, ArabicSublineStyle.copy(fontWeight = FontWeight.Bold)),
                                color = if (isAr) semantic.arabicText else topicStyle.accent
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    set.words.forEach { w ->
                                        InteractiveWordChip(
                                            word = w,
                                            onClick = { onOpenWord(w) }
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
}
