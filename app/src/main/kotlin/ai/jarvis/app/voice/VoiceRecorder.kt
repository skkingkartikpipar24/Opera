package ai.jarvis.app.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * High-fidelity PCM Audio Recorder for live voice enrollment and speaker verification.
 * Captures 16kHz, 16-bit Mono PCM audio with real-time RMS amplitude reporting for UI waveforms.
 */
class VoiceRecorder(private val context: Context) {

    companion object {
        private const val TAG = "VoiceRecorder"
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    }

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var isRecording = false

    @SuppressLint("MissingPermission")
    fun startRecording(
        scope: CoroutineScope,
        durationMs: Long = 3500L,
        onRmsUpdate: (Float) -> Unit,
        onComplete: (ShortArray) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isRecording) {
            stopRecording()
        }

        recordingJob = scope.launch(Dispatchers.IO) {
            val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            val bufferSize = (minBufferSize * 2).coerceAtLeast(3200)

            try {
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSize
                )

                if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                    // Fallback to DEFAULT source if VOICE_RECOGNITION fails
                    audioRecord?.release()
                    audioRecord = AudioRecord(
                        MediaRecorder.AudioSource.DEFAULT,
                        SAMPLE_RATE,
                        CHANNEL_CONFIG,
                        AUDIO_FORMAT,
                        bufferSize
                    )
                }

                if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                    withContext(Dispatchers.Main) {
                        onError("Microphone hardware failed to initialize.")
                    }
                    return@launch
                }

                audioRecord?.startRecording()
                isRecording = true
                Log.i(TAG, "Live voice recording started. Target duration: ${durationMs}ms")

                val accumulatedSamples = mutableListOf<Short>()
                val tempBuffer = ShortArray(1024)
                val startTime = System.currentTimeMillis()

                while (isActive && isRecording && (System.currentTimeMillis() - startTime) < durationMs) {
                    val read = audioRecord?.read(tempBuffer, 0, tempBuffer.size) ?: 0
                    if (read > 0) {
                        for (i in 0 until read) {
                            accumulatedSamples.add(tempBuffer[i])
                        }

                        // Calculate RMS for visual feedback
                        var sum = 0.0
                        for (i in 0 until read) {
                            sum += tempBuffer[i] * tempBuffer[i]
                        }
                        val rms = sqrt(sum / read).toFloat()
                        val normalizedRms = (rms / 3000f).coerceIn(0f, 1f)

                        withContext(Dispatchers.Main) {
                            onRmsUpdate(normalizedRms)
                        }
                    }
                    delay(20)
                }

                stopHardware()

                val resultArray = ShortArray(accumulatedSamples.size)
                for (i in accumulatedSamples.indices) {
                    resultArray[i] = accumulatedSamples[i]
                }

                Log.i(TAG, "Live voice recording completed with ${resultArray.size} samples.")
                withContext(Dispatchers.Main) {
                    onRmsUpdate(0f)
                    onComplete(resultArray)
                }

            } catch (e: SecurityException) {
                Log.e(TAG, "Microphone permission missing: ${e.message}")
                withContext(Dispatchers.Main) { onError("Microphone permission required.") }
            } catch (e: Exception) {
                Log.e(TAG, "Recording error: ${e.message}", e)
                withContext(Dispatchers.Main) { onError("Recording error: ${e.localizedMessage}") }
            } finally {
                stopHardware()
            }
        }
    }

    fun stopRecording() {
        isRecording = false
        recordingJob?.cancel()
        stopHardware()
    }

    private fun stopHardware() {
        try {
            if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                audioRecord?.stop()
            }
            audioRecord?.release()
            audioRecord = null
        } catch (_: Exception) {}
        isRecording = false
    }
}
