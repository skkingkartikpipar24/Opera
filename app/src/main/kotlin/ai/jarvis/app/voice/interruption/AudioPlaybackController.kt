package ai.jarvis.app.voice.interruption

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Log

/**
 * AudioPlaybackController: Provides seamless, pop-free audio ducking and
 * sub-40ms rapid fade-out when an enrolled speaker interrupts the assistant.
 */
class AudioPlaybackController {

    companion object {
        private const val TAG = "AudioPlaybackCtrl"
        private const val FADE_OUT_DURATION_MS = 35L
        private const val FADE_STEPS = 5
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    fun fastFadeOutAndStop(
        mediaPlayer: MediaPlayer?,
        ttsEngine: TextToSpeech?,
        onStopped: () -> Unit
    ) {
        if (mediaPlayer == null && ttsEngine == null) {
            onStopped()
            return
        }

        mainHandler.post {
            try {
                // If MediaPlayer is active, execute quick stepped volume attenuation
                if (mediaPlayer?.isPlaying == true) {
                    val stepDelay = FADE_OUT_DURATION_MS / FADE_STEPS
                    for (step in 1..FADE_STEPS) {
                        val vol = (1.0f - (step.toFloat() / FADE_STEPS)).coerceAtLeast(0f)
                        mainHandler.postDelayed({
                            try {
                                mediaPlayer.setVolume(vol, vol)
                            } catch (_: Exception) {}
                        }, step * stepDelay)
                    }

                    mainHandler.postDelayed({
                        try {
                            if (mediaPlayer.isPlaying) mediaPlayer.stop()
                            mediaPlayer.release()
                        } catch (_: Exception) {}
                        onStopped()
                    }, FADE_OUT_DURATION_MS + 5)
                } else {
                    // For Android TTS engine
                    try {
                        if (ttsEngine?.isSpeaking == true) {
                            ttsEngine.stop()
                        }
                    } catch (_: Exception) {}
                    onStopped()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error during playback fade-out: ${e.message}")
                onStopped()
            }
        }
    }
}
