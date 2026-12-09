package com.example.core

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class SearchTraceEvent(
    val id: Long,
    val timestampMs: Long,
    val source: String,
    val event: String,
    val detail: String
) {
    fun formattedLine(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val ts = fmt.format(Date(timestampMs))
        return "[$ts] $source · $event: $detail"
    }
}

/**
 * Thread-safe ring buffer (max 30 events) capturing keystroke -> submit -> lookup -> commit
 * transitions for real-device diagnostics in MoreScreen ("Search trace").
 */
object SearchTraceLogger {
    private const val MAX_EVENTS = 30
    private val lock = Any()
    private val buffer = ArrayDeque<SearchTraceEvent>(MAX_EVENTS)
    private var nextId = 1L

    private val _events = MutableStateFlow<List<SearchTraceEvent>>(emptyList())
    val events: StateFlow<List<SearchTraceEvent>> = _events.asStateFlow()

    fun log(source: String, event: String, detail: String = "") {
        val item = synchronized(lock) {
            val entry = SearchTraceEvent(
                id = nextId++,
                timestampMs = System.currentTimeMillis(),
                source = source,
                event = event,
                detail = detail
            )
            if (buffer.size >= MAX_EVENTS) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            buffer.toList()
        }
        _events.value = item
    }

    fun snapshot(): List<SearchTraceEvent> = synchronized(lock) { buffer.toList() }

    fun dumpText(): String = snapshot().joinToString("\n") { it.formattedLine() }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
        }
        _events.value = emptyList()
    }
}
