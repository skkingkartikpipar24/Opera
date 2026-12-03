package ai.jarvis.app.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticCategory {
    VOICE_FILTER,
    SCREEN_INTERACTION,
    MEDIA_AUDIO,
    CALL_MANAGEMENT,
    TASK_EXECUTION,
    GEMINI_API
}

data class DiagnosticEvent(
    val timestamp: Long = System.currentTimeMillis(),
    val category: DiagnosticCategory,
    val title: String,
    val details: String,
    val level: String = "INFO"
) {
    val formattedTime: String
        get() = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))
}

object DeveloperDiagnosticsEngine {

    private const val MAX_LOGS = 200
    private val eventList = mutableListOf<DiagnosticEvent>()

    private val _eventsFlow = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val eventsFlow: StateFlow<List<DiagnosticEvent>> = _eventsFlow.asStateFlow()

    @Synchronized
    fun log(category: DiagnosticCategory, title: String, details: String, level: String = "INFO") {
        val event = DiagnosticEvent(
            category = category,
            title = title,
            details = details,
            level = level
        )
        eventList.add(event)
        if (eventList.size > MAX_LOGS) {
            eventList.removeAt(0)
        }
        _eventsFlow.value = eventList.toList()
    }

    fun logVoiceEvent(title: String, details: String) = log(DiagnosticCategory.VOICE_FILTER, title, details)
    fun logScreenEvent(title: String, details: String) = log(DiagnosticCategory.SCREEN_INTERACTION, title, details)
    fun logMediaEvent(title: String, details: String) = log(DiagnosticCategory.MEDIA_AUDIO, title, details)
    fun logCallEvent(title: String, details: String) = log(DiagnosticCategory.CALL_MANAGEMENT, title, details)
    fun logTaskEvent(title: String, details: String) = log(DiagnosticCategory.TASK_EXECUTION, title, details)
    fun logGeminiEvent(title: String, details: String) = log(DiagnosticCategory.GEMINI_API, title, details)
}
