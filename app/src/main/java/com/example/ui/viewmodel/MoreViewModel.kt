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
import com.example.core.SearchTraceEvent
import com.example.core.SearchTraceLogger
import com.example.core.UpdateUiState
import com.example.core.AccountSession
import com.example.core.UserSettingsPreferences
import com.example.core.tr
import com.example.data.local.SearchHistoryEntity
import com.example.data.repository.AccountDeleteResult
import com.example.data.repository.AccountRepository
import com.example.data.repository.LexiconRepository
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val searchTraceEvents: StateFlow<List<SearchTraceEvent>> = SearchTraceLogger.events
    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode

    val appLanguage: StateFlow<AppLanguage> = settingsPreferences.appLanguage
    val highContrast: StateFlow<Boolean> = settingsPreferences.highContrast
    val audioSpeed: StateFlow<Float> = settingsPreferences.audioSpeed
    val sentenceAccent: StateFlow<Accent> = settingsPreferences.sentenceAccent
    val showArabicTranslations: StateFlow<Boolean> = settingsPreferences.showArabicTranslations
    val literalTranslation: StateFlow<Boolean> = settingsPreferences.literalTranslation
    val showVulgarMeanings: StateFlow<Boolean> = settingsPreferences.showVulgarMeanings
    val autoDownloadPacksOnWifi: StateFlow<Boolean> = settingsPreferences.autoDownloadPacksOnWifi

    val accountSession: StateFlow<AccountSession?> = accountRepository.session

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _showDeleteAccountConfirm = MutableStateFlow(false)
    val showDeleteAccountConfirm: StateFlow<Boolean> = _showDeleteAccountConfirm.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun setAppLanguage(language: AppLanguage) {
        settingsPreferences.setAppLanguage(language)
    }

    fun setThemeMode(mode: ThemeMode) {
        themePreferences.setThemeMode(mode)
    }

    fun setHighContrast(enabled: Boolean) {
        settingsPreferences.setHighContrast(enabled)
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

    fun setLiteralTranslation(literal: Boolean) {
        settingsPreferences.setLiteralTranslation(literal)
    }

    fun setShowVulgarMeanings(show: Boolean) {
        settingsPreferences.setShowVulgarMeanings(show)
    }

    fun setAutoDownloadPacksOnWifi(enabled: Boolean) {
        settingsPreferences.setAutoDownloadPacksOnWifi(enabled)
        offlinePackManager.syncAutoDownloadSchedule(enabled)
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
        _actionMessage.value = tr(
            appLanguage.value,
            "Pro Pack deleted",
            "تم حذف حزمة القاموس الاحترافية"
        )
    }

    fun startVoicePackDownload() {
        offlineVoicePackManager.startOrResumeDownload()
    }

    fun pauseVoicePackDownload() {
        offlineVoicePackManager.pauseDownload()
    }

    fun deleteVoicePack() {
        offlineVoicePackManager.deletePack()
        _actionMessage.value = tr(
            appLanguage.value,
            "Offline Voice Pack deleted",
            "تم حذف حزمة النطق بدون إنترنت"
        )
    }

    fun dismissActionMessage() {
        _actionMessage.value = null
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

    fun clearSearchTrace() {
        SearchTraceLogger.clear()
    }

    fun dumpSearchTraceText(): String = SearchTraceLogger.dumpText()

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
