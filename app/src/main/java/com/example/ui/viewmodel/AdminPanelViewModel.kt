package com.example.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.core.AccountSession
import com.example.core.BilingualMessage
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUserRecord
import com.example.data.remote.AdminUsersOutcome
import com.example.data.repository.AccountRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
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
    val error: BilingualMessage? = null,
    val copiedNotice: BilingualMessage? = null
) {
    val totalPages: Int
        get() = if (filteredCount <= 0) 1 else ((filteredCount + pageSize - 1) / pageSize)
}

@OptIn(FlowPreview::class)
class AdminPanelViewModel(
    private val accountRepository: AccountRepository,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    val accountSession: StateFlow<AccountSession?> = accountRepository.session

    private val initialQuery = savedStateHandle.get<String>(KEY_SEARCH_QUERY).orEmpty()
    private val initialPage = (savedStateHandle.get<Int>(KEY_PAGE) ?: 1).coerceAtLeast(1)
    private val initialSort = savedStateHandle.get<String>(KEY_SORT_BY)
        ?.let { raw -> AdminUserSort.entries.firstOrNull { it.rpcValue == raw } }
        ?: AdminUserSort.NEWEST

    private val _uiState = MutableStateFlow(
        AdminPanelUiState(
            searchQuery = initialQuery,
            page = initialPage,
            sortBy = initialSort
        )
    )
    val uiState: StateFlow<AdminPanelUiState> = _uiState.asStateFlow()

    private val queryFlow = MutableStateFlow(initialQuery)
    private var loadJob: Job? = null
    private var isInitialEmission = true

    init {
        viewModelScope.launch {
            accountSession.collectLatest { session ->
                if (session?.isAdmin == true) {
                    val current = _uiState.value
                    fetchUsers(
                        query = current.searchQuery,
                        page = current.page,
                        sortBy = current.sortBy,
                        refreshTotalCount = true
                    )
                } else {
                    loadJob?.cancel()
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
        viewModelScope.launch {
            queryFlow
                .debounce(350L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    if (isInitialEmission) {
                        isInitialEmission = false
                        return@collectLatest
                    }
                    if (accountSession.value?.isAdmin == true) {
                        fetchUsers(
                            query = query,
                            page = _uiState.value.page,
                            sortBy = _uiState.value.sortBy
                        )
                    }
                }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        savedStateHandle[KEY_SEARCH_QUERY] = newQuery
        savedStateHandle[KEY_PAGE] = 1
        _uiState.update { it.copy(searchQuery = newQuery, page = 1) }
        queryFlow.value = newQuery
    }

    fun clearSearch() {
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        savedStateHandle[KEY_PAGE] = 1
        _uiState.update { it.copy(searchQuery = "", page = 1) }
        isInitialEmission = false
        queryFlow.value = ""
        if (accountSession.value?.isAdmin == true) {
            fetchUsers(query = "", page = 1, sortBy = _uiState.value.sortBy)
        }
    }

    fun setSort(sortBy: AdminUserSort) {
        if (_uiState.value.sortBy == sortBy) return
        savedStateHandle[KEY_SORT_BY] = sortBy.rpcValue
        savedStateHandle[KEY_PAGE] = 1
        _uiState.update { it.copy(sortBy = sortBy, page = 1) }
        if (accountSession.value?.isAdmin == true) {
            fetchUsers(query = _uiState.value.searchQuery, page = 1, sortBy = sortBy)
        }
    }

    fun goToPreviousPage() {
        val current = _uiState.value
        if (current.isLoading || current.page <= 1) return
        val prevPage = current.page - 1
        savedStateHandle[KEY_PAGE] = prevPage
        _uiState.update { it.copy(page = prevPage) }
        fetchUsers(query = current.searchQuery, page = prevPage, sortBy = current.sortBy)
    }

    fun goToNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.page >= current.totalPages) return
        val nextPage = current.page + 1
        savedStateHandle[KEY_PAGE] = nextPage
        _uiState.update { it.copy(page = nextPage) }
        fetchUsers(query = current.searchQuery, page = nextPage, sortBy = current.sortBy)
    }

    fun refresh() {
        if (accountSession.value?.isAdmin != true) return
        val current = _uiState.value
        fetchUsers(
            query = current.searchQuery,
            page = current.page,
            sortBy = current.sortBy,
            refreshTotalCount = true
        )
    }

    fun notifyPhoneCopied(phoneE164: String) {
        _uiState.update {
            it.copy(
                copiedNotice = BilingualMessage(
                    en = "Copied $phoneE164",
                    ar = "تم نسخ رقم الهاتف"
                )
            )
        }
    }

    fun dismissCopiedNotice() {
        _uiState.update { it.copy(copiedNotice = null) }
    }

    private fun fetchUsers(
        query: String,
        page: Int,
        sortBy: AdminUserSort,
        refreshTotalCount: Boolean = false
    ) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            if (refreshTotalCount || _uiState.value.totalRegisteredUsers == null) {
                when (val countRes = accountRepository.adminCountUsers()) {
                    is AdminCountOutcome.Success -> {
                        _uiState.update { it.copy(totalRegisteredUsers = countRes.totalUsers) }
                    }
                    is AdminCountOutcome.Error -> {
                        _uiState.update { it.copy(isLoading = false, error = countRes.message) }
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
                    savedStateHandle[KEY_PAGE] = listRes.page
                    _uiState.update { state ->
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
                    _uiState.update { it.copy(isLoading = false, error = listRes.message) }
                }
            }
        }
    }

    class Factory(
        private val accountRepository: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            val savedStateHandle = extras.createSavedStateHandle()
            return AdminPanelViewModel(
                accountRepository = accountRepository,
                savedStateHandle = savedStateHandle
            ) as T
        }
    }

    private companion object {
        const val KEY_SEARCH_QUERY = "admin_search_query"
        const val KEY_PAGE = "admin_page"
        const val KEY_SORT_BY = "admin_sort_by"
    }
}
