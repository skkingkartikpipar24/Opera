package ai.jarvis.app.voice.dualaudio

import android.util.Log
import java.util.Locale
import java.util.UUID

enum class AudioClassificationState {
    JARVIS_SELF_VOICE,
    PRIMARY_USER_VOICE,
    ENROLLED_SPEAKER_VOICE,
    UNKNOWN_SPEAKER,
    BACKGROUND_MEDIA,
    UNCERTAIN_AUDIO
}

data class TtsPlaybackSession(
    val sessionId: String = UUID.randomUUID().toString(),
    val text: String,
    val startTimeMs: Long = System.currentTimeMillis(),
    var endTimeMs: Long? = null,
    val normalizedTokens: Set<String> = tokenize(text)
) {
    companion object {
        fun tokenize(str: String): Set<String> {
            val clean = str.lowercase(Locale.ROOT)
                .replace(Regex("""[^a-z0-9\u0900-\u097F\s]"""), " ")
            return clean.split(Regex("""\s+""")).filter { it.length > 2 }.toSet()
        }
    }
}

/**
 * SelfVoiceExclusionEngine: Prevents JARVIS from listening to its own Text-to-Speech output
 * and interpreting it as a new user message or wake-word activation, while fully preserving
 * immediate user barge-in capability ("JARVIS ruk jao!", "Stop", etc.).
 */
class SelfVoiceExclusionEngine {

    companion object {
        private const val TAG = "SelfVoiceExclusion"
        private const val REVERBERATION_GUARD_MS = 2500L

        // Common verbal stop / barge-in keywords
        val BARGE_IN_TRIGGER_KEYWORDS = setOf(
            "ruk", "ruko", "ruk jao", "stop", "chup", "shant", "shant ho jao",
            "ek minute", "meri baat suno", "band karo", "pause", "cancel"
        )
    }

    @Volatile
    private var activeSession: TtsPlaybackSession? = null

    @Volatile
    private var lastCompletedSession: TtsPlaybackSession? = null

    private val playbackLock = Any()

    /**
     * Call when TTS playback begins.
     */
    fun onTtsPlaybackStarted(text: String): String {
        synchronized(playbackLock) {
            val session = TtsPlaybackSession(text = text)
            activeSession = session
            Log.d(TAG, "TTS playback session started: ${session.sessionId} -> '$text'")
            return session.sessionId
        }
    }

    /**
     * Call when TTS playback ends.
     */
    fun onTtsPlaybackFinished(sessionId: String) {
        synchronized(playbackLock) {
            if (activeSession?.sessionId == sessionId) {
                val finished = activeSession?.copy(endTimeMs = System.currentTimeMillis())
                lastCompletedSession = finished
                activeSession = null
                Log.d(TAG, "TTS playback session completed: $sessionId")
            }
        }
    }

    /**
     * Returns true if JARVIS is currently actively outputting speech.
     */
    fun isTtsActive(): Boolean = activeSession != null

    /**
     * Returns true if audio belongs to JARVIS's own generated TTS speech,
     * UNLESS the input represents an explicit user barge-in command.
     */
    fun isSelfVoice(transcript: String): Boolean {
        val cleanInput = transcript.lowercase(Locale.ROOT).trim()
        if (cleanInput.isBlank()) return false

        // 1. First priority: Check if user is issuing a barge-in interruption command!
        // A user saying "Stop", "JARVIS ruko", or "Meri baat suno" must NEVER be classified as self-voice.
        if (isUserBargeInCommand(cleanInput)) {
            Log.i(TAG, "User barge-in keyword detected ('$cleanInput'). NOT self-voice.")
            return false
        }

        val now = System.currentTimeMillis()
        val current = activeSession
        val last = lastCompletedSession

        // Check if TTS is currently active OR finished within the reverberation guard window
        val isWithinTtsWindow = (current != null) || (last != null && (now - (last.endTimeMs ?: now)) < REVERBERATION_GUARD_MS)
        if (!isWithinTtsWindow) {
            return false
        }

        val sessionToCheck = current ?: last ?: return false
        val spokenText = sessionToCheck.text.lowercase(Locale.ROOT)

        // A. Direct substring match
        val cleanSpoken = spokenText.replace(Regex("""[^a-z0-9\u0900-\u097F\s]"""), " ").trim()
        val cleanTranscript = cleanInput.replace(Regex("""[^a-z0-9\u0900-\u097F\s]"""), " ").trim()

        if (cleanSpoken.contains(cleanTranscript) || cleanTranscript.contains(cleanSpoken)) {
            Log.w(TAG, "Self-Voice excluded via substring match: '$transcript'")
            return true
        }

        // B. Word token overlap (>35% of recognized words are present in assistant's active speech)
        val inputTokens = TtsPlaybackSession.tokenize(cleanInput)
        if (inputTokens.isNotEmpty()) {
            val overlapCount = inputTokens.count { sessionToCheck.normalizedTokens.contains(it) }
            val overlapRatio = overlapCount.toFloat() / inputTokens.size
            if (overlapRatio >= 0.35f) {
                Log.w(TAG, "Self-Voice excluded via token overlap (${(overlapRatio * 100).toInt()}%): '$transcript'")
                return true
            }
        }

        return false
    }

    /**
     * Checks if the transcript contains a spoken user barge-in keyword.
     */
    fun isUserBargeInCommand(transcript: String): Boolean {
        val clean = transcript.lowercase(Locale.ROOT)
        return BARGE_IN_TRIGGER_KEYWORDS.any { clean.contains(it) }
    }

    /**
     * Classifies audio based on playback state, speaker identification, and content.
     */
    fun classifyAudio(
        transcript: String,
        isEnrolledSpeaker: Boolean,
        isPrimaryUser: Boolean,
        isMediaActive: Boolean
    ): AudioClassificationState {
        if (isSelfVoice(transcript)) {
            return AudioClassificationState.JARVIS_SELF_VOICE
        }

        if (isPrimaryUser) {
            return AudioClassificationState.PRIMARY_USER_VOICE
        }

        if (isEnrolledSpeaker) {
            return AudioClassificationState.ENROLLED_SPEAKER_VOICE
        }

        if (isMediaActive && !transcript.contains("suno opera", ignoreCase = true) && !transcript.contains("opera", ignoreCase = true)) {
            return AudioClassificationState.BACKGROUND_MEDIA
        }

        if (transcript.length < 3) {
            return AudioClassificationState.UNCERTAIN_AUDIO
        }

        return AudioClassificationState.UNKNOWN_SPEAKER
    }
}
