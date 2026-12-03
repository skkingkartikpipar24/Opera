package ai.jarvis.app.voice.dualaudio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.io.File

/**
 * NonIntrusiveSpeechEngine: Manages assistant speech output with minimal external media disruption.
 * Respects external media by requesting gentle transient ducking focus and restoring immediately.
 */
class NonIntrusiveSpeechEngine(
    private val context: Context,
    private val mediaProtectionEngine: MediaPlaybackProtectionEngine,
    private val selfVoiceExclusion: SelfVoiceExclusionEngine
) {

    companion object {
        private const val TAG = "NonIntrusiveSpeech"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeMediaPlayer: MediaPlayer? = null
    private var currentSessionId: String? = null

    @Volatile
    var isSpeaking: Boolean = false
        private set

    /**
     * Plays generated audio file non-intrusively.
     */
    fun playSpeechAudio(
        audioFile: File,
        spokenText: String,
        canDuck: Boolean = true,
        onDone: () -> Unit
    ) {
        mainHandler.post {
            stopCurrentSpeech()

            mediaProtectionEngine.ensureNormalAudioMode()
            mediaProtectionEngine.requestTransientTtsFocus(canDuck = canDuck)

            val sessionId = selfVoiceExclusion.onTtsPlaybackStarted(spokenText)
            currentSessionId = sessionId
            isSpeaking = true

            try {
                activeMediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(audioFile.absolutePath)
                    setOnCompletionListener {
                        finishPlayback(sessionId, audioFile, onDone)
                    }
                    setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error: what=$what, extra=$extra")
                        finishPlayback(sessionId, audioFile, onDone)
                        true
                    }
                    prepare()
                    start()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start speech playback: ${e.message}", e)
                finishPlayback(sessionId, audioFile, onDone)
            }
        }
    }

    private fun finishPlayback(sessionId: String, audioFile: File?, onDone: () -> Unit) {
        isSpeaking = false
        selfVoiceExclusion.onTtsPlaybackFinished(sessionId)
        currentSessionId = null

        try {
            activeMediaPlayer?.release()
        } catch (_: Exception) {}
        activeMediaPlayer = null

        if (audioFile != null && audioFile.exists()) {
            try { audioFile.delete() } catch (_: Exception) {}
        }

        mediaProtectionEngine.releaseTransientTtsFocus()
        onDone()
    }

    /**
     * Instantly aborts playback on user barge-in ("JARVIS ruk jao!").
     */
    fun stopCurrentSpeech() {
        mainHandler.post {
            val sessionId = currentSessionId
            if (sessionId != null) {
                selfVoiceExclusion.onTtsPlaybackFinished(sessionId)
                currentSessionId = null
            }
            isSpeaking = false

            try {
                if (activeMediaPlayer?.isPlaying == true) {
                    activeMediaPlayer?.stop()
                }
                activeMediaPlayer?.release()
            } catch (_: Exception) {}
            activeMediaPlayer = null

            mediaProtectionEngine.releaseTransientTtsFocus()
            Log.d(TAG, "Speech stopped immediately via barge-in.")
        }
    }
}
