package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.LocalAppLanguage
import com.example.core.tr
import com.example.ui.components.AppIcons
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.ColorPreferences
import com.example.ui.theme.ColorRole
import com.example.ui.theme.ContrastMath
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.PRESET_FLAT_COLORS_24
import com.example.ui.theme.SavedColorPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.defaultColorForRole
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.sectionTypographyFor
import com.example.ui.theme.staggeredFadeSlideIn
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ColorsScreen(
    colorPreferences: ColorPreferences,
    themeMode: ThemeMode,
    highContrast: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val clipboard = LocalClipboardManager.current

    val prefState by colorPreferences.state.collectAsStateWithLifecycle()
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    var editingRole by remember { mutableStateOf<ColorRole?>(null) }
    var showCreatePaletteDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SavedColorPalette?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()

    fun effectiveColorFor(role: ColorRole): Color {
        val customArgb = prefState.activeOverrides[role]
        return if (customArgb != null) {
            ContrastMath.colorFromArgbInt(customArgb)
        } else {
            defaultColorForRole(role, useDark, highContrast)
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
                .widthIn(max = 680.dp),
            headerState = headerState,
            listState = listState,
            header = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("colors_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = colors.onBackground
                                )
                            }
                            Column {
                                val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
                                Text(
                                    text = if (isArabicUi) "الأَلْوَانُ وَالتَّنْسِيقُ" else "Colors",
                                    style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineMedium,
                                    color = colors.onBackground
                                )
                                Text(
                                    text = if (isArabicUi) "Colors" else "الأَلْوَانُ وَالتَّنْسِيقُ",
                                    style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                                    color = semantic.arabicText
                                )
                            }
                        }

                        TextButton(
                            onClick = {
                                colorPreferences.resetAllColors()
                                feedbackBanner = "All colors reset to theme defaults • تَمَّتْ إِعَادَةُ جَمِيعِ الأَلْوَانِ"
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("colors_reset_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = colors.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = tr("Reset all", "إعادة ضبط الكل"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.secondary
                            )
                        }
                    }

                    // Named Saved Palettes quick row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = prefState.activePaletteId == null && prefState.activeOverrides.isEmpty(),
                            onClick = { colorPreferences.resetAllColors() },
                            label = { Text(tr("Default", "الافتراضي"), style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.surfaceVariant,
                                selectedLabelColor = colors.secondary
                            ),
                            modifier = Modifier.testTag("palette_default_chip")
                        )
                        prefState.savedPalettes.forEach { palette ->
                            val selected = prefState.activePaletteId == palette.id
                            FilterChip(
                                selected = selected,
                                onClick = { colorPreferences.selectPalette(palette.id) },
                                label = { Text(palette.name, style = MaterialTheme.typography.labelMedium) },
                                trailingIcon = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Rename ${palette.name}",
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { renameTarget = palette }
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete ${palette.name}",
                                            tint = semantic.wrongRed,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { colorPreferences.deletePalette(palette.id) }
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.surfaceVariant,
                                    selectedLabelColor = colors.secondary
                                ),
                                modifier = Modifier.testTag("palette_chip_${palette.id}")
                            )
                        }
                        OutlinedButton(
                            onClick = { showCreatePaletteDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("colors_new_palette_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = colors.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("Save palette", "حفظ السمة"), style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                        }
                        OutlinedButton(
                            onClick = {
                                val code = colorPreferences.exportCurrentPaletteCode(
                                    prefState.savedPalettes.firstOrNull { it.id == prefState.activePaletteId }?.name ?: "MyPalette"
                                )
                                clipboard.setText(AnnotatedString(code))
                                showExportDialog = code
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("colors_export_palette_button")
                        ) {
                            Text(tr("Export", "تصدير"), style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                        }
                        OutlinedButton(
                            onClick = { showImportDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, semantic.divider),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("colors_import_palette_button")
                        ) {
                            Text(tr("Import", "استيراد"), style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                        }
                    }
                }
            }
        ) { listModifier ->
            LazyColumn(
                state = listState,
                modifier = listModifier.testTag("colors_roles_list"),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!feedbackBanner.isNullOrBlank()) {
                    item(key = "feedback_banner") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, semantic.correctGreen)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = feedbackBanner.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { feedbackBanner = null }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        tint = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Preview Card (Section Header + Word Row + Idiom Card)
                item(key = "live_preview_card") {
                    ColorsLivePreviewCard(
                        meaningColor = effectiveColorFor(ColorRole.MEANINGS),
                        idiomColor = effectiveColorFor(ColorRole.IDIOMS),
                        englishTextColor = effectiveColorFor(ColorRole.ENGLISH_TEXT),
                        secondaryTextColor = effectiveColorFor(ColorRole.SECONDARY_TEXT),
                        cardSurfaceColor = effectiveColorFor(ColorRole.CARD_SURFACE),
                        backgroundColor = effectiveColorFor(ColorRole.BACKGROUND)
                    )
                }

                itemsIndexed(
                    items = ColorRole.entries,
                    key = { _, role -> role.key }
                ) { idx, role ->
                    val roleColor = effectiveColorFor(role)
                    val isCustomized = prefState.activeOverrides.containsKey(role)
                    val compareAgainst = when (role) {
                        ColorRole.BACKGROUND -> effectiveColorFor(ColorRole.ENGLISH_TEXT)
                        ColorRole.CARD_SURFACE -> effectiveColorFor(ColorRole.ENGLISH_TEXT)
                        else -> effectiveColorFor(ColorRole.CARD_SURFACE)
                    }
                    val contrast = ContrastMath.contrastRatio(roleColor, compareAgainst)
                    val hardToRead = contrast < 4.5
                    val interaction = remember { MutableInteractionSource() }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .staggeredFadeSlideIn(idx, animationsEnabled)
                            .pressableScale(interaction, animationsEnabled)
                            .clickable(interactionSource = interaction, indication = null) {
                                editingRole = role
                            }
                            .testTag("color_role_row_${role.key}"),
                        color = colors.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = if (isCustomized) 2.dp else 1.dp,
                            color = if (isCustomized) roleColor else semantic.divider
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(roleColor)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = role.labelEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.onSurface
                                    )
                                    if (isCustomized) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = colors.surfaceVariant,
                                            border = BorderStroke(1.dp, roleColor)
                                        ) {
                                            Text(
                                                text = "Custom",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = roleColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = role.labelAr,
                                    style = ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = ContrastMath.toHexString(roleColor),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant
                                    )
                                    if (hardToRead) {
                                        Text(
                                            text = "Hard to read (${String.format("%.1f", contrast)}:1)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantic.cautionHighlight,
                                            modifier = Modifier.testTag("hard_to_read_${role.key}")
                                        )
                                    }
                                }
                            }

                            if (isCustomized) {
                                IconButton(
                                    onClick = { colorPreferences.resetRoleColor(role) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("reset_role_${role.key}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Reset ${role.labelEn}",
                                        tint = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(32.dp)) }
            }
        }
    }

    // Role Color Picker Modal Bottom Sheet
    val activeRole = editingRole
    if (activeRole != null) {
        val initialColor = effectiveColorFor(activeRole)
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingRole = null },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            ColorRoleEditorSheetContent(
                role = activeRole,
                initialColor = initialColor,
                defaultRoleColor = defaultColorForRole(activeRole, useDark, highContrast),
                recentColors = prefState.recentColors.map { ContrastMath.colorFromArgbInt(it) },
                backgroundForContrast = when (activeRole) {
                    ColorRole.BACKGROUND, ColorRole.CARD_SURFACE -> effectiveColorFor(ColorRole.ENGLISH_TEXT)
                    else -> effectiveColorFor(ColorRole.CARD_SURFACE)
                },
                previewEnglishText = effectiveColorFor(ColorRole.ENGLISH_TEXT),
                previewSecondaryText = effectiveColorFor(ColorRole.SECONDARY_TEXT),
                previewCardSurface = effectiveColorFor(ColorRole.CARD_SURFACE),
                previewBackground = effectiveColorFor(ColorRole.BACKGROUND),
                onSave = { chosen ->
                    colorPreferences.setRoleColor(activeRole, ContrastMath.colorToArgbInt(chosen))
                    editingRole = null
                },
                onResetThisColor = {
                    colorPreferences.resetRoleColor(activeRole)
                    editingRole = null
                },
                onCancel = { editingRole = null }
            )
        }
    }

    if (showCreatePaletteDialog) {
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePaletteDialog = false },
            containerColor = colors.surface,
            title = { Text("Save Named Palette", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = { Text("Palette name • اسم اللوحة") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_palette_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        colorPreferences.createPalette(nameInput)
                        showCreatePaletteDialog = false
                    },
                    enabled = nameInput.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_create_palette_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePaletteDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = colors.surface,
            title = { Text("Rename Palette", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        colorPreferences.renamePalette(target.id, newName)
                        renameTarget = null
                    },
                    enabled = newName.trim().isNotEmpty()
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    showExportDialog?.let { exportedCode ->
        AlertDialog(
            onDismissRequest = { showExportDialog = null },
            containerColor = colors.surface,
            title = { Text("Palette Code Copied", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Copied to clipboard. Share or back up this code:",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, semantic.divider)
                    ) {
                        Text(
                            text = exportedCode,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = null }) { Text("Done") }
            }
        )
    }

    if (showImportDialog) {
        var codeInput by remember { mutableStateOf("") }
        var importError by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = colors.surface,
            title = { Text("Import Palette Code", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = it
                            importError = false
                        },
                        placeholder = { Text("ALM1|...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_palette_code_input")
                    )
                    if (importError) {
                        Text(
                            text = "Invalid palette code",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.wrongRed
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ok = colorPreferences.importPaletteCode(codeInput)
                        if (ok) {
                            showImportDialog = false
                            feedbackBanner = "Palette imported • تَمَّ اسْتِيرَادُ الأَلْوَانِ"
                        } else {
                            importError = true
                        }
                    },
                    modifier = Modifier.testTag("confirm_import_palette_button")
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ColorsLivePreviewCard(
    meaningColor: Color,
    idiomColor: Color,
    englishTextColor: Color,
    secondaryTextColor: Color,
    cardSurfaceColor: Color,
    backgroundColor: Color
) {
    val meaningsTypo = sectionTypographyFor(AppSectionTypographyKind.MEANINGS)
    val idiomsTypo = sectionTypographyFor(AppSectionTypographyKind.IDIOMS)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("colors_live_preview_card"),
        color = backgroundColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, meaningColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "LIVE PREVIEW • مُعَايَنَةٌ حَيَّةٌ",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryTextColor
            )

            // Word Row Preview (Meanings Section Color)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = cardSurfaceColor,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, meaningColor)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Meanings",
                            style = meaningsTypo.sectionTitleEn,
                            color = meaningColor
                        )
                        Text(
                            text = "المَعَانِي",
                            style = meaningsTypo.arabicSubline,
                            color = meaningColor
                        )
                    }
                    Text(
                        text = "eat (verb)",
                        style = meaningsTypo.termEn,
                        color = meaningColor
                    )
                    Text(
                        text = "To ingest food and chew it.",
                        style = meaningsTypo.explanationEn,
                        color = englishTextColor
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = "يَأْكُلُ؛ يَتَنَاوَلُ الطَّعَامَ",
                            style = meaningsTypo.arabicPrimary,
                            color = meaningColor,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Idiom Card Preview (Idioms Section Color)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = cardSurfaceColor,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, idiomColor)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "eat like a horse",
                        style = idiomsTypo.termEn,
                        color = idiomColor
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = "يَأْكُلُ بِشَرَاهَةٍ كَبِيرَةٍ",
                            style = idiomsTypo.arabicPrimary,
                            color = idiomColor,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        text = buildAnnotatedString {
                            append("He works out daily and ")
                            withStyle(SpanStyle(color = idiomColor, fontWeight = FontWeight.Bold)) {
                                append("eats like a horse")
                            }
                            append(".")
                        },
                        style = idiomsTypo.exampleEn,
                        color = englishTextColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorRoleEditorSheetContent(
    role: ColorRole,
    initialColor: Color,
    defaultRoleColor: Color,
    recentColors: List<Color>,
    backgroundForContrast: Color,
    previewEnglishText: Color,
    previewSecondaryText: Color,
    previewCardSurface: Color,
    previewBackground: Color,
    onSave: (Color) -> Unit,
    onResetThisColor: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current

    val initialHsl = remember(initialColor) { ContrastMath.colorToHsl(initialColor) }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsl.first) }
    var sat by remember(initialColor) { mutableFloatStateOf(initialHsl.second) }
    var light by remember(initialColor) { mutableFloatStateOf(initialHsl.third) }
    var hexText by remember(initialColor) { mutableStateOf(ContrastMath.toHexString(initialColor)) }

    val draftColor = remember(hue, sat, light) {
        ContrastMath.hslToColor(hue, sat, light)
    }

    fun selectExplicitColor(c: Color) {
        val (nh, ns, nl) = ContrastMath.colorToHsl(c)
        hue = nh
        sat = ns
        light = nl
        hexText = ContrastMath.toHexString(c)
    }

    val previewAgainst = when (role) {
        ColorRole.BACKGROUND, ColorRole.CARD_SURFACE -> previewEnglishText
        else -> backgroundForContrast
    }
    val contrast = ContrastMath.contrastRatio(draftColor, previewAgainst)
    val hardToRead = contrast < 4.5

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(draftColor)
                )
                Column {
                    Text(role.labelEn, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    Text(role.labelAr, style = ArabicSublineStyle, color = semantic.arabicText)
                }
            }
            TextButton(
                onClick = {
                    selectExplicitColor(defaultRoleColor)
                    onResetThisColor()
                },
                modifier = Modifier.testTag("sheet_reset_this_color")
            ) {
                Text("Reset this color", color = colors.secondary)
            }
        }

        ColorsLivePreviewCard(
            meaningColor = if (role == ColorRole.MEANINGS) draftColor else semantic.sections.meanings.accent,
            idiomColor = if (role == ColorRole.IDIOMS) draftColor else semantic.sections.idioms.accent,
            englishTextColor = if (role == ColorRole.ENGLISH_TEXT) draftColor else previewEnglishText,
            secondaryTextColor = if (role == ColorRole.SECONDARY_TEXT) draftColor else previewSecondaryText,
            cardSurfaceColor = if (role == ColorRole.CARD_SURFACE) draftColor else previewCardSurface,
            backgroundColor = if (role == ColorRole.BACKGROUND) draftColor else previewBackground
        )

        if (hardToRead) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contrast_hard_to_read_warning"),
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, semantic.cautionHighlight)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = semantic.cautionHighlight,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Hard to read (${String.format("%.1f", contrast)}:1 < 4.5:1) • صَعْبُ الْقِرَاءَةِ",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.cautionHighlight
                    )
                }
            }
        }

        // Hex input
        OutlinedTextField(
            value = hexText,
            onValueChange = { raw ->
                hexText = raw.uppercase()
                ContrastMath.parseHexColor(raw)?.let { parsed ->
                    val (nh, ns, nl) = ContrastMath.colorToHsl(parsed)
                    hue = nh
                    sat = ns
                    light = nl
                }
            },
            label = { Text("Hex (#RRGGBB)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("color_hex_input")
        )

        // HSL sliders
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Hue: ${hue.roundToInt()}°",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Slider(
                value = hue,
                onValueChange = {
                    hue = it
                    hexText = ContrastMath.toHexString(ContrastMath.hslToColor(it, sat, light))
                },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(thumbColor = draftColor, activeTrackColor = draftColor),
                modifier = Modifier.testTag("slider_hue")
            )
            Text(
                text = "Saturation: ${(sat * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Slider(
                value = sat,
                onValueChange = {
                    sat = it
                    hexText = ContrastMath.toHexString(ContrastMath.hslToColor(hue, it, light))
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = draftColor, activeTrackColor = draftColor),
                modifier = Modifier.testTag("slider_saturation")
            )
            Text(
                text = "Lightness: ${(light * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Slider(
                value = light,
                onValueChange = {
                    light = it
                    hexText = ContrastMath.toHexString(ContrastMath.hslToColor(hue, sat, it))
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = draftColor, activeTrackColor = draftColor),
                modifier = Modifier.testTag("slider_lightness")
            )
        }

        // 24 flat presets
        Text(
            text = "Preset Flat Colors",
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PRESET_FLAT_COLORS_24.forEachIndexed { idx, preset ->
                val isSelected = ContrastMath.colorToArgbInt(preset) == ContrastMath.colorToArgbInt(draftColor)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(preset)
                        .clickable { selectExplicitColor(preset) }
                        .testTag("preset_swatch_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = ContrastMath.readableForegroundOn(preset),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (recentColors.isNotEmpty()) {
            Text(
                text = "Recent Colors",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recentColors.forEachIndexed { idx, rc ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(rc)
                            .clickable { selectExplicitColor(rc) }
                            .testTag("recent_swatch_$idx")
                    )
                }
            }
        }

        HorizontalDivider(color = semantic.divider)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, semantic.divider),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("color_editor_cancel")
            ) {
                Text("Cancel", color = colors.onSurface)
            }
            Button(
                onClick = { onSave(draftColor) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = draftColor,
                    contentColor = ContrastMath.readableForegroundOn(draftColor)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("color_editor_save")
            ) {
                Text("Save")
            }
        }
    }
}
