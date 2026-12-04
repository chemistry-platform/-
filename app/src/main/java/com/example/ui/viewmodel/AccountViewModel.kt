package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AccountValidator
import com.example.core.BilingualMessage
import com.example.core.CountryPhoneRule
import com.example.data.repository.AccountActionResult
import com.example.data.repository.AccountFieldErrors
import com.example.data.repository.AccountRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AccountTab {
    REGISTER,
    SIGN_IN
}

data class AccountUiState(
    val selectedTab: AccountTab = AccountTab.REGISTER,
    val isAdminMode: Boolean = false,
    val fullName: String = "",
    val selectedCountry: CountryPhoneRule = AccountValidator.DEFAULT_COUNTRY,
    val phoneNumber: String = "",
    val birthDate: String = "",
    val adminCode: String = "",
    val acceptedPrivacyPolicy: Boolean = false,
    val isSubmitting: Boolean = false,
    val fieldErrors: AccountFieldErrors = AccountFieldErrors(),
    val generalError: BilingualMessage? = null
)

class AccountViewModel(
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    val forcedSignOutMessage: StateFlow<BilingualMessage?> = accountRepository.forcedSignOutMessage

    val isServiceConfigured: Boolean
        get() = accountRepository.isServiceConfigured

    private var appliedInitialPrefill = false

    init {
        viewModelScope.launch {
            accountRepository.initialPrefill.collect { prefill ->
                if (prefill != null && !appliedInitialPrefill) {
                    appliedInitialPrefill = true
                    val (country, nationalDigits) = AccountValidator.splitPhoneE164(prefill.phoneE164)
                    _uiState.update {
                        it.copy(
                            selectedTab = AccountTab.SIGN_IN,
                            isAdminMode = false,
                            fullName = prefill.fullName,
                            selectedCountry = country,
                            phoneNumber = nationalDigits,
                            birthDate = prefill.birthDate,
                            fieldErrors = AccountFieldErrors(),
                            generalError = null
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: AccountTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                isAdminMode = false,
                adminCode = "",
                fieldErrors = AccountFieldErrors(),
                generalError = null
            )
        }
    }

    fun openAdminSignIn() {
        _uiState.update {
            it.copy(
                selectedTab = AccountTab.SIGN_IN,
                isAdminMode = true,
                adminCode = "",
                fieldErrors = AccountFieldErrors(),
                generalError = null
            )
        }
    }

    fun closeAdminSignIn() {
        _uiState.update {
            it.copy(
                selectedTab = AccountTab.SIGN_IN,
                isAdminMode = false,
                adminCode = "",
                fieldErrors = AccountFieldErrors(),
                generalError = null
            )
        }
    }

    fun onFullNameChange(value: String) {
        _uiState.update {
            it.copy(
                fullName = value,
                fieldErrors = it.fieldErrors.copy(fullNameError = null),
                generalError = null
            )
        }
    }

    fun onCountrySelected(country: CountryPhoneRule) {
        _uiState.update {
            it.copy(
                selectedCountry = country,
                fieldErrors = it.fieldErrors.copy(phoneError = null),
                generalError = null
            )
        }
    }

    fun onPhoneNumberChange(value: String) {
        _uiState.update {
            it.copy(
                phoneNumber = value,
                fieldErrors = it.fieldErrors.copy(phoneError = null),
                generalError = null
            )
        }
    }

    fun onBirthDateChange(value: String) {
        _uiState.update {
            it.copy(
                birthDate = value,
                fieldErrors = it.fieldErrors.copy(birthDateError = null),
                generalError = null
            )
        }
    }

    fun onAdminCodeChange(value: String) {
        _uiState.update {
            it.copy(
                adminCode = value,
                fieldErrors = it.fieldErrors.copy(adminCodeError = null),
                generalError = null
            )
        }
    }

    fun onPrivacyAgreementChange(accepted: Boolean) {
        _uiState.update {
            it.copy(
                acceptedPrivacyPolicy = accepted,
                fieldErrors = it.fieldErrors.copy(privacyError = null),
                generalError = null
            )
        }
    }

    fun dismissForcedSignOutMessage() {
        accountRepository.consumeForcedSignOutMessage()
    }

    fun submitCurrentTab() {
        val current = _uiState.value
        if (current.isSubmitting) return
        accountRepository.consumeForcedSignOutMessage()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    fieldErrors = AccountFieldErrors(),
                    generalError = null
                )
            }
            val result = when {
                current.isAdminMode -> accountRepository.adminSignIn(
                    country = current.selectedCountry,
                    phoneInput = current.phoneNumber,
                    adminCodeInput = current.adminCode
                )
                current.selectedTab == AccountTab.REGISTER -> accountRepository.register(
                    fullNameInput = current.fullName,
                    country = current.selectedCountry,
                    phoneInput = current.phoneNumber,
                    birthDateInput = current.birthDate,
                    acceptedPrivacyPolicy = current.acceptedPrivacyPolicy
                )
                else -> accountRepository.signIn(
                    fullNameInput = current.fullName,
                    country = current.selectedCountry,
                    phoneInput = current.phoneNumber,
                    birthDateInput = current.birthDate
                )
            }

            when (result) {
                is AccountActionResult.Success -> {
                    _uiState.update { it.copy(isSubmitting = false, adminCode = "", generalError = null) }
                }
                is AccountActionResult.ValidationFailed -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            fieldErrors = result.errors,
                            generalError = result.errors.generalError
                        )
                    }
                }
                is AccountActionResult.RemoteFailed -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            generalError = result.message
                        )
                    }
                }
            }
        }
    }

    class Factory(
        private val accountRepository: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AccountViewModel(accountRepository) as T
        }
    }
}
