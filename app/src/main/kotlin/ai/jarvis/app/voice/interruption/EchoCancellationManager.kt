package ai.jarvis.app.voice.interruption

import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log

/**
 * EchoCancellationManager: Attaches hardware Acoustic Echo Canceler (AEC) and
 * Noise Suppressor (NS) to the AudioRecord session, enabling clean barge-in
 * detection by subtracting device speaker playback from microphone input.
 */
class EchoCancellationManager {

    companion object {
        private const val TAG = "EchoCancellationMgr"
    }

    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null

    fun isAecSupported(): Boolean = AcousticEchoCanceler.isAvailable()

    fun isNsSupported(): Boolean = NoiseSuppressor.isAvailable()

    fun attachToAudioRecord(audioRecord: AudioRecord): Boolean {
        val sessionId = audioRecord.audioSessionId
        var success = false

        try {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "Hardware AcousticEchoCanceler attached to session $sessionId (enabled: ${aec?.enabled})")
                success = true
            } else {
                Log.w(TAG, "Hardware AcousticEchoCanceler is not available on this device.")
            }

            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(sessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "Hardware NoiseSuppressor attached to session $sessionId (enabled: ${ns?.enabled})")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach echo cancellation / noise suppression: ${e.message}", e)
        }

        return success
    }

    fun release() {
        try {
            aec?.enabled = false
            aec?.release()
            aec = null

            ns?.enabled = false
            ns?.release()
            ns = null
            Log.d(TAG, "EchoCancellationManager released hardware audio effects.")
        } catch (_: Exception) {}
    }
}
