package com.example.data.repository

import android.content.Context
import com.example.core.ArabicTextUtils
import com.example.domain.model.GrammarLesson
import com.example.domain.model.GrammarQuestion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.util.Locale
import java.util.zip.GZIPInputStream

class GrammarRepository(
    private val context: Context? = null
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _lessons = MutableStateFlow(GrammarCoreData.getCoreLessons())
    private val _questions = MutableStateFlow(GrammarCoreData.getCoreQuestions())
    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()
    private val loadMutex = Mutex()

    @Volatile
    private var lessonMap: Map<String, GrammarLesson> =
        _lessons.value.associateBy { it.id }

    @Volatile
    private var questionsByLessonMap: Map<String, List<GrammarQuestion>> =
        _questions.value.groupBy { it.lessonId }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _selectedLevel = MutableStateFlow<String?>(null)
    val selectedLevel: StateFlow<String?> = _selectedLevel.asStateFlow()

    private val _selectedCurriculum = MutableStateFlow<String?>(null)
    val selectedCurriculum: StateFlow<String?> = _selectedCurriculum.asStateFlow()

    init {
        if (context != null) {
            scope.launch {
                ensureAssetsLoaded()
            }
        } else {
            _isLoaded.value = true
        }
    }

    suspend fun ensureAssetsLoaded() {
        if (_isLoaded.value || context == null) return
        loadMutex.withLock {
            if (_isLoaded.value) return
            withContext(Dispatchers.IO) {
                val assetLessons = loadAssetList<GrammarLesson>("grammar_lessons.json")
                val assetQuestions = loadAssetList<GrammarQuestion>("grammar_questions.json")

            val mergedLessons = if (assetLessons.isNotEmpty()) {
                val byId = LinkedHashMap<String, GrammarLesson>(assetLessons.size + 4)
                assetLessons.forEach { byId[it.id] = it }
                GrammarCoreData.getCoreLessons().forEach { core ->
                    if (!byId.containsKey(core.id)) {
                        byId[core.id] = core
                    }
                }
                byId.values.toList()
            } else {
                GrammarCoreData.getCoreLessons()
            }

            val mergedQuestions = if (assetQuestions.isNotEmpty()) {
                val byId = LinkedHashMap<String, GrammarQuestion>(assetQuestions.size + 8)
                assetQuestions.forEach { byId[it.id] = it }
                GrammarCoreData.getCoreQuestions().forEach { core ->
                    if (!byId.containsKey(core.id)) {
                        byId[core.id] = core
                    }
                }
                byId.values.toList()
            } else {
                GrammarCoreData.getCoreQuestions()
            }

                lessonMap = mergedLessons.associateBy { it.id }
                questionsByLessonMap = mergedQuestions.groupBy { it.lessonId }
                _lessons.value = mergedLessons
                _questions.value = mergedQuestions
                _isLoaded.value = true
            }
        }
    }

    private inline fun <reified T> loadAssetList(baseFileName: String): List<T> {
        val ctx = context ?: return emptyList()
        val candidates = listOf(baseFileName, "$baseFileName.gz")
        for (candidate in candidates) {
            val decoded = runCatching {
                ctx.assets.open(candidate).use { raw ->
                    val buffered = BufferedInputStream(raw, 8192)
                    buffered.mark(2)
                    val b0 = buffered.read()
                    val b1 = buffered.read()
                    buffered.reset()
                    val stream = if (b0 == 0x1f && b1 == 0x8b) {
                        GZIPInputStream(buffered)
                    } else {
                        buffered
                    }
                    stream.bufferedReader(Charsets.UTF_8).use { reader ->
                        json.decodeFromString<List<T>>(reader.readText())
                    }
                }
            }.getOrNull()
            if (!decoded.isNullOrEmpty()) return decoded
        }
        return emptyList()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setCategory(category: String?) {
        _selectedCategory.value = category
    }

    fun setLevel(level: String?) {
        _selectedLevel.value = level
    }

    fun setCurriculum(curriculum: String?) {
        _selectedCurriculum.value = curriculum
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _selectedCategory.value = null
        _selectedLevel.value = null
        _selectedCurriculum.value = null
    }

    fun observeCategories(): Flow<List<String>> {
        return combine(_lessons) { (list) ->
            list.map { it.category }.distinct()
        }
    }

    fun observeFilteredLessons(): Flow<List<GrammarLesson>> {
        return combine(
            _lessons,
            _searchQuery,
            _selectedCategory,
            _selectedLevel,
            _selectedCurriculum
        ) { allLessons, q, cat, lvl, curr ->
            val trimmed = q.trim()
            val queryLower = trimmed.lowercase(Locale.US)
            val isArabicQuery = ArabicTextUtils.containsArabicLetters(trimmed)
            val queryNormAr = if (isArabicQuery) {
                ArabicTextUtils.normalizeArabicForMatching(trimmed)
            } else {
                ""
            }

            val filtered = allLessons.filter { lesson ->
                val matchesCat = cat == null || lesson.category.equals(cat, ignoreCase = true)
                val matchesLvl = lvl == null || lesson.level.equals(lvl, ignoreCase = true)
                val matchesCurr = curr == null || lesson.curriculum.equals(curr, ignoreCase = true)
                if (!matchesCat || !matchesLvl || !matchesCurr) return@filter false

                if (trimmed.isEmpty()) return@filter true

                if (isArabicQuery) {
                    val titleArNorm = ArabicTextUtils.normalizeArabicForMatching(lesson.titleAr)
                    val overviewArNorm = ArabicTextUtils.normalizeArabicForMatching(lesson.overviewAr)
                    val catNorm = ArabicTextUtils.normalizeArabicForMatching(lesson.category)
                    titleArNorm.contains(queryNormAr) ||
                        overviewArNorm.contains(queryNormAr) ||
                        catNorm.contains(queryNormAr) ||
                        lesson.aliasesAr.any {
                            ArabicTextUtils.normalizeArabicForMatching(it).contains(queryNormAr)
                        }
                } else {
                    lesson.titleEn.lowercase(Locale.US).contains(queryLower) ||
                        lesson.overviewEn.lowercase(Locale.US).contains(queryLower) ||
                        lesson.category.lowercase(Locale.US).contains(queryLower) ||
                        lesson.aliasesEn.any { it.lowercase(Locale.US).contains(queryLower) }
                }
            }

            if (trimmed.isEmpty()) {
                filtered
            } else {
                filtered.sortedWith(
                    compareByDescending<GrammarLesson> { lesson ->
                        if (isArabicQuery) {
                            val titleNorm = ArabicTextUtils.normalizeArabicForMatching(lesson.titleAr)
                            when {
                                titleNorm == queryNormAr -> 100
                                lesson.aliasesAr.any { ArabicTextUtils.normalizeArabicForMatching(it) == queryNormAr } -> 90
                                titleNorm.startsWith(queryNormAr) -> 70
                                lesson.aliasesAr.any { ArabicTextUtils.normalizeArabicForMatching(it).startsWith(queryNormAr) } -> 60
                                else -> 10
                            }
                        } else {
                            val titleLow = lesson.titleEn.lowercase(Locale.US)
                            when {
                                titleLow == queryLower -> 100
                                lesson.aliasesEn.any { it.equals(queryLower, ignoreCase = true) } -> 90
                                titleLow.startsWith(queryLower) -> 70
                                lesson.aliasesEn.any { it.lowercase(Locale.US).startsWith(queryLower) } -> 60
                                else -> 10
                            }
                        }
                    }
                )
            }
        }
    }

    fun getLessonById(id: String): GrammarLesson? {
        return lessonMap[id] ?: _lessons.value.firstOrNull { it.id == id }
    }

    fun getQuestionsForLesson(lessonId: String): List<GrammarQuestion> {
        return questionsByLessonMap[lessonId] ?: _questions.value.filter { it.lessonId == lessonId }
    }

    fun getQuestionCountMap(): Map<String, Int> {
        return questionsByLessonMap.mapValues { it.value.size }
    }

    fun getTotalLessonCount(): Int = _lessons.value.size

    fun getAllQuestions(): List<GrammarQuestion> = _questions.value
}
