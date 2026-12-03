package ai.jarvis.app.voice.dualaudio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

data class AudioCaptureState(
    val isCapturing: Boolean = false,
    val isClientSilenced: Boolean = false,
    val currentSource: Int = MediaRecorder.AudioSource.VOICE_RECOGNITION,
    val sampleRate: Int = 16000,
    val rmsLevel: Float = 0f,
    val lastError: String? = null
)

/**
 * SimultaneousAudioCaptureEngine: Single unified microphone capture pipeline.
 * Designed to capture live speech concurrently while external media (YouTube, Spotify, Games)
 * plays uninterrupted. Uses VOICE_RECOGNITION and registers AudioRecordingCallback.
 */
class SimultaneousAudioCaptureEngine(
    private val context: Context,
    private val audioProcessingEngine: AudioProcessingEngine = AudioProcessingEngine()
) {

    companion object {
        private const val TAG = "SimCaptureEngine"
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null

    private val _captureState = MutableStateFlow(AudioCaptureState())
    val captureState: StateFlow<AudioCaptureState> = _captureState.asStateFlow()

    // Non-blocking broadcast channel for raw PCM audio frames (each frame is ShortArray of 320 samples / 20ms)
    private val _pcmFrameFlow = MutableSharedFlow<ShortArray>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val pcmFrameFlow: SharedFlow<ShortArray> = _pcmFrameFlow.asSharedFlow()

    private var recordingCallback: AudioManager.AudioRecordingCallback? = null

    init {
        registerRecordingCallback()
    }

    private fun registerRecordingCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            recordingCallback = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>?) {
                    super.onRecordingConfigChanged(configs)
                    val ourSessionId = audioRecord?.audioSessionId ?: return
                    val ourConfig = configs?.firstOrNull { it.clientAudioSessionId == ourSessionId }
                    if (ourConfig != null) {
                        val isSilenced = ourConfig.isClientSilenced
                        Log.d(TAG, "Recording configuration update: session=$ourSessionId, isSilenced=$isSilenced")
                        if (_captureState.value.isClientSilenced != isSilenced) {
                            _captureState.value = _captureState.value.copy(isClientSilenced = isSilenced)
                            if (isSilenced) {
                                Log.w(TAG, "Microphone capture has been SILENCED by Android audio policy.")
                            } else {
                                Log.i(TAG, "Microphone capture un-silenced and restored by Android.")
                            }
                        }
                    }
                }
            }
            try {
                audioManager.registerAudioRecordingCallback(recordingCallback!!, null)
                Log.d(TAG, "Registered AudioRecordingCallback successfully.")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to register AudioRecordingCallback: ${e.message}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun startCapture(scope: CoroutineScope): Boolean {
        if (_captureState.value.isCapturing) {
            Log.d(TAG, "Capture already running.")
            return true
        }

        val minBufSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_ENCODING)
        val bufferSize = (minBufSize * 2).coerceAtLeast(3200)

        try {
            // Prefer VOICE_RECOGNITION for non-intrusive voice command capture alongside media
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_ENCODING,
                bufferSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.w(TAG, "VOICE_RECOGNITION AudioRecord not initialized. Trying DEFAULT fallback.")
                audioRecord?.release()
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.DEFAULT,
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_ENCODING,
                    bufferSize
                )
            }

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord initialization failed.")
                _captureState.value = _captureState.value.copy(lastError = "Hardware initialization failed")
                return false
            }

            // Attach hardware acoustic effects (AEC, NS, AGC) if available
            audioRecord?.let {
                audioProcessingEngine.attachEffects(it)
            }

            audioRecord?.startRecording()
            _captureState.value = _captureState.value.copy(
                isCapturing = true,
                isClientSilenced = false,
                lastError = null
            )
            Log.i(TAG, "SimultaneousAudioCaptureEngine started successfully (session: ${audioRecord?.audioSessionId}).")

            captureJob = scope.launch(Dispatchers.IO) {
                val frameBuffer = ShortArray(320) // 20ms at 16kHz
                while (isActive && _captureState.value.isCapturing) {
                    val read = audioRecord?.read(frameBuffer, 0, frameBuffer.size) ?: 0
                    if (read > 0) {
                        val samples = frameBuffer.copyOf(read)
                        _pcmFrameFlow.tryEmit(samples)

                        // Calculate RMS volume for live audio activity feedback
                        var sum = 0.0
                        for (s in samples) {
                            sum += s * s
                        }
                        val rms = sqrt(sum / read).toFloat()
                        val normalizedRms = (rms / 3000f).coerceIn(0f, 1f)
                        _captureState.value = _captureState.value.copy(rmsLevel = normalizedRms)
                    }
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Exception during startCapture: ${e.message}", e)
            _captureState.value = _captureState.value.copy(lastError = e.message)
            stopCapture()
            return false
        }
    }

    @Synchronized
    fun stopCapture() {
        _captureState.value = _captureState.value.copy(isCapturing = false)
        captureJob?.cancel()
        captureJob = null

        try {
            audioProcessingEngine.releaseEffects()
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
        Log.d(TAG, "SimultaneousAudioCaptureEngine stopped.")
    }

    fun release() {
        stopCapture()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && recordingCallback != null) {
            try {
                audioManager.unregisterAudioRecordingCallback(recordingCallback!!)
            } catch (_: Exception) {}
            recordingCallback = null
        }
    }

    fun getAudioSessionId(): Int? = audioRecord?.audioSessionId
}
