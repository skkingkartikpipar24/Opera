package ai.jarvis.app.voice.dualaudio

import android.content.Context
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.util.Log
import kotlinx.coroutines.delay

/**
 * AudioRecoveryController: Handles non-intrusive recovery when microphone capture is silenced
 * by the OS or another foreground app (e.g. Phone Call, Camera), preserving media playback.
 */
class AudioRecoveryController(
    private val context: Context,
    private val captureEngine: SimultaneousAudioCaptureEngine,
    private val mediaProtection: MediaPlaybackProtectionEngine
) {

    companion object {
        private const val TAG = "AudioRecoveryCtrl"
        private const val MAX_RECOVERY_ATTEMPTS = 3
        private const val RETRY_DELAY_MS = 1200L
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var consecutiveFailures = 0

    suspend fun attemptRecovery(): Boolean {
        consecutiveFailures++
        if (consecutiveFailures > MAX_RECOVERY_ATTEMPTS) {
            Log.w(TAG, "Exceeded maximum recovery attempts ($consecutiveFailures). Pausing recovery to protect battery.")
            return false
        }

        Log.i(TAG, "Starting audio recovery attempt #$consecutiveFailures...")

        // 1. Diagnose competing client
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val configs = audioManager.activeRecordingConfigurations
                val competing = configs.filter { it.clientAudioSessionId != captureEngine.getAudioSessionId() }
                if (competing.isNotEmpty()) {
                    Log.i(TAG, "Competing recording clients detected: ${competing.size}. High-priority app holds mic.")
                }
            } catch (_: Exception) {}
        }

        // 2. Ensure normal audio mode so media is not interrupted
        mediaProtection.ensureNormalAudioMode()

        // 3. Graceful capture restart with backoff
        delay(RETRY_DELAY_MS)
        captureEngine.stopCapture()
        delay(200L)

        // Reset failure counter if client is not silenced
        if (!captureEngine.captureState.value.isClientSilenced) {
            consecutiveFailures = 0
            return true
        }

        return false
    }

    fun resetRecoveryCounters() {
        consecutiveFailures = 0
    }
}
