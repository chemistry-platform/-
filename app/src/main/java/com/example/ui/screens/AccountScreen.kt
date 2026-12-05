package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AccountValidator
import com.example.core.BilingualMessage
import com.example.core.CountryPhoneRule
import com.example.core.SecretAdminTapDetector
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.viewmodel.AccountTab
import com.example.ui.viewmodel.AccountViewModel
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    viewModel: AccountViewModel,
    onOpenPrivacyPolicy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val forcedSignOutMessage by viewModel.forcedSignOutMessage.collectAsStateWithLifecycle()

    val focusManager = LocalFocusManager.current
    val phoneFocusRequester = remember { FocusRequester() }
    val birthDateFocusRequester = remember { FocusRequester() }
    val adminCodeFocusRequester = remember { FocusRequester() }

    var showCountryDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAdminCode by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val adminTapDetector = remember { SecretAdminTapDetector() }

    LaunchedEffect(state.isAdminMode) {
        adminTapDetector.reset()
    }

    BackHandler(enabled = state.isAdminMode) {
        viewModel.closeAdminSignIn()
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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Almakhzanji Dictionary",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!state.isAdminMode) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = {
                                            if (adminTapDetector.registerTap()) {
                                                viewModel.openAdminSignIn()
                                            }
                                        }
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(24.dp)
                        .testTag("account_header_ar_title")
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = "معجم المخزنجي",
                            style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                            color = semantic.arabicText,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Text(
                    text = "Sign in or register an account to continue",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = "سجّل الدخول أو أنشئ حساباً للمتابعة",
                        style = ArabicSublineStyle,
                        color = semantic.arabicText,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!viewModel.isServiceConfigured) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_unconfigured_banner"),
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.error)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "The account service is not configured in this build",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onErrorContainer
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = "خدمة الحسابات غير مُعدّة في هذا الإصدار",
                                style = ArabicBodyStyle,
                                color = semantic.arabicText,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (forcedSignOutMessage != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_forced_signout_banner"),
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.error)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = forcedSignOutMessage?.en.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onErrorContainer
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = forcedSignOutMessage?.ar.orEmpty(),
                                    style = ArabicBodyStyle,
                                    color = semantic.arabicText,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.dismissForcedSignOutMessage() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = colors.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Card containing Tabs + Three Fields
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, semantic.divider)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TabRow(
                        selectedTabIndex = if (state.selectedTab == AccountTab.REGISTER) 0 else 1,
                        containerColor = colors.surface,
                        contentColor = colors.primary
                    ) {
                        Tab(
                            selected = state.selectedTab == AccountTab.REGISTER,
                            onClick = { viewModel.selectTab(AccountTab.REGISTER) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("account_tab_register"),
                            text = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Register", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = "إنشاء حساب",
                                        style = ArabicButtonStyle,
                                        color = semantic.arabicText
                                    )
                                }
                            }
                        )
                        Tab(
                            selected = state.selectedTab == AccountTab.SIGN_IN,
                            onClick = { viewModel.selectTab(AccountTab.SIGN_IN) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("account_tab_sign_in"),
                            text = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Sign in", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = "تسجيل الدخول",
                                        style = ArabicButtonStyle,
                                        color = semantic.arabicText
                                    )
                                }
                            }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (state.isAdminMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = "Admin sign in",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = colors.onSurface
                                    )
                                    Text(
                                        text = "تسجيل دخول المشرف",
                                        style = ArabicSublineStyle,
                                        color = semantic.arabicText
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.closeAdminSignIn() },
                                    enabled = !state.isSubmitting,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("account_admin_back")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = colors.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Sign in",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.secondary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "عودة",
                                        style = ArabicButtonStyle,
                                        color = semantic.arabicText
                                    )
                                }
                            }
                        }

                        // 1) Full Name (3 words) — normal Register / Sign in only
                        if (!state.isAdminMode) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FieldTitleWithArabic(
                                    titleEn = "Full name",
                                    titleAr = "الاسم الكامل"
                                )
                                OutlinedTextField(
                                    value = state.fullName,
                                    onValueChange = viewModel::onFullNameChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("account_full_name_input"),
                                    enabled = !state.isSubmitting,
                                    singleLine = true,
                                    textStyle = adaptiveInputTextStyle(
                                        text = state.fullName,
                                        color = colors.onSurface,
                                        englishStyle = MaterialTheme.typography.bodyLarge,
                                        arabicStyle = ArabicBodyStyle
                                    ),
                                    isError = state.fieldErrors.fullNameError != null,
                                    placeholder = {
                                        Text(
                                            text = "Name / الاسم",
                                            style = ArabicButtonStyle,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { phoneFocusRequester.requestFocus() }
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = colors.background,
                                        unfocusedContainerColor = colors.background,
                                        focusedTextColor = colors.onSurface,
                                        unfocusedTextColor = colors.onSurface,
                                        focusedPlaceholderColor = colors.onSurfaceVariant,
                                        unfocusedPlaceholderColor = colors.onSurfaceVariant,
                                        focusedBorderColor = colors.secondary,
                                        unfocusedBorderColor = semantic.divider
                                    )
                                )
                                BilingualFieldError(error = state.fieldErrors.fullNameError)
                            }
                        }

                        // 2) Phone Number with Country Code Picker (default +20)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FieldTitleWithArabic(
                                titleEn = "Phone number",
                                titleAr = "رقم الهاتف"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Surface(
                                        modifier = Modifier
                                            .height(56.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = !state.isSubmitting) {
                                                showCountryDialog = true
                                            }
                                            .testTag("account_country_picker"),
                                        color = colors.background,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, semantic.divider)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "${state.selectedCountry.isoCode} ${state.selectedCountry.dialPrefix}",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = colors.onSurface
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "Select country code",
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = state.phoneNumber,
                                        onValueChange = viewModel::onPhoneNumberChange,
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(phoneFocusRequester)
                                            .testTag("account_phone_input"),
                                        enabled = !state.isSubmitting,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                                        isError = state.fieldErrors.phoneError != null,
                                        placeholder = {
                                            Text(
                                                text = "Phone number / رقم الهاتف",
                                                style = ArabicButtonStyle,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Phone,
                                            imeAction = ImeAction.Next
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = {
                                                if (state.isAdminMode) {
                                                    adminCodeFocusRequester.requestFocus()
                                                } else {
                                                    birthDateFocusRequester.requestFocus()
                                                }
                                            }
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = colors.background,
                                            unfocusedContainerColor = colors.background,
                                            focusedTextColor = colors.onSurface,
                                            unfocusedTextColor = colors.onSurface,
                                            focusedPlaceholderColor = colors.onSurfaceVariant,
                                            unfocusedPlaceholderColor = colors.onSurfaceVariant,
                                            focusedBorderColor = colors.secondary,
                                            unfocusedBorderColor = semantic.divider
                                        )
                                    )
                                }
                            }
                            BilingualFieldError(error = state.fieldErrors.phoneError)
                        }

                        if (state.isAdminMode) {
                            // Admin code (masked)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FieldTitleWithArabic(
                                    titleEn = "Admin code",
                                    titleAr = "رمز المشرف"
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    OutlinedTextField(
                                        value = state.adminCode,
                                        onValueChange = viewModel::onAdminCodeChange,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(adminCodeFocusRequester)
                                            .testTag("account_admin_code_input"),
                                        enabled = !state.isSubmitting,
                                        singleLine = true,
                                        isError = state.fieldErrors.adminCodeError != null,
                                        visualTransformation = if (showAdminCode) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
                                        trailingIcon = {
                                            TextButton(
                                                onClick = { showAdminCode = !showAdminCode },
                                                modifier = Modifier
                                                    .padding(end = 4.dp)
                                                    .testTag("account_admin_code_toggle")
                                            ) {
                                                Text(
                                                    text = if (showAdminCode) "Hide" else "Show",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.secondary
                                                )
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                focusManager.clearFocus()
                                                viewModel.submitCurrentTab()
                                            }
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = colors.background,
                                            unfocusedContainerColor = colors.background,
                                            focusedBorderColor = colors.secondary,
                                            unfocusedBorderColor = semantic.divider
                                        )
                                    )
                                }
                                BilingualFieldError(error = state.fieldErrors.adminCodeError)
                            }
                        } else {
                            // 3) Birth Date (typing + calendar picker, 1900..today, Arabic-Indic supported)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FieldTitleWithArabic(
                                    titleEn = "Birth date",
                                    titleAr = "تاريخ الميلاد"
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    OutlinedTextField(
                                        value = state.birthDate,
                                        onValueChange = viewModel::onBirthDateChange,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(birthDateFocusRequester)
                                            .testTag("account_birth_date_input"),
                                        enabled = !state.isSubmitting,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                                        isError = state.fieldErrors.birthDateError != null,
                                        placeholder = {
                                            Text(
                                                text = "Birth date / تاريخ الميلاد",
                                                style = ArabicButtonStyle,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    showDatePicker = true
                                                },
                                                enabled = !state.isSubmitting,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("account_birth_date_picker_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DateRange,
                                                    contentDescription = "Pick birth date",
                                                    tint = colors.secondary
                                                )
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                focusManager.clearFocus()
                                                viewModel.submitCurrentTab()
                                            }
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = colors.background,
                                            unfocusedContainerColor = colors.background,
                                            focusedTextColor = colors.onSurface,
                                            unfocusedTextColor = colors.onSurface,
                                            focusedPlaceholderColor = colors.onSurfaceVariant,
                                            unfocusedPlaceholderColor = colors.onSurfaceVariant,
                                            focusedBorderColor = colors.secondary,
                                            unfocusedBorderColor = semantic.divider
                                        )
                                    )
                                }
                                BilingualFieldError(error = state.fieldErrors.birthDateError)
                            }
                        }

                        // Register Tab: Privacy Policy Checkbox
                        if (state.selectedTab == AccountTab.REGISTER && !state.isAdminMode) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = state.acceptedPrivacyPolicy,
                                        onCheckedChange = viewModel::onPrivacyAgreementChange,
                                        enabled = !state.isSubmitting,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.primary,
                                            uncheckedColor = colors.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("account_privacy_checkbox")
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "I agree to the",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurface
                                            )
                                            Text(
                                                text = "Privacy Policy",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    textDecoration = TextDecoration.Underline
                                                ),
                                                color = colors.secondary,
                                                modifier = Modifier
                                                    .clickable(onClick = onOpenPrivacyPolicy)
                                                    .padding(vertical = 6.dp)
                                                    .testTag("account_privacy_policy_link")
                                            )
                                        }
                                        Text(
                                            text = "أوافق على سياسة الخصوصية",
                                            style = ArabicSublineStyle,
                                            color = semantic.arabicText
                                        )
                                    }
                                }
                                BilingualFieldError(error = state.fieldErrors.privacyError)
                            }
                        }

                        // Server / Network Error Banner
                        val generalErr = state.generalError
                        if (generalErr != null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_general_error"),
                                color = colors.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.error)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = generalErr.en,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.onErrorContainer
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = generalErr.ar,
                                            style = ArabicBodyStyle,
                                            color = semantic.arabicText,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // Primary Action Button (No Progress Bar — disable button + show "Please wait")
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.submitCurrentTab()
                            },
                            enabled = !state.isSubmitting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .testTag("account_submit_button")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = when {
                                        state.isAdminMode -> "Admin sign in"
                                        state.selectedTab == AccountTab.REGISTER -> "Register"
                                        else -> "Sign in"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = when {
                                        state.isAdminMode -> "تسجيل دخول المشرف"
                                        state.selectedTab == AccountTab.REGISTER -> "إنشاء حساب"
                                        else -> "تسجيل الدخول"
                                    },
                                    style = ArabicButtonStyle,
                                    color = semantic.arabicText
                                )
                            }
                        }

                        if (state.isSubmitting) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .testTag("account_please_wait"),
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
                }
            }
        }
    }

    if (showCountryDialog) {
        CountryPickerDialog(
            selected = state.selectedCountry,
            onSelect = {
                viewModel.onCountrySelected(it)
                showCountryDialog = false
            },
            onDismiss = { showCountryDialog = false }
        )
    }

    if (showDatePicker) {
        val currentYear = remember { Calendar.getInstance(Locale.US).get(Calendar.YEAR) }
        val todayEndUtc = remember { System.currentTimeMillis() }
        val minUtc = remember { AccountValidator.parseIsoToUtcMillis("1900-01-01") ?: -2208988800000L }
        val initialSelected = remember(state.birthDate) {
            AccountValidator.parseIsoToUtcMillis(state.birthDate)
                ?.takeIf { it in minUtc..todayEndUtc }
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialSelected,
            yearRange = 1900..currentYear,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis in minUtc..todayEndUtc
                }

                override fun isSelectableYear(year: Int): Boolean {
                    return year in 1900..currentYear
                }
            }
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            viewModel.onBirthDateChange(AccountValidator.formatUtcMillisToIso(millis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("OK", color = colors.primary)
                        Text("تأكيد", style = ArabicButtonStyle, color = semantic.arabicText)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Cancel", color = colors.onSurfaceVariant)
                        Text("إلغاء", style = ArabicButtonStyle, color = semantic.arabicText)
                    }
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun FieldTitleWithArabic(
    titleEn: String,
    titleAr: String
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = titleEn,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = titleAr,
                style = ArabicSublineStyle,
                color = semantic.arabicText,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BilingualFieldError(error: BilingualMessage?) {
    if (error == null) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    Column(
        modifier = Modifier.padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = error.en,
            style = MaterialTheme.typography.bodySmall,
            color = colors.error
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = error.ar,
                style = ArabicSublineStyle,
                color = semantic.arabicText,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CountryPickerDialog(
    selected: CountryPhoneRule,
    onSelect: (CountryPhoneRule) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    var filter by remember { mutableStateOf("") }
    val filtered = remember(filter) {
        val q = AccountValidator.normalizeDigits(filter.trim()).lowercase(Locale.US)
        if (q.isEmpty()) {
            AccountValidator.SUPPORTED_COUNTRIES
        } else {
            AccountValidator.SUPPORTED_COUNTRIES.filter { c ->
                c.nameEn.lowercase(Locale.US).contains(q) ||
                    c.nameAr.contains(q) ||
                    c.dialCode.contains(q.removePrefix("+")) ||
                    c.isoCode.lowercase(Locale.US).contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column {
                Text("Select Country Code", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "اختر كود الدولة",
                    style = ArabicSublineStyle,
                    color = semantic.arabicText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = adaptiveInputTextStyle(
                        text = filter,
                        color = colors.onSurface,
                        englishStyle = MaterialTheme.typography.bodyLarge,
                        arabicStyle = ArabicBodyStyle
                    ),
                    placeholder = { Text("Search country or code...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = colors.onSurfaceVariant
                        )
                    },
                    shape = RoundedCornerShape(10.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(items = filtered, key = { it.isoCode }) { country ->
                        val isSelected = country.isoCode == selected.isoCode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { onSelect(country) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = country.nameEn,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) colors.primary else colors.onSurface
                                )
                                Text(
                                    text = country.nameAr,
                                    style = ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = country.dialPrefix,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) colors.primary else colors.secondary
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Close", color = colors.onSurfaceVariant)
                    Text("إغلاق", style = ArabicButtonStyle, color = semantic.arabicText)
                }
            }
        }
    )
}
