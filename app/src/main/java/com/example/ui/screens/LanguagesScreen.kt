package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppLanguage
import com.example.core.LanguagePackInfo
import com.example.core.LocalAppLanguage
import com.example.core.LocalizedLabels
import com.example.core.tr
import com.example.ui.components.AppIcons
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.viewmodel.LanguagesViewModel

@Composable
fun LanguagesScreen(
    viewModel: LanguagesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val pendingCellularCode by viewModel.pendingCellularCode.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val lang = LocalAppLanguage.current
    val isAr = lang == AppLanguage.ARABIC

    val filteredLanguages = remember(languages, searchQuery, lang) {
        val q = searchQuery.trim()
        if (q.isEmpty()) languages
        else languages.filter {
            LocalizedLabels.languageDisplayName(it, lang).contains(q, ignoreCase = true) ||
                it.arabicName.contains(q, ignoreCase = true) ||
                it.nativeName.contains(q, ignoreCase = true) ||
                it.code.contains(q, ignoreCase = true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("languages_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = tr("Back", "رجوع"),
                        tint = colors.onBackground
                    )
                }
                Column {
                    Text(
                        text = tr("Languages", "اللغات"),
                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineMedium,
                        color = if (isAr) semantic.arabicText else colors.onBackground
                    )
                    Text(
                        text = tr(
                            "${languages.size} offline languages available via ML Kit",
                            "${languages.size} لغة متاحة عبر ML Kit بدون اتصال"
                        ),
                        style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodySmall,
                        color = if (isAr) semantic.arabicText else colors.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.onSearchQueryChange(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("languages_search_field"),
                placeholder = {
                    Text(
                        text = tr("Search for a language...", "ابحث عن لغة..."),
                        style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.secondary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("Clear", "مسح"))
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
                    unfocusedBorderColor = colors.outline
                )
            )

            if (!message.isNullOrBlank()) {
                val msgText = message.orEmpty()
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = msgText,
                        style = adaptiveTextStyle(msgText, MaterialTheme.typography.bodySmall, ArabicBodyStyle),
                        color = if (com.example.ui.theme.containsArabicScript(msgText)) semantic.arabicText else colors.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = filteredLanguages,
                    key = { it.code }
                ) { langInfo ->
                    LanguagePackRow(
                        info = langInfo,
                        onDownload = { viewModel.requestDownload(langInfo.code) },
                        onDelete = { viewModel.deleteLanguage(langInfo.code) }
                    )
                }
            }
        }
    }

    if (pendingCellularCode != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCellularDialog() },
            containerColor = colors.surface,
            title = {
                Text(
                    tr("Download over mobile data?", "التحميل عبر بيانات الهاتف؟"),
                    style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineSmall,
                    color = if (isAr) semantic.arabicText else colors.onSurface
                )
            },
            text = {
                Text(
                    tr(
                        "You are connected via mobile data. Download the language pack now?",
                        "أنت متصل ببيانات الهاتف المحمول. هل تريد تحميل حزمة اللغة الآن؟"
                    ),
                    style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium,
                    color = if (isAr) semantic.arabicText else colors.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmCellularDownload() }) {
                    Text(
                        tr("Download", "تحميل"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCellularDialog() }) {
                    Text(
                        tr("Cancel", "إلغاء"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

@Composable
private fun LanguagePackRow(
    info: LanguagePackInfo,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val lang = LocalAppLanguage.current
    val isAr = lang == AppLanguage.ARABIC
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lang_row_${info.code}"),
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val displayName = LocalizedLabels.languageDisplayName(info, lang)
                Text(
                    text = displayName,
                    style = adaptiveTextStyle(displayName, MaterialTheme.typography.labelLarge, ArabicSublineStyle),
                    color = if (com.example.ui.theme.containsArabicScript(displayName)) semantic.arabicText else colors.onSurface
                )
                val nativeText = "${info.nativeName} (${info.code})"
                Text(
                    text = nativeText,
                    style = adaptiveTextStyle(nativeText, MaterialTheme.typography.bodySmall, ArabicSublineStyle),
                    color = if (com.example.ui.theme.containsArabicScript(info.nativeName)) semantic.arabicText else colors.onSurfaceVariant
                )
                Text(
                    text = if (info.isDownloaded) tr("Downloaded", "محمّلة") else tr("Not downloaded", "غير محمّلة"),
                    style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.labelSmall,
                    color = when {
                        isAr -> semantic.arabicText
                        info.isDownloaded -> colors.secondary
                        else -> colors.onSurfaceVariant
                    }
                )
            }

            if (info.isDownloading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = colors.secondary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tr("Downloading", "جاري التحميل"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelSmall,
                        color = if (isAr) semantic.arabicText else colors.secondary
                    )
                }
            } else if (info.isDownloaded) {
                OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier.testTag("delete_lang_${info.code}")
                ) {
                    Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        tr("Delete", "حذف"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge,
                        color = colors.onSurface
                    )
                }
            } else {
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.secondary,
                        contentColor = colors.onSecondary
                    ),
                    modifier = Modifier.testTag("download_lang_${info.code}")
                ) {
                    Icon(
                        imageVector = AppIcons.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        tr("Download", "تحميل"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
