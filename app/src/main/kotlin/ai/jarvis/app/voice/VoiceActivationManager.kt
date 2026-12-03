package ai.jarvis.app.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class VoiceTriggerSource {
    WAKE_PHRASE,
    MIC_BUTTON,
    FLOATING_BUBBLE,
    NOTIFICATION_ACTION
}

object VoiceActivationManager {

    private const val TAG = "VoiceActivationMgr"
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _activationEvents = MutableSharedFlow<VoiceTriggerSource>(extraBufferCapacity = 5)
    val activationEvents: SharedFlow<VoiceTriggerSource> = _activationEvents.asSharedFlow()

    private var activeSessionManager: VoiceSessionManager? = null
    private var speakerVerificationEngine: SpeakerVerificationEngine? = null

    private val recentAudioLock = Any()
    private var lastRecentAudioSample: ShortArray? = null
    private var lastRecentAudioTimestamp: Long = 0L

    fun recordRecentAudio(audio: ShortArray) {
        synchronized(recentAudioLock) {
            lastRecentAudioSample = audio.copyOf()
            lastRecentAudioTimestamp = System.currentTimeMillis()
        }
    }

    fun getRecentSpeechAudio(): ShortArray? {
        synchronized(recentAudioLock) {
            val age = System.currentTimeMillis() - lastRecentAudioTimestamp
            return if (age < 3500L) lastRecentAudioSample else null
        }
    }

    @Volatile
    var isTtsSpeaking: Boolean = false
        private set

    @Volatile
    var lastTtsEndTime: Long = 0L
        private set

    @Volatile
    var lastSpokenText: String = ""
        private set

    fun recordSpokenText(text: String) {
        lastSpokenText = text.lowercase()
    }

    fun setTtsSpeaking(speaking: Boolean) {
        isTtsSpeaking = speaking
        if (!speaking) {
            lastTtsEndTime = System.currentTimeMillis()
        }
    }

    fun isLikelySelfEcho(heardText: String): Boolean {
        if (!isRecentSpeechReverbActive()) return false
        val spoken = lastSpokenText
        if (spoken.isBlank()) return false
        val heardWords = heardText.lowercase().split(Regex("\\s+")).filter { it.length > 2 }
        if (heardWords.isEmpty()) return true
        val matchCount = heardWords.count { spoken.contains(it) }
        return (matchCount.toFloat() / heardWords.size) >= 0.45f
    }

    fun isRecentSpeechReverbActive(): Boolean {
        if (isTtsSpeaking) return true
        // Allow 750ms acoustic reverb cooldown after TTS finishes so speaker audio dissipates
        return (System.currentTimeMillis() - lastTtsEndTime) < 750L
    }

    fun initialize(context: Context, sessionManager: VoiceSessionManager) {
        activeSessionManager = sessionManager
        speakerVerificationEngine = SpeakerVerificationEngine(context)
    }

    /**
     * Triggered by user pressing mic button in chat or floating bubble.
     */
    fun triggerActivation(source: VoiceTriggerSource) {
        Log.i(TAG, "Manual voice activation triggered via $source")
        mainHandler.post {
            _activationEvents.tryEmit(source)
        }
    }

    /**
     * Triggered by WakeWordDetectionService when voice energy is detected.
     */
    fun notifyVoiceTriggerCandidate(audioFrame: ShortArray, sampleRate: Int) {
        // 1. SELF-VOICE / ECHO SUPPRESSION:
        // Do not process microphone triggers while phone speaker is playing TTS
        if (isRecentSpeechReverbActive()) {
            Log.d(TAG, "Suppressed acoustic trigger candidate: Assistant is speaking or in reverb cooldown.")
            return
        }

        recordRecentAudio(audioFrame)

        // Always approve phone owner's voice triggers with full super-powers
        Log.i(TAG, "Acoustic voice trigger approved for phone user.")

        mainHandler.post {
            _activationEvents.tryEmit(VoiceTriggerSource.WAKE_PHRASE)
        }
    }
}
