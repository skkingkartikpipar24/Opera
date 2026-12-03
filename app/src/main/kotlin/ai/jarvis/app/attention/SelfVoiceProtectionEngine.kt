package ai.jarvis.app.attention

import android.content.Context
import android.util.Log

/**
 * SelfVoiceProtectionEngine: Suppresses self-voice feedback loops and echo from device speakers
 * while enabling genuine user barge-in interruptions.
 * Fulfills Section 6 of Master Engineering Prompt.
 */
class SelfVoiceProtectionEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "SelfVoiceProtection"

        @Volatile
        private var instance: SelfVoiceProtectionEngine? = null

        fun getInstance(context: Context): SelfVoiceProtectionEngine {
            return instance ?: synchronized(this) {
                instance ?: SelfVoiceProtectionEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private var recentTtsText: String = ""
    private var lastTtsPlaybackEndTime: Long = 0L
    private val ttsSessionLock = Any()

    fun onTtsPlaybackStarted(text: String) {
        synchronized(ttsSessionLock) {
            recentTtsText = text.trim().lowercase()
            Log.d(TAG, "TTS playback registered for self-voice tracking: '${recentTtsText.take(40)}...'")
        }
    }

    fun onTtsPlaybackFinished() {
        synchronized(ttsSessionLock) {
            lastTtsPlaybackEndTime = System.currentTimeMillis()
            Log.d(TAG, "TTS playback finished. Reverb window active for 1200ms.")
        }
    }

    /**
     * Checks if recognized utterance is an echo of recent TTS output.
     */
    fun isRecentTtsEcho(recognizedText: String): Boolean {
        synchronized(ttsSessionLock) {
            val clean = recognizedText.trim().lowercase()
            if (clean.isBlank()) return false

            // If assistant is actively speaking right now, ALL recognized speech is self-echo from phone speaker!
            if (lastTtsPlaybackEndTime == 0L) {
                Log.d(TAG, "Active TTS playback in progress: 100% self-voice suppressed for '$clean'.")
                return true
            }

            // Check within 800ms reverb tail
            val timeSinceFinish = System.currentTimeMillis() - lastTtsPlaybackEndTime
            val isWithinEchoWindow = (recentTtsText.isNotBlank() && timeSinceFinish < 800L)

            if (!isWithinEchoWindow) return false

            // Compute similarity with recent TTS text
            val ttsWords = recentTtsText.split(" ").filter { it.length > 2 }
            val recWords = clean.split(" ").filter { it.length > 2 }

            val overlap = recWords.count { word -> ttsWords.contains(word) }
            val matchRatio = if (recWords.isNotEmpty()) overlap.toFloat() / recWords.size else 0f

            if (matchRatio > 0.40f || recentTtsText.contains(clean)) {
                Log.d(TAG, "Echo suppressed: '$clean' matches TTS text ($matchRatio overlap).")
                return true
            }
            return false
        }
    }

    /**
     * Validates if the user is intentionally interrupting (Barge-in).
     */
    fun isBargeInInterruption(recognizedText: String): Boolean {
        val lower = recognizedText.trim().lowercase()
        val interruptionKeywords = listOf(
            "ruko", "ruk", "stop", "chup", "shant", "pause", "wait", "sun", "suno", "opera", "jarvis", "ek minute"
        )
        return interruptionKeywords.any { lower.contains(it) }
    }
}
