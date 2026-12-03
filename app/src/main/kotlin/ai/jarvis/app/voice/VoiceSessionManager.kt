package ai.jarvis.app.voice

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceSessionState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    INTERRUPTED,
    ERROR
}

class VoiceSessionManager(
    private val context: Context,
    val sttManager: SpeechRecognitionManager = SpeechRecognitionManager(context),
    val ttsManager: TextToSpeechManager = TextToSpeechManager(context)
) {

    companion object {
        private const val TAG = "VoiceSessionMgr"
    }

    private val _sessionState = MutableStateFlow(VoiceSessionState.IDLE)
    val sessionState: StateFlow<VoiceSessionState> = _sessionState.asStateFlow()

    private val _currentUtterance = MutableStateFlow("")
    val currentUtterance: StateFlow<String> = _currentUtterance.asStateFlow()

    private var activeSessionId: Long = 0L

    @Synchronized
    fun startSession(
        onRecognized: (String) -> Unit,
        onError: ((String) -> Unit)? = null,
        stopTts: Boolean = true
    ): Boolean {
        if (stopTts) {
            ttsManager.stopSpeaking()
        }
        activeSessionId = System.currentTimeMillis()
        val currentId = activeSessionId
        _sessionState.value = VoiceSessionState.LISTENING
        _currentUtterance.value = ""

        sttManager.startListening(
            onResult = { text ->
                if (activeSessionId == currentId) {
                    _currentUtterance.value = text
                    _sessionState.value = VoiceSessionState.IDLE
                    onRecognized(text)
                }
            },
            onPartial = { partial ->
                if (activeSessionId == currentId) {
                    _currentUtterance.value = partial
                }
            },
            onError = { err ->
                if (activeSessionId == currentId) {
                    _sessionState.value = VoiceSessionState.ERROR
                    onError?.invoke(err)
                    _sessionState.value = VoiceSessionState.IDLE
                }
            }
        )
        return true
    }

    fun speakResponse(
        text: String,
        allowElevenLabs: Boolean = true,
        onDone: (() -> Unit)? = null
    ) {
        _sessionState.value = VoiceSessionState.SPEAKING
        ttsManager.speak(
            text = text,
            allowElevenLabs = allowElevenLabs,
            onDone = {
                if (_sessionState.value == VoiceSessionState.SPEAKING) {
                    _sessionState.value = VoiceSessionState.IDLE
                }
                onDone?.invoke()
            }
        )
    }

    fun interruptOrStop() {
        if (_sessionState.value == VoiceSessionState.SPEAKING) {
            _sessionState.value = VoiceSessionState.INTERRUPTED
            ttsManager.stopSpeaking()
            _sessionState.value = VoiceSessionState.IDLE
        } else if (_sessionState.value == VoiceSessionState.LISTENING) {
            sttManager.stopListening()
            _sessionState.value = VoiceSessionState.IDLE
        }
    }

    fun endSession() {
        activeSessionId = 0L
        sttManager.cancel()
        ttsManager.stopSpeaking()
        _sessionState.value = VoiceSessionState.IDLE
    }

    fun destroy() {
        endSession()
        sttManager.destroy()
        ttsManager.destroy()
    }
}
