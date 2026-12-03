package ai.jarvis.app.attention

import android.content.Context
import android.util.Log
import ai.jarvis.app.voice.multispeaker.MultiSpeakerRecognitionEngine
import ai.jarvis.app.voice.multispeaker.SpeakerIdentificationResult
import ai.jarvis.app.voice.multispeaker.SpeakerConfidenceState
import ai.jarvis.app.voice.environmental.EnvironmentalAudioAwarenessEngine
import ai.jarvis.app.voice.environmental.AudioSourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Standard Internal Attention States required by Section 7 of Master Engineering Prompt.
 */
enum class AttentionState {
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING,
    WAITING_FOR_USER,
    PAUSED,
    RECOVERING
}

/**
 * Attention decision outcome for an incoming utterance.
 */
sealed class AttentionDecision {
    data class AcceptInstruction(
        val cleanPrompt: String,
        val isTaskModifying: Boolean,
        val speaker: String
    ) : AttentionDecision()

    data class UserInterruption(
        val reason: String
    ) : AttentionDecision()

    data class IgnoreAndContinue(
        val reason: String
    ) : AttentionDecision()

    data class SuppressSelfVoice(
        val suppressedText: String
    ) : AttentionDecision()
}

/**
 * CentralAttentionController: Gating intelligence that determines:
 * 1. Who is speaking?
 * 2. Is speech directed at JARVIS?
 * 3. Is JARVIS currently speaking (self-voice echo)?
 * 4. Is a task already running?
 * 5. Should the active task continue uninterrupted?
 * Fulfills Section 5, 6 & 7 of Master Engineering Prompt.
 */
class CentralAttentionController private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CentralAttention"

        @Volatile
        private var instance: CentralAttentionController? = null

        fun getInstance(context: Context): CentralAttentionController {
            return instance ?: synchronized(this) {
                instance ?: CentralAttentionController(context.applicationContext).also { instance = it }
            }
        }
    }

    private val speakerEngine = MultiSpeakerRecognitionEngine(context)
    private val envAudioEngine = EnvironmentalAudioAwarenessEngine.getInstance(context)
    private val selfVoiceEngine = SelfVoiceProtectionEngine.getInstance(context)

    private val _currentState = MutableStateFlow(AttentionState.LISTENING)
    val currentState: StateFlow<AttentionState> = _currentState.asStateFlow()

    private val _isTaskRunning = MutableStateFlow(false)
    val isTaskRunning: StateFlow<Boolean> = _isTaskRunning.asStateFlow()

    private val _activeTaskDescription = MutableStateFlow<String?>(null)
    val activeTaskDescription: StateFlow<String?> = _activeTaskDescription.asStateFlow()

    fun setAttentionState(state: AttentionState) {
        Log.d(TAG, "Attention State transitioned: ${_currentState.value} -> $state")
        _currentState.value = state
    }

    fun notifyTaskStarted(taskDesc: String) {
        _isTaskRunning.value = true
        _activeTaskDescription.value = taskDesc
        setAttentionState(AttentionState.EXECUTING)
        Log.i(TAG, "Active Task Started: '$taskDesc'. Attention set to EXECUTING (background chatter protected).")
    }

    fun notifyTaskFinished() {
        _isTaskRunning.value = false
        _activeTaskDescription.value = null
        setAttentionState(AttentionState.LISTENING)
        Log.i(TAG, "Active Task Finished. Attention reverted to LISTENING.")
    }

    /**
     * Evaluates incoming raw recognized speech and decides whether to accept,
     * ignore, or handle as interruption.
     */
    fun evaluateIncomingUtterance(rawUtterance: String, audioSamples: ShortArray? = null): AttentionDecision {
        val clean = rawUtterance.trim()
        if (clean.isBlank()) {
            return AttentionDecision.IgnoreAndContinue("Empty speech utterance")
        }

        val lower = clean.lowercase(Locale.ROOT)

        // 1. Check Self-Voice Echo Protection (Section 6)
        if (_currentState.value == AttentionState.SPEAKING || selfVoiceEngine.isRecentTtsEcho(clean)) {
            // Check if user is interrupting (Barge-in)
            if (selfVoiceEngine.isBargeInInterruption(clean)) {
                Log.i(TAG, "Barge-in interruption detected during speaking: '$clean'")
                setAttentionState(AttentionState.LISTENING)
                return AttentionDecision.UserInterruption("Primary user interrupted speaking with: '$clean'")
            }
            Log.d(TAG, "Suppressed self-voice echo: '$clean'")
            return AttentionDecision.SuppressSelfVoice(clean)
        }

        // 2. Environmental Audio Check (TV, Music, Radio)
        val envState = envAudioEngine.audioState.value
        if (envState.isMusicPlaying || envState.primarySource == AudioSourceType.TELEVISION_AUDIO ||
            envState.primarySource == AudioSourceType.RADIO_AUDIO) {
            val isActionCommand = lower.contains("karo") || lower.contains("kholo") || lower.contains("chalao") ||
                    lower.contains("band") || lower.contains("jump") || lower.contains("slide") ||
                    lower.contains("left") || lower.contains("right") || lower.contains("play") ||
                    lower.contains("ruko") || lower.contains("stop") || lower.contains("home") ||
                    lower.contains("back") || lower.contains("bhejo") || lower.contains("likho") ||
                    hasExplicitWakeAddress(lower)
            if (!isActionCommand) {
                Log.d(TAG, "Ignored background media/TV speech: '$clean'")
                return AttentionDecision.IgnoreAndContinue("Background media/TV dialogue without wake address")
            }
        }

        // 3. Speaker Identification (Section 5)
        val speakerResult = if (audioSamples != null && audioSamples.isNotEmpty()) {
            speakerEngine.identifySpeaker(audioSamples)
        } else {
            SpeakerIdentificationResult(
                speaker = null,
                confidence = 0.85f,
                state = SpeakerConfidenceState.HIGH_CONFIDENCE,
                isPrimaryUser = true,
                isUnknownSpeaker = false,
                details = "Text evaluation"
            )
        }

        val speakerName = speakerResult.speaker?.name ?: if (speakerResult.isPrimaryUser) "Primary User" else "Unknown Speaker"

        // 4. Active Task Protection (Section 7 & 8)
        if (_isTaskRunning.value && _currentState.value == AttentionState.EXECUTING) {
            // Is user giving explicit stop or cancellation?
            if (isExplicitStopDirective(lower)) {
                Log.i(TAG, "Task cancellation directive received: '$clean'")
                return AttentionDecision.UserInterruption("User directed task cancellation")
            }

            // Is the speech explicitly directed at JARVIS with a command modification?
            if (hasExplicitWakeAddress(lower) && speakerResult.isPrimaryUser) {
                val stripped = stripWakeAddress(clean)
                Log.i(TAG, "Task modification received from primary user: '$stripped'")
                return AttentionDecision.AcceptInstruction(
                    cleanPrompt = stripped,
                    isTaskModifying = true,
                    speaker = speakerName
                )
            }

            // Unrelated background conversation while task is running -> IGNORE AND CONTINUE TASK!
            Log.i(TAG, "PROTECTED ACTIVE TASK: Ignoring background conversation '$clean' while task '${_activeTaskDescription.value}' is executing.")
            return AttentionDecision.IgnoreAndContinue("Active task protected from background speech")
        }

        // 5. Normal Conversation / Idle Attention Gate
        val hasWakeWord = hasExplicitWakeAddress(lower)
        val cleanPrompt = if (hasWakeWord) stripWakeAddress(clean) else clean

        // Accept instruction
        return AttentionDecision.AcceptInstruction(
            cleanPrompt = cleanPrompt.ifBlank { clean },
            isTaskModifying = false,
            speaker = speakerName
        )
    }

    private fun hasExplicitWakeAddress(text: String): Boolean {
        return text.contains("suno opera") ||
                text.contains("suno popera") ||
                text.contains("hey opera") ||
                text.contains("hello opera") ||
                text.contains("jarvis") ||
                text.contains("opera") ||
                text.contains("ओपेरा") ||
                text.contains("सुनो ओपेरा") ||
                text.contains("सुनो")
    }

    private fun stripWakeAddress(text: String): String {
        val regex = Regex("(?i)^(suno\\s+opera|suno\\s+popera|sun\\s+opera|hey\\s+opera|hello\\s+opera|jarvis|opera|सुनो\\s+ओपेरा|सुनो\\s+पोपेरा|ओपेरा|सुनो)[,\\s:]*", RegexOption.IGNORE_CASE)
        return text.replace(regex, "").trim()
    }

    private fun isExplicitStopDirective(text: String): Boolean {
        return text.contains("ruko") ||
                text.contains("ruk jao") ||
                text.contains("stop") ||
                text.contains("pause") ||
                text.contains("cancel") ||
                text.contains("band karo") ||
                text.contains("rehne do") ||
                text.contains("mat karo")
    }
}
