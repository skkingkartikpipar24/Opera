package ai.jarvis.app.voice.dualaudio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.PowerManager
import android.speech.SpeechRecognizer
import android.util.Log

data class AudioSystemDiagnosticReport(
    val timestamp: Long = System.currentTimeMillis(),
    val androidApiLevel: Int = Build.VERSION.SDK_INT,
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val audioManagerMode: Int,
    val audioModeString: String,
    val isMusicActive: Boolean,
    val isMicrophoneMuted: Boolean,
    val speechRecognitionAvailable: Boolean,
    val aecHardwareAvailable: Boolean,
    val nsHardwareAvailable: Boolean,
    val agcHardwareAvailable: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val activeRecordingConfigsCount: Int,
    val isAnyRecordingSilenced: Boolean,
    val activeMicrophoneSource: Int?,
    val diagnosticFindings: List<String>,
    val recommendedActions: List<String>
)

/**
 * AudioConflictDiagnosticsEngine: Inspects the audio system, detects concurrent capture
 * bottlenecks, audio focus conflicts, ColorOS background restrictions, and silenced client states.
 */
class AudioConflictDiagnosticsEngine(private val context: Context) {

    companion object {
        private const val TAG = "AudioConflictDiag"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    fun runDiagnostics(): AudioSystemDiagnosticReport {
        val findings = mutableListOf<String>()
        val actions = mutableListOf<String>()

        val mode = audioManager.mode
        val modeStr = when (mode) {
            AudioManager.MODE_NORMAL -> "MODE_NORMAL"
            AudioManager.MODE_RINGTONE -> "MODE_RINGTONE"
            AudioManager.MODE_IN_CALL -> "MODE_IN_CALL"
            AudioManager.MODE_IN_COMMUNICATION -> "MODE_IN_COMMUNICATION"
            AudioManager.MODE_CALL_SCREENING -> "MODE_CALL_SCREENING"
            else -> "MODE_UNKNOWN ($mode)"
        }

        if (mode != AudioManager.MODE_NORMAL) {
            findings.add("AudioManager mode is set to $modeStr instead of MODE_NORMAL. This may force media players to pause or reroute audio.")
            actions.add("Reset AudioManager mode to MODE_NORMAL during media playback and background listening.")
        } else {
            findings.add("AudioManager mode is normal (media playback friendly).")
        }

        val isMusicPlaying = audioManager.isMusicActive
        findings.add("External media (Music/YouTube/Game) active: $isMusicPlaying")

        val speechAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        findings.add("Android SpeechRecognizer available: $speechAvailable")

        val aecSupported = try {
            android.media.audiofx.AcousticEchoCanceler.isAvailable()
        } catch (_: Exception) { false }

        val nsSupported = try {
            android.media.audiofx.NoiseSuppressor.isAvailable()
        } catch (_: Exception) { false }

        val agcSupported = try {
            android.media.audiofx.AutomaticGainControl.isAvailable()
        } catch (_: Exception) { false }

        findings.add("Hardware Effects: AEC=$aecSupported, NS=$nsSupported, AGC=$agcSupported")

        val isIgnoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        findings.add("ColorOS Battery Optimization Exemption: $isIgnoringBattery")
        if (!isIgnoringBattery) {
            actions.add("Request battery optimization exemption to prevent ColorOS from cutting background mic capture.")
        }

        var silencedCount = 0
        var totalConfigs = 0
        var activeSource: Int? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val configs = audioManager.activeRecordingConfigurations
                totalConfigs = configs.size
                for (config in configs) {
                    if (config.isClientSilenced) {
                        silencedCount++
                    }
                    if (config.clientAudioSessionId != 0) {
                        activeSource = config.clientAudioSource
                    }
                }
                findings.add("Active Recording Configurations: $totalConfigs (Silenced: $silencedCount)")
                if (silencedCount > 0) {
                    findings.add("WARNING: Android has SILENCED one or more active audio recording sessions.")
                    actions.add("Inspect audio source priority and release competing background sessions.")
                }
            } catch (e: Exception) {
                findings.add("Failed to query active recording configurations: ${e.message}")
            }
        }

        Log.i(TAG, "Audio Diagnostics completed. Findings count: ${findings.size}")

        return AudioSystemDiagnosticReport(
            audioManagerMode = mode,
            audioModeString = modeStr,
            isMusicActive = isMusicPlaying,
            isMicrophoneMuted = audioManager.isMicrophoneMute,
            speechRecognitionAvailable = speechAvailable,
            aecHardwareAvailable = aecSupported,
            nsHardwareAvailable = nsSupported,
            agcHardwareAvailable = agcSupported,
            isIgnoringBatteryOptimizations = isIgnoringBattery,
            activeRecordingConfigsCount = totalConfigs,
            isAnyRecordingSilenced = silencedCount > 0,
            activeMicrophoneSource = activeSource,
            diagnosticFindings = findings,
            recommendedActions = actions
        )
    }
}
