package ai.jarvis.app.floating

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live Closed-Caption (CC) & Real-Time Progress HUD State Manager.
 * Coordinates real-time speech subtitles and live task / self-edit % progress.
 */
object LiveCaptionManager {

    enum class Speaker {
        NONE,
        USER,
        ASSISTANT
    }

    data class CaptionState(
        val speaker: Speaker = Speaker.NONE,
        val text: String = "",
        val isListening: Boolean = false,
        val isProcessing: Boolean = false,
        val isSpeaking: Boolean = false,
        val progressPercent: Int? = null,
        val progressLabel: String = "",
        val isMonitorOnline: Boolean = false,
        val monitorSummary: String = "",
        val timestamp: Long = System.currentTimeMillis()
    )

    private val _captionState = MutableStateFlow(CaptionState())
    val captionState: StateFlow<CaptionState> = _captionState.asStateFlow()

    fun setMonitorOnline(online: Boolean, summary: String = "") {
        val current = _captionState.value
        _captionState.value = current.copy(
            isMonitorOnline = online,
            monitorSummary = if (online) summary.trim() else "",
            timestamp = System.currentTimeMillis()
        )
    }

    fun onUserSpeaking(spokenText: String) {
        val clean = spokenText.trim()
        if (clean.isNotBlank()) {
            val cur = _captionState.value
            _captionState.value = CaptionState(
                speaker = Speaker.USER,
                text = clean,
                isListening = true,
                isProcessing = false,
                isSpeaking = false,
                progressPercent = null,
                progressLabel = "",
                isMonitorOnline = cur.isMonitorOnline,
                monitorSummary = cur.monitorSummary,
                timestamp = System.currentTimeMillis()
            )
        }
    }

    fun onProcessing(label: String = "Thinking...") {
        _captionState.value = _captionState.value.copy(
            isProcessing = true,
            isListening = false,
            isSpeaking = false,
            progressPercent = _captionState.value.progressPercent ?: 10,
            progressLabel = label
        )
    }

    fun onProgress(percent: Int, label: String) {
        val clamped = percent.coerceIn(0, 100)
        _captionState.value = _captionState.value.copy(
            speaker = Speaker.NONE,
            text = label,
            isListening = false,
            isProcessing = clamped < 100,
            isSpeaking = false,
            progressPercent = clamped,
            progressLabel = label.trim(),
            timestamp = System.currentTimeMillis()
        )
    }

    fun clearProgress() {
        val current = _captionState.value
        _captionState.value = current.copy(
            progressPercent = null,
            progressLabel = "",
            isProcessing = false
        )
    }

    fun onAssistantSpeaking(speechText: String) {
        val clean = speechText.trim()
        if (clean.isNotBlank()) {
            val cur = _captionState.value
            val hadProgress = cur.progressPercent != null
            _captionState.value = CaptionState(
                speaker = Speaker.ASSISTANT,
                text = clean,
                isListening = false,
                isProcessing = false,
                isSpeaking = true,
                progressPercent = if (hadProgress) 100 else null,
                progressLabel = if (hadProgress) "100%" else "",
                isMonitorOnline = cur.isMonitorOnline,
                monitorSummary = cur.monitorSummary,
                timestamp = System.currentTimeMillis()
            )
        }
    }

    fun onIdle() {
        val current = _captionState.value
        _captionState.value = current.copy(
            isListening = false,
            isProcessing = false,
            isSpeaking = false,
            progressPercent = null,
            progressLabel = ""
        )
    }

    fun clear() {
        _captionState.value = CaptionState()
    }
}
