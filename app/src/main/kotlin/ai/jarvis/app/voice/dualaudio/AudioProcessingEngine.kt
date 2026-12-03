package ai.jarvis.app.voice.dualaudio

import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import kotlin.math.sqrt

/**
 * AudioProcessingEngine: Attaches available hardware DSP audio effects (AEC, NS, AGC)
 * to the AudioRecord session, and provides real-time Voice Activity Detection (VAD)
 * designed to distinguish human speech from background media audio.
 */
class AudioProcessingEngine {

    companion object {
        private const val TAG = "AudioProcessingEngine"
        private const val SPEECH_RMS_THRESHOLD = 350.0f
        private const val BACKGROUND_FLOOR_FACTOR = 1.35f
    }

    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null

    // Adaptive noise floor tracking
    private var estimatedNoiseFloor: Float = 100.0f

    fun isAecSupported(): Boolean = try { AcousticEchoCanceler.isAvailable() } catch (_: Exception) { false }
    fun isNsSupported(): Boolean = try { NoiseSuppressor.isAvailable() } catch (_: Exception) { false }
    fun isAgcSupported(): Boolean = try { AutomaticGainControl.isAvailable() } catch (_: Exception) { false }

    fun attachEffects(audioRecord: AudioRecord) {
        val sessionId = audioRecord.audioSessionId
        try {
            if (isAecSupported()) {
                aec = AcousticEchoCanceler.create(sessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "Hardware AcousticEchoCanceler attached to session $sessionId (enabled: ${aec?.enabled})")
            } else {
                Log.d(TAG, "Hardware AcousticEchoCanceler not available.")
            }

            if (isNsSupported()) {
                ns = NoiseSuppressor.create(sessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "Hardware NoiseSuppressor attached to session $sessionId (enabled: ${ns?.enabled})")
            }

            if (isAgcSupported()) {
                agc = AutomaticGainControl.create(sessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "Hardware AutomaticGainControl attached to session $sessionId (enabled: ${agc?.enabled})")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to attach hardware audio effects: ${e.message}")
        }
    }

    fun releaseEffects() {
        try {
            aec?.enabled = false
            aec?.release()
            aec = null

            ns?.enabled = false
            ns?.release()
            ns = null

            agc?.enabled = false
            agc?.release()
            agc = null
            Log.d(TAG, "Hardware audio effects released.")
        } catch (_: Exception) {}
    }

    /**
     * Real-time Voice Activity Detection (VAD) on a PCM frame.
     * Continuously adapts to background sound level (e.g. YouTube/music)
     * so that speech with energy above the adaptive floor is recognized.
     */
    fun isSpeechPresent(samples: ShortArray): Boolean {
        if (samples.isEmpty()) return false

        var sumSquare = 0.0
        var zeroCrossings = 0
        for (i in samples.indices) {
            sumSquare += samples[i].toDouble() * samples[i]
            if (i > 0 && ((samples[i] >= 0 && samples[i - 1] < 0) || (samples[i] < 0 && samples[i - 1] >= 0))) {
                zeroCrossings++
            }
        }

        val frameRms = sqrt(sumSquare / samples.size).toFloat()
        val zcr = zeroCrossings.toFloat() / samples.size

        // Adapt noise floor slowly during low-energy periods
        if (frameRms < estimatedNoiseFloor * 1.5f) {
            estimatedNoiseFloor = estimatedNoiseFloor * 0.95f + frameRms * 0.05f
        }

        val dynamicThreshold = (estimatedNoiseFloor * BACKGROUND_FLOOR_FACTOR).coerceAtLeast(SPEECH_RMS_THRESHOLD)

        // Human speech criteria: energy above dynamic floor and normal vocal tract zero-crossing range (0.02 to 0.45)
        val isVoice = frameRms > dynamicThreshold && zcr in 0.02f..0.45f
        return isVoice
    }
}
