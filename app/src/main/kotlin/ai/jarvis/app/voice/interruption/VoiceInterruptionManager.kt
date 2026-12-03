package ai.jarvis.app.voice.interruption

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class InterruptionReason {
    REGISTERED_SPEAKER_BARGE_IN,
    STOP_PHRASE_DETECTED,
    TASK_CANCEL_REQUESTED
}

/**
 * VoiceInterruptionManager: Manages live barge-in interruption.
 * Listens via AEC-backed microphone while assistant is speaking.
 * If the registered user begins speaking, current TTS is immediately faded out
 * and the assistant transitions smoothly into listening mode.
 */
class VoiceInterruptionManager(
    private val context: Context,
    private val echoCanceler: EchoCancellationManager = EchoCancellationManager(),
    private val vad: VoiceActivityDetector = VoiceActivityDetector(),
    private val speakerPriority: SpeakerPriorityEngine = SpeakerPriorityEngine(context),
    private val playbackController: AudioPlaybackController = AudioPlaybackController()
) {

    companion object {
        private const val TAG = "VoiceInterruptionMgr"
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

        val VERBAL_STOP_PHRASES = listOf(
            "ruko",
            "ek minute",
            "meri baat suno",
            "ruk jao",
            "stop",
            "chup",
            "shant",
            "nahi",
            "doosra kaam karo",
            "game band karo"
        )
    }

    private val _interruptionEvents = MutableSharedFlow<InterruptionReason>(extraBufferCapacity = 3)
    val interruptionEvents: SharedFlow<InterruptionReason> = _interruptionEvents.asSharedFlow()

    private var audioRecord: AudioRecord? = null
    private var listeningJob: Job? = null
    private var isInterruptionMonitoring = false

    /**
     * Call when assistant begins speaking to monitor for user barge-in.
     */
    fun startBargeInMonitoring(scope: CoroutineScope) {
        if (isInterruptionMonitoring) return

        listeningJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            val bufferSize = minBuf.coerceAtLeast(3200)

            try {
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION, // Non-intrusive voice capture protecting media playback
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSize
                )

                if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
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
                    Log.w(TAG, "AudioRecord for barge-in failed to initialize.")
                    return@launch
                }

                // Attach hardware echo canceler
                audioRecord?.let { echoCanceler.attachToAudioRecord(it) }
                audioRecord?.startRecording()
                isInterruptionMonitoring = true
                Log.d(TAG, "Barge-in monitoring active with hardware AEC.")

                val buffer = ShortArray(bufferSize / 2)
                val speechAccumulator = mutableListOf<Short>()
                var speechFrames = 0

                while (isActive && isInterruptionMonitoring) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        val vadResult = vad.processFrame(buffer.copyOf(read))
                        if (vadResult.isSpeech) {
                            speechFrames++
                            for (i in 0 until read) speechAccumulator.add(buffer[i])

                            // Accumulate ~450ms of user speech to evaluate speaker identity
                            if (speechFrames >= 4 || speechAccumulator.size >= 7200) {
                                val candidateSamples = speechAccumulator.toShortArray()
                                speechAccumulator.clear()
                                speechFrames = 0

                                val eval = speakerPriority.evaluateBargeIn(candidateSamples)
                                if (eval.decision == BargeInDecision.INTERRUPT_ALLOWED ||
                                    eval.decision == BargeInDecision.INTERRUPT_ALLOWED_UNENROLLED
                                ) {
                                    Log.i(TAG, "Barge-in interrupt verified for registered user. Halting speech!")
                                    stopBargeInMonitoring()
                                    _interruptionEvents.tryEmit(InterruptionReason.REGISTERED_SPEAKER_BARGE_IN)
                                    break
                                } else {
                                    Log.d(TAG, "Barge-in ignored: ${eval.details}")
                                }
                            }
                        } else {
                            if (speechFrames > 0) speechFrames--
                            else speechAccumulator.clear()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Barge-in monitoring error: ${e.message}")
            } finally {
                stopHardware()
            }
        }
    }

    fun stopBargeInMonitoring() {
        isInterruptionMonitoring = false
        listeningJob?.cancel()
        listeningJob = null
        stopHardware()
    }

    private fun stopHardware() {
        try {
            echoCanceler.release()
            if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                audioRecord?.stop()
            }
            audioRecord?.release()
            audioRecord = null
        } catch (_: Exception) {}
        isInterruptionMonitoring = false
    }

    /**
     * Checks if transcribed text contains a verbal interruption or cancel phrase.
     */
    fun isVerbalStopRequest(text: String): Boolean {
        val lower = text.lowercase().trim()
        return VERBAL_STOP_PHRASES.any { lower.contains(it) }
    }
}
