package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.Accent
import com.example.core.AppLanguage
import com.example.core.AppUpdateManager
import com.example.core.AudioDebugEntry
import com.example.core.AudioPlayerManager
import com.example.core.BilingualMessage
import com.example.core.OfflinePackManager
import com.example.core.OfflinePackState
import com.example.core.OfflineVoicePackManager
import com.example.core.OfflineVoicePackState
import com.example.core.UpdateUiState
import com.example.core.AccountSession
import com.example.core.UserSettingsPreferences
import com.example.core.tr
import com.example.data.local.SearchHistoryEntity
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUserRecord
import com.example.data.remote.AdminUsersOutcome
import com.example.data.repository.AccountDeleteResult
import com.example.data.repository.AccountRepository
import com.example.data.repository.LexiconRepository
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminUserSort(val rpcValue: String, val labelEn: String, val labelAr: String) {
    NEWEST("newest", "Newest first", "الأحدث أولاً"),
    NAME("name", "Name", "الاسم")
}

data class AdminPanelUiState(
    val totalRegisteredUsers: Int? = null,
    val filteredCount: Int = 0,
    val searchQuery: String = "",
    val page: Int = 1,
    val pageSize: Int = 20,
    val sortBy: AdminUserSort = AdminUserSort.NEWEST,
    val users: List<AdminUserRecord> = emptyList(),
    val isLoading: Boolean = false,
    val error: BilingualMessage? = null
) {
    val totalPages: Int
        get() = if (filteredCount <= 0) 1 else ((filteredCount + pageSize - 1) / pageSize)
}

@OptIn(FlowPreview::class)
class MoreViewModel(
    private val repository: LexiconRepository,
    private val updateManager: AppUpdateManager,
    private val offlinePackManager: OfflinePackManager,
    private val offlineVoicePackManager: OfflineVoicePackManager,
    private val themePreferences: ThemePreferences,
    private val settingsPreferences: UserSettingsPreferences,
    private val audioPlayerManager: AudioPlayerManager,
    private val accountRepository: AccountRepository
) : ViewModel() {

    val cachedWordCount: StateFlow<Int> = repository.cachedCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0
        )

    val recentHistory: StateFlow<List<SearchHistoryEntity>> = repository.recentHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val isOnline: StateFlow<Boolean> = repository.isOnlineFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = true
        )

    val updateUiState: StateFlow<UpdateUiState> = updateManager.uiState
    val offlinePackState: StateFlow<OfflinePackState> = offlinePackManager.state
    val offlineVoicePackState: StateFlow<OfflineVoicePackState> = offlineVoicePackManager.state
    val audioDebugHistory: StateFlow<List<AudioDebugEntry>> = audioPlayerManager.audioDebugHistory
    val lastAudioNetworkBytes: StateFlow<Long> = audioPlayerManager.lastAudioNetworkBytes
    val totalAudioNetworkBytes: StateFlow<Long> = audioPlayerManager.totalAudioNetworkBytes
    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode

    val appLanguage: StateFlow<AppLanguage> = settingsPreferences.appLanguage
    val audioSpeed: StateFlow<Float> = settingsPreferences.audioSpeed
    val sentenceAccent: StateFlow<Accent> = settingsPreferences.sentenceAccent
    val showArabicTranslations: StateFlow<Boolean> = settingsPreferences.showArabicTranslations
    val showMachineTranslationLabel: StateFlow<Boolean> = settingsPreferences.showMachineTranslationLabel
    val literalTranslation: StateFlow<Boolean> = settingsPreferences.literalTranslation

    val accountSession: StateFlow<AccountSession?> = accountRepository.session

    private val _adminPanelState = MutableStateFlow(AdminPanelUiState())
    val adminPanelState: StateFlow<AdminPanelUiState> = _adminPanelState.asStateFlow()

    private val adminQueryFlow = MutableStateFlow("")
    private var adminLoadJob: Job? = null

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _showDeleteAccountConfirm = MutableStateFlow(false)
    val showDeleteAccountConfirm: StateFlow<Boolean> = _showDeleteAccountConfirm.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        viewModelScope.launch {
            accountSession.collectLatest { session ->
                if (session?.isAdmin == true) {
                    loadAdminPanel(resetPage = false)
                } else {
                    adminLoadJob?.cancel()
                    adminQueryFlow.value = ""
                    _adminPanelState.value = AdminPanelUiState()
                }
            }
        }
        viewModelScope.launch {
            adminQueryFlow
                .debounce(350L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    if (accountSession.value?.isAdmin == true) {
                        fetchAdminUsers(query = query, page = 1, sortBy = _adminPanelState.value.sortBy)
                    }
                }
        }
    }

    fun onAdminSearchQueryChange(newQuery: String) {
        _adminPanelState.update { it.copy(searchQuery = newQuery, page = 1) }
        adminQueryFlow.value = newQuery
    }

    fun clearAdminSearch() {
        _adminPanelState.update { it.copy(searchQuery = "", page = 1) }
        adminQueryFlow.value = ""
        if (accountSession.value?.isAdmin == true) {
            fetchAdminUsers(query = "", page = 1, sortBy = _adminPanelState.value.sortBy)
        }
    }

    fun setAdminSort(sortBy: AdminUserSort) {
        if (_adminPanelState.value.sortBy == sortBy) return
        _adminPanelState.update { it.copy(sortBy = sortBy, page = 1) }
        if (accountSession.value?.isAdmin == true) {
            fetchAdminUsers(query = _adminPanelState.value.searchQuery, page = 1, sortBy = sortBy)
        }
    }

    fun goToPreviousAdminPage() {
        val current = _adminPanelState.value
        if (current.isLoading || current.page <= 1) return
        val prevPage = current.page - 1
        _adminPanelState.update { it.copy(page = prevPage) }
        fetchAdminUsers(query = current.searchQuery, page = prevPage, sortBy = current.sortBy)
    }

    fun goToNextAdminPage() {
        val current = _adminPanelState.value
        if (current.isLoading || current.page >= current.totalPages) return
        val nextPage = current.page + 1
        _adminPanelState.update { it.copy(page = nextPage) }
        fetchAdminUsers(query = current.searchQuery, page = nextPage, sortBy = current.sortBy)
    }

    fun loadAdminPanel(resetPage: Boolean = false) {
        if (accountSession.value?.isAdmin != true) return
        val current = _adminPanelState.value
        val targetPage = if (resetPage) 1 else current.page
        _adminPanelState.update { it.copy(page = targetPage) }
        fetchAdminUsers(query = current.searchQuery, page = targetPage, sortBy = current.sortBy, refreshTotalCount = true)
    }

    private fun fetchAdminUsers(
        query: String,
        page: Int,
        sortBy: AdminUserSort,
        refreshTotalCount: Boolean = false
    ) {
        adminLoadJob?.cancel()
        adminLoadJob = viewModelScope.launch {
            _adminPanelState.update { it.copy(isLoading = true, error = null) }
            if (refreshTotalCount || _adminPanelState.value.totalRegisteredUsers == null) {
                when (val countRes = accountRepository.adminCountUsers()) {
                    is AdminCountOutcome.Success -> {
                        _adminPanelState.update { it.copy(totalRegisteredUsers = countRes.totalUsers) }
                    }
                    is AdminCountOutcome.Error -> {
                        _adminPanelState.update { it.copy(isLoading = false, error = countRes.message) }
                        return@launch
                    }
                }
            }
            when (val listRes = accountRepository.adminListUsers(
                query = query,
                page = page,
                pageSize = 20,
                sortBy = sortBy.rpcValue
            )) {
                is AdminUsersOutcome.Success -> {
                    _adminPanelState.update { state ->
                        val updatedTotal = if (query.isBlank()) listRes.totalCount else state.totalRegisteredUsers
                        state.copy(
                            totalRegisteredUsers = updatedTotal,
                            filteredCount = listRes.totalCount,
                            page = listRes.page,
                            pageSize = listRes.pageSize,
                            users = listRes.users,
                            isLoading = false,
                            error = null
                        )
                    }
                }
                is AdminUsersOutcome.Error -> {
                    _adminPanelState.update { it.copy(isLoading = false, error = listRes.message) }
                }
            }
        }
    }

    fun notifyPhoneCopied(phoneE164: String) {
        _actionMessage.value = "Copied $phoneE164 • تم نسخ رقم الهاتف"
    }

    fun setAppLanguage(language: AppLanguage) {
        settingsPreferences.setAppLanguage(language)
    }

    fun setThemeMode(mode: ThemeMode) {
        themePreferences.setThemeMode(mode)
    }

    fun setAudioSpeed(speed: Float) {
        audioPlayerManager.setAudioSpeed(speed)
    }

    fun setSentenceAccent(accent: Accent) {
        settingsPreferences.setSentenceAccent(accent)
    }

    fun setShowArabicTranslations(show: Boolean) {
        settingsPreferences.setShowArabicTranslations(show)
    }

    fun setShowMachineTranslationLabel(show: Boolean) {
        settingsPreferences.setShowMachineTranslationLabel(show)
    }

    fun setLiteralTranslation(literal: Boolean) {
        settingsPreferences.setLiteralTranslation(literal)
    }

    fun checkForUpdateNow() {
        updateManager.checkForUpdate(force = true)
    }

    fun startOfflinePackDownload() {
        offlinePackManager.startDownload()
    }

    fun pauseOfflinePackDownload() {
        offlinePackManager.pauseDownload()
    }

    fun checkOfflinePackForUpdates() {
        offlinePackManager.checkForUpdates()
    }

    fun cancelOfflinePackDownload() {
        offlinePackManager.cancelDownload()
    }

    fun deleteOfflinePack() {
        offlinePackManager.deletePack()
        _actionMessage.value = "Pro Pack deleted"
    }

    fun startVoicePackDownload() {
        offlineVoicePackManager.startOrResumeDownload()
    }

    fun pauseVoicePackDownload() {
        offlineVoicePackManager.pauseDownload()
    }

    fun deleteVoicePack() {
        offlineVoicePackManager.deletePack()
        _actionMessage.value = "Offline Voice Pack deleted"
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearApiCache()
            _actionMessage.value = tr(
                appLanguage.value,
                "Dictionary cache cleared",
                "تم مسح ذاكرة التخزين المؤقت"
            )
        }
    }

    fun deleteHistoryItem(queryKey: String) {
        viewModelScope.launch {
            repository.deleteHistoryItem(queryKey)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _actionMessage.value = tr(
                appLanguage.value,
                "Search history cleared",
                "تم مسح سجل البحث"
            )
        }
    }

    fun signOut() {
        accountRepository.signOut()
    }

    fun openDeleteAccountConfirm() {
        _showDeleteAccountConfirm.value = true
    }

    fun dismissDeleteAccountConfirm() {
        if (!_isDeletingAccount.value) {
            _showDeleteAccountConfirm.value = false
        }
    }

    fun confirmDeleteAccount() {
        if (_isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            when (val result = accountRepository.deleteAccount()) {
                AccountDeleteResult.Deleted -> {
                    _isDeletingAccount.value = false
                    _showDeleteAccountConfirm.value = false
                }
                is AccountDeleteResult.Failed -> {
                    _isDeletingAccount.value = false
                    _showDeleteAccountConfirm.value = false
                    _actionMessage.value = result.message.combined()
                }
            }
        }
    }

    class Factory(
        private val repository: LexiconRepository,
        private val updateManager: AppUpdateManager,
        private val offlinePackManager: OfflinePackManager,
        private val offlineVoicePackManager: OfflineVoicePackManager,
        private val themePreferences: ThemePreferences,
        private val settingsPreferences: UserSettingsPreferences,
        private val audioPlayerManager: AudioPlayerManager,
        private val accountRepository: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MoreViewModel(
                repository = repository,
                updateManager = updateManager,
                offlinePackManager = offlinePackManager,
                offlineVoicePackManager = offlineVoicePackManager,
                themePreferences = themePreferences,
                settingsPreferences = settingsPreferences,
                audioPlayerManager = audioPlayerManager,
                accountRepository = accountRepository
            ) as T
        }
    }
}
