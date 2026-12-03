package ai.jarvis.app.voice.dualaudio

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AdaptiveAudioState {
    IDLE,
    INITIALIZING,
    LISTENING,
    MEDIA_PLAYING,
    MEDIA_AND_MIC_ACTIVE,
    MICROPHONE_SILENCED,
    RECOVERING,
    TEMPORARILY_INTERRUPTED,
    PAUSED,
    ERROR
}

/**
 * AdaptiveAudioCaptureEngine: Dynamically monitors concurrent media and microphone states,
 * adjusting capture and processing parameters to sustain simultaneous capture without killing media.
 */
class AdaptiveAudioCaptureEngine(
    private val context: Context,
    private val captureEngine: SimultaneousAudioCaptureEngine,
    private val mediaProtection: MediaPlaybackProtectionEngine,
    private val audioRecoveryController: AudioRecoveryController
) {

    companion object {
        private const val TAG = "AdaptiveCaptureEngine"
    }

    private val _currentState = MutableStateFlow(AdaptiveAudioState.IDLE)
    val currentState: StateFlow<AdaptiveAudioState> = _currentState.asStateFlow()

    private var monitorJob: Job? = null

    fun startAdaptiveEngine(scope: CoroutineScope) {
        if (monitorJob?.isActive == true) return

        _currentState.value = AdaptiveAudioState.INITIALIZING
        val captureSuccess = captureEngine.startCapture(scope)
        if (!captureSuccess) {
            _currentState.value = AdaptiveAudioState.ERROR
            return
        }

        monitorJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(500L)
                updateAdaptiveState(scope)
            }
        }
    }

    private fun updateAdaptiveState(scope: CoroutineScope) {
        val capState = captureEngine.captureState.value
        val isMediaPlaying = mediaProtection.isExternalMediaPlaying()

        val nextState = when {
            !capState.isCapturing -> AdaptiveAudioState.IDLE
            capState.isClientSilenced -> AdaptiveAudioState.MICROPHONE_SILENCED
            isMediaPlaying && capState.isCapturing -> AdaptiveAudioState.MEDIA_AND_MIC_ACTIVE
            isMediaPlaying -> AdaptiveAudioState.MEDIA_PLAYING
            capState.isCapturing -> AdaptiveAudioState.LISTENING
            else -> AdaptiveAudioState.IDLE
        }

        if (_currentState.value != nextState) {
            Log.d(TAG, "Adaptive audio transition: ${_currentState.value} -> $nextState (mediaActive: $isMediaPlaying, silenced: ${capState.isClientSilenced})")
            _currentState.value = nextState

            if (nextState == AdaptiveAudioState.MICROPHONE_SILENCED) {
                scope.launch {
                    handleSilencedMicrophone()
                }
            }
        }
    }

    private suspend fun handleSilencedMicrophone() {
        Log.w(TAG, "Handling silenced microphone condition...")
        _currentState.value = AdaptiveAudioState.RECOVERING
        val recovered = audioRecoveryController.attemptRecovery()
        if (recovered) {
            Log.i(TAG, "Microphone capture recovered successfully.")
        } else {
            Log.w(TAG, "Microphone capture could not be immediately recovered (system policy constraint).")
        }
    }

    fun pause() {
        _currentState.value = AdaptiveAudioState.PAUSED
        captureEngine.stopCapture()
    }

    fun resume(scope: CoroutineScope) {
        startAdaptiveEngine(scope)
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        captureEngine.stopCapture()
        _currentState.value = AdaptiveAudioState.IDLE
    }
}
