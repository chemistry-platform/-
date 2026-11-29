package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.GrammarRepository
import com.example.domain.model.GrammarLesson
import com.example.domain.model.GrammarQuestion
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GrammarHomeViewModel(
    private val repository: GrammarRepository
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureAssetsLoaded()
        }
    }

    val isLoaded: StateFlow<Boolean> = repository.isLoaded

    val searchQuery: StateFlow<String> = repository.searchQuery
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), "")

    val selectedCategory: StateFlow<String?> = repository.selectedCategory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val selectedLevel: StateFlow<String?> = repository.selectedLevel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val selectedCurriculum: StateFlow<String?> = repository.selectedCurriculum
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val categories: StateFlow<List<String>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val lessons: StateFlow<List<GrammarLesson>> = repository.observeFilteredLessons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun updateSearchQuery(query: String) {
        repository.updateSearchQuery(query)
    }

    fun setCategory(category: String?) {
        repository.setCategory(category)
    }

    fun setLevel(level: String?) {
        repository.setLevel(level)
    }

    fun setCurriculum(curriculum: String?) {
        repository.setCurriculum(curriculum)
    }

    fun clearFilters() {
        repository.clearFilters()
    }

    fun getLessonById(id: String): GrammarLesson? = repository.getLessonById(id)

    fun getQuestionsForLesson(lessonId: String): List<GrammarQuestion> = repository.getQuestionsForLesson(lessonId)

    fun questionCountForLesson(lessonId: String): Int = repository.getQuestionsForLesson(lessonId).size

    class Factory(
        private val repository: GrammarRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GrammarHomeViewModel(repository) as T
        }
    }
}
