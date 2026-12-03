package ai.jarvis.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class SpeechRecognitionManager(
    private val context: Context,
    private val audioSessionController: AudioSessionController = AudioSessionController(context)
) : RecognitionListener {

    companion object {
        private const val TAG = "SpeechRecMgr"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsVolume = MutableStateFlow(0f)
    val rmsVolume: StateFlow<Float> = _rmsVolume.asStateFlow()

    private var onResultCallback: ((String) -> Unit)? = null
    private var onPartialResultCallback: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null

    private var preferredLocale: String = "en-IN"

    fun setPreferredLocale(localeTag: String) {
        preferredLocale = localeTag
    }

    fun startListening(
        onResult: (String) -> Unit,
        onPartial: ((String) -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        mainHandler.post {
            if (_isListening.value) {
                stopListening()
            }

            onResultCallback = onResult
            onPartialResultCallback = onPartial
            onErrorCallback = onError

            // DO NOT request audio focus for voice listening, allowing YouTube/music to continue uninterrupted!

            try {
                if (recognizer == null) {
                    recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                        setRecognitionListener(this@SpeechRecognitionManager)
                    }
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, preferredLocale)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, preferredLocale)
                    putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("hi-IN", "en-IN", "en-US"))
                    putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("hi-IN", "en-IN", "en-US"))
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                }

                recognizer?.startListening(intent)
                _isListening.value = true
                Log.d(TAG, "SpeechRecognizer started listening (locale: $preferredLocale)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start speech recognition: ${e.message}", e)
                _isListening.value = false
                audioSessionController.abandonVoiceFocus()
                onErrorCallback?.invoke("Could not initialize microphone: ${e.localizedMessage}")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {}
            _isListening.value = false
            audioSessionController.abandonVoiceFocus()
            Log.d(TAG, "SpeechRecognizer stopped listening.")
        }
    }

    fun cancel() {
        mainHandler.post {
            try {
                recognizer?.cancel()
            } catch (_: Exception) {}
            _isListening.value = false
            audioSessionController.abandonVoiceFocus()
            Log.d(TAG, "SpeechRecognizer cancelled.")
        }
    }

    fun destroy() {
        mainHandler.post {
            try {
                recognizer?.destroy()
                recognizer = null
            } catch (_: Exception) {}
            _isListening.value = false
            audioSessionController.abandonVoiceFocus()
        }
    }

    override fun onReadyForSpeech(params: Bundle?) {
        _isListening.value = true
    }

    override fun onBeginningOfSpeech() {
        _isListening.value = true
    }

    override fun onRmsChanged(rmsdB: Float) {
        _rmsVolume.value = rmsdB
    }

    override fun onBufferReceived(buffer: ByteArray?) {}

    override fun onEndOfSpeech() {
        _isListening.value = false
    }

    override fun onError(error: Int) {
        _isListening.value = false
        audioSessionController.abandonVoiceFocus()

        val msg = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording failure."
            SpeechRecognizer.ERROR_CLIENT -> "Client application error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
            SpeechRecognizer.ERROR_NETWORK -> "Network issue during speech recognition."
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout during speech recognition."
            SpeechRecognizer.ERROR_NO_MATCH -> "No spoken words recognized."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech service busy, retrying..."
            SpeechRecognizer.ERROR_SERVER -> "Recognition server error."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
            else -> "Speech recognition error code: $error"
        }
        Log.w(TAG, "Speech recognition error: $msg ($error)")
        if (error == SpeechRecognizer.ERROR_CLIENT ||
            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
            error == SpeechRecognizer.ERROR_AUDIO) {
            try {
                recognizer?.destroy()
            } catch (_: Exception) {}
            recognizer = null
        }
        onErrorCallback?.invoke(msg)
    }

    override fun onResults(results: Bundle?) {
        _isListening.value = false
        audioSessionController.abandonVoiceFocus()
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()?.trim()
        if (!text.isNullOrBlank()) {
            Log.i(TAG, "Recognized text: '$text'")
            onResultCallback?.invoke(text)
        } else {
            onErrorCallback?.invoke("No words detected.")
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()?.trim()
        if (!text.isNullOrBlank()) {
            onPartialResultCallback?.invoke(text)
        }
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
