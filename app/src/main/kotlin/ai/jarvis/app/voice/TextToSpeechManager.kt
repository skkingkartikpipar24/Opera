package ai.jarvis.app.voice

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import ai.jarvis.app.service.voice.IndianNaturalTtsClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class TextToSpeechManager(
    private val context: Context,
    private val audioSessionController: AudioSessionController = AudioSessionController(context)
) {

    companion object {
        private const val TAG = "TextToSpeechMgr"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ttsScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var nativeTts: TextToSpeech? = null
    private var isNativeTtsReady = false
    private val keyManager = ai.jarvis.app.gemini.GeminiKeyRotationManager(context)
    private val geminiExpressiveTts = ai.jarvis.app.service.voice.GeminiExpressiveTtsClient(context, keyManager)
    private val indianTtsClient = IndianNaturalTtsClient(context)
    private var activeMediaPlayer: MediaPlayer? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var onSpeechDoneCallback: (() -> Unit)? = null

    init {
        mainHandler.post {
            initNativeTts()
        }
    }

    private fun initNativeTts() {
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                nativeTts?.let { engine ->
                    val hiLocale = Locale("hi", "IN")
                    val result = engine.setLanguage(hiLocale)
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale("en", "IN"))
                    }

                    // Prioritize authentic Indian voices (NEVER foreign/angrej voices!)
                    try {
                        val voices = engine.voices
                        val indianVoice = voices?.firstOrNull { v ->
                            val n = v.name.lowercase()
                            val loc = v.locale.toString().lowercase()
                            (n.contains("hi-in") || loc.contains("hi_in")) &&
                                    (n.contains("female") || n.contains("cfh") || n.contains("fem") || n.contains("f0"))
                        } ?: voices?.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("hi-in") || v.locale.toString().lowercase().contains("hi_in")
                        } ?: voices?.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("en-in") || v.locale.toString().lowercase().contains("en_in")
                        }

                        if (indianVoice != null) {
                            engine.voice = indianVoice
                        }
                    } catch (_: Exception) {}

                    engine.setSpeechRate(1.0f)
                    engine.setPitch(1.0f)

                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            VoiceActivationManager.setTtsSpeaking(true)
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            VoiceActivationManager.setTtsSpeaking(false)
                            audioSessionController.abandonVoiceFocus()
                            onSpeechDoneCallback?.invoke()
                        }

                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            VoiceActivationManager.setTtsSpeaking(false)
                            audioSessionController.abandonVoiceFocus()
                            onSpeechDoneCallback?.invoke()
                        }
                    })
                    isNativeTtsReady = true
                    Log.i(TAG, "Native Indian TTS engine initialized.")
                }
            }
        }

        try {
            nativeTts = TextToSpeech(context.applicationContext, listener, "com.google.android.tts")
        } catch (_: Exception) {
            nativeTts = TextToSpeech(context.applicationContext, listener)
        }
    }

    /**
     * Speaks text using Free Natural Indian Voice primary, falling back to on-device Google Indian TTS.
     * Interruption-safe: stops any prior speech before beginning.
     */
    fun speak(
        text: String,
        allowElevenLabs: Boolean = true,
        onDone: (() -> Unit)? = null
    ) {
        stopSpeaking()

        val clean = sanitizeForSpeech(text)
        if (clean.isBlank()) {
            onDone?.invoke()
            return
        }

        onSpeechDoneCallback = onDone
        _isSpeaking.value = true
        VoiceActivationManager.recordSpokenText(clean)
        audioSessionController.requestVoiceFocus()

        ttsScope.launch(Dispatchers.IO) {
            val expressiveAudio = geminiExpressiveTts.synthesizeSpeech(clean)
            if (expressiveAudio != null && expressiveAudio.exists() && expressiveAudio.length() > 0) {
                playAudioFile(expressiveAudio, onDone)
                return@launch
            }

            val audioFile = indianTtsClient.synthesizeSpeech(clean, "hi")
            if (audioFile != null && audioFile.exists() && audioFile.length() > 0) {
                playAudioFile(audioFile, onDone)
            } else {
                Log.w(TAG, "Cloud Indian TTS unavailable. Falling back to native Indian TTS.")
                speakWithNative(clean, onDone)
            }
        }
    }

    private fun playAudioFile(file: File, onDone: (() -> Unit)?) {
        mainHandler.post {
            try {
                activeMediaPlayer = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnCompletionListener {
                        _isSpeaking.value = false
                        VoiceActivationManager.setTtsSpeaking(false)
                        audioSessionController.abandonVoiceFocus()
                        try { file.delete() } catch (_: Exception) {}
                        onDone?.invoke()
                    }
                    setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error ($what, $extra), fallback to native TTS.")
                        _isSpeaking.value = false
                        VoiceActivationManager.setTtsSpeaking(false)
                        try { file.delete() } catch (_: Exception) {}
                        onDone?.invoke()
                        true
                    }
                    prepare()
                    start()
                    _isSpeaking.value = true
                    VoiceActivationManager.setTtsSpeaking(true)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error playing ElevenLabs speech: ${e.message}", e)
                try { file.delete() } catch (_: Exception) {}
                _isSpeaking.value = false
                audioSessionController.abandonVoiceFocus()
                onDone?.invoke()
            }
        }
    }

    private fun speakWithNative(cleanText: String, onDone: (() -> Unit)?) {
        mainHandler.post {
            if (!isNativeTtsReady || nativeTts == null) {
                initNativeTts()
            }
            try {
                val profile = ai.jarvis.app.data.profile.UserProfileManager(context).getProfile()
                nativeTts?.setSpeechRate(profile.voiceSpeed)
                nativeTts?.setPitch(profile.voicePitch)
                val utteranceId = "jarvis_${System.currentTimeMillis()}"
                nativeTts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                _isSpeaking.value = true
            } catch (e: Exception) {
                Log.e(TAG, "Native TTS playback error: ${e.message}")
                _isSpeaking.value = false
                audioSessionController.abandonVoiceFocus()
                onDone?.invoke()
            }
        }
    }

    /**
     * Interrupts speech immediately (< 30ms response).
     */
    fun stopSpeaking() {
        mainHandler.post {
            VoiceActivationManager.setTtsSpeaking(false)
            try {
                if (activeMediaPlayer?.isPlaying == true) {
                    activeMediaPlayer?.stop()
                }
                activeMediaPlayer?.release()
                activeMediaPlayer = null
            } catch (_: Exception) {}

            try {
                if (nativeTts?.isSpeaking == true) {
                    nativeTts?.stop()
                }
            } catch (_: Exception) {}

            _isSpeaking.value = false
            audioSessionController.abandonVoiceFocus()
            Log.d(TAG, "Speech playback interrupted and stopped immediately.")
        }
    }

    private fun sanitizeForSpeech(raw: String): String {
        return raw.replace(Regex("""[*_`#~]"""), "")
            .replace(Regex("""\[(.*?)\]\(.*?\)"""), "$1")
            .replace(Regex("""(?m)^[-*•]\s+"""), "")
            .replace("🌸", "")
            .replace("🤖", "")
            .replace("⚙️", "")
            .trim()
    }

    fun destroy() {
        ttsScope.cancel()
        mainHandler.post {
            stopSpeaking()
            nativeTts?.shutdown()
            nativeTts = null
            isNativeTtsReady = false
        }
    }
}
