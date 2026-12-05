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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AudioPlayerManager
import com.example.domain.model.GrammarQuestion
import com.example.ui.components.SentenceSpeakerButton
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.theme.adaptiveTextStyle

@Composable
fun GrammarQuestionsScreen(
    questions: List<GrammarQuestion>,
    lessonTitle: String,
    category: String = "",
    audioManager: AudioPlayerManager? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val categoryAccent = remember(category, semantic) {
        if (category.isNotBlank()) semantic.categoryColorFor(category) else semantic.sections.meanings.accent
    }
    val playingKeyState = audioManager?.playingKey?.collectAsStateWithLifecycle()
    val playingKey = playingKeyState?.value
    fun speakToggle(key: String, text: String) {
        val manager = audioManager ?: return
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        if (playingKey == key) {
            manager.stopPlayback()
        } else {
            manager.playSentenceAudio(sentence = cleaned, audioUrl = null, key = key)
        }
    }
    val selectedAnswers = remember(questions) { mutableStateMapOf<String, String>() }
    val submittedMap = remember(questions) { mutableStateMapOf<String, Boolean>() }

    fun normalizeAnswer(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    val correctCount = questions.count { q ->
        submittedMap[q.id] == true &&
            normalizeAnswer(selectedAnswers[q.id].orEmpty()) == normalizeAnswer(q.correctAnswer)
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
                        .testTag("grammar_quiz_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onBackground
                    )
                }
                Text(
                    text = "Quiz: $lessonTitle",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = categoryAccent,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$correctCount / ${questions.size}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = semantic.onSectionAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (submittedMap.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            selectedAnswers.clear()
                            submittedMap.clear()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("grammar_quiz_reset")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset Quiz",
                            tint = colors.secondary
                        )
                    }
                }
            }

            if (questions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No questions available for this lesson yet.",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = "لا توجد أسئلة متاحة لهذا الدرس حالياً.",
                            style = ArabicBodyStyle,
                            color = semantic.arabicText
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("grammar_questions_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(
                        items = questions,
                        key = { _, q -> q.id }
                    ) { index, question ->
                        val selected = selectedAnswers[question.id].orEmpty()
                        val isSubmitted = submittedMap[question.id] == true
                        val isCorrect = isSubmitted &&
                            normalizeAnswer(selected) == normalizeAnswer(question.correctAnswer)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grammar_question_card_${question.id}"),
                            color = colors.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    !isSubmitted -> semantic.divider
                                    isCorrect -> semantic.correctGreen
                                    else -> semantic.wrongRed
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Question ${index + 1} • ${question.questionType}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.secondary
                                    )
                                    Surface(
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = question.curriculumTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = question.promptEn,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (audioManager != null) {
                                        val promptKey = "gq_prompt_${question.id}"
                                        SentenceSpeakerButton(
                                            isPlaying = playingKey == promptKey,
                                            onClick = { speakToggle(promptKey, question.promptEn) },
                                            contentDescription = "Listen to question",
                                            modifier = Modifier.testTag("grammar_q_prompt_speak_${question.id}")
                                        )
                                    }
                                }
                                Text(
                                    text = question.promptAr,
                                    style = ArabicBodyStyle,
                                    color = semantic.arabicText
                                )

                                HorizontalDivider(color = semantic.divider, thickness = 1.dp)

                                if (question.options.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        question.options.forEachIndexed { optIdx, option ->
                                            val isOptionSelected = selected == option
                                            val isOptionCorrect =
                                                normalizeAnswer(option) == normalizeAnswer(question.correctAnswer)
                                            val optionColor = when {
                                                !isSubmitted -> if (isOptionSelected) colors.primaryContainer else colors.surfaceVariant
                                                isOptionCorrect -> semantic.correctGreenContainer
                                                isOptionSelected -> semantic.wrongRedContainer
                                                else -> colors.surfaceVariant
                                            }
                                            val optionBorder = when {
                                                !isSubmitted -> if (isOptionSelected) categoryAccent else semantic.divider
                                                isOptionCorrect -> semantic.correctGreen
                                                isOptionSelected -> semantic.wrongRed
                                                else -> semantic.divider
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(!isSubmitted) {
                                                        selectedAnswers[question.id] = option
                                                    }
                                                    .testTag("grammar_option_${question.id}_$optIdx"),
                                                color = optionColor,
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, optionBorder)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = option,
                                                        style = adaptiveTextStyle(option, MaterialTheme.typography.bodyMedium, ArabicBodyStyle),
                                                        color = colors.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (isSubmitted && isOptionCorrect) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "Correct",
                                                            tint = semantic.correctGreen,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    } else if (isSubmitted && isOptionSelected && !isCorrect) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = "Wrong",
                                                            tint = semantic.wrongRed,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = selected,
                                        onValueChange = { if (!isSubmitted) selectedAnswers[question.id] = it },
                                        enabled = !isSubmitted,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("grammar_answer_input_${question.id}"),
                                        placeholder = { Text("Type your answer...") },
                                        textStyle = adaptiveInputTextStyle(
                                            text = selected,
                                            color = colors.onSurface,
                                            englishStyle = MaterialTheme.typography.bodyMedium,
                                            arabicStyle = ArabicBodyStyle
                                        ),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }

                                if (!isSubmitted && selected.isNotBlank()) {
                                    Button(
                                        onClick = { submittedMap[question.id] = true },
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("grammar_submit_${question.id}")
                                    ) {
                                        Text("Submit Answer")
                                    }
                                }

                                if (isSubmitted) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val expText = if (isCorrect) {
                                        "✓ Correct! ${question.explanationEn}"
                                    } else {
                                        "✗ Correct answer: ${question.correctAnswer}. ${question.explanationEn}"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = expText,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isCorrect) semantic.correctGreen else semantic.wrongRed,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (audioManager != null) {
                                            val expKey = "gq_exp_${question.id}"
                                            SentenceSpeakerButton(
                                                isPlaying = playingKey == expKey,
                                                onClick = { speakToggle(expKey, question.explanationEn) },
                                                contentDescription = "Listen to explanation",
                                                modifier = Modifier.testTag("grammar_q_exp_speak_${question.id}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = question.explanationAr,
                                        style = ArabicBodyStyle,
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
}
