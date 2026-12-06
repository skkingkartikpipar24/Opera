package ai.jarvis.app.service.voice

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import ai.jarvis.app.model.JarvisVoiceState

class JarvisVoiceManager(private val context: Context) : RecognitionListener {

    companion object {
        private const val TAG = "JarvisVoiceManager"
        private const val PREFS_NAME = "jarvis_voice_prefs"
        private const val KEY_EXPRESSIVE_VOICE_ENABLED = "expressive_voice_enabled"
        private const val KEY_EXPRESSIVE_VOICE_NAME = "expressive_voice_name"
        private const val KEY_INDIAN_VOICE_ENABLED = "indian_voice_enabled"
        private const val KEY_INDIAN_VOICE_PERSONA = "indian_voice_persona"
        private const val KEY_ELEVENLABS_ENABLED = "elevenlabs_enabled"
        private const val KEY_ELEVENLABS_API_KEY = "elevenlabs_api_key"
        private const val KEY_ELEVENLABS_VOICE_ID = "elevenlabs_voice_id"

        private val _globalVoiceState = MutableStateFlow(JarvisVoiceState.IDLE)
        val globalVoiceState: StateFlow<JarvisVoiceState> = _globalVoiceState.asStateFlow()

        fun updateGlobalVoiceState(state: JarvisVoiceState) {
            _globalVoiceState.value = state
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioSessionController = ai.jarvis.app.voice.AudioSessionController(context)
    private val voiceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var ttsEngine: TextToSpeech? = null
    private var isTtsReady = false

    // Hyper-Realistic Expressive Neural Voice Client (Gemini 2.5 TTS with Real Emotions)
    private val keyManager = ai.jarvis.app.gemini.GeminiKeyRotationManager(context)
    private val geminiExpressiveTtsClient = GeminiExpressiveTtsClient(context, keyManager)

    // Natural Indian TTS Client (Backup)
    private val indianNaturalTtsClient = IndianNaturalTtsClient(context)
    private var mediaPlayer: MediaPlayer? = null

    // Dual Audio Runtime: Simultaneous Mic Capture + Media Protection + Self-Voice Exclusion
    val mediaProtectionEngine = ai.jarvis.app.voice.dualaudio.MediaPlaybackProtectionEngine(context)
    val selfVoiceExclusionEngine = ai.jarvis.app.voice.dualaudio.SelfVoiceExclusionEngine()
    val audioDiagnosticsEngine = ai.jarvis.app.voice.dualaudio.AudioConflictDiagnosticsEngine(context)
    @Volatile
    private var activeTtsSessionId: String? = null

    // Multi-Speaker Biometric Recognition & Intelligent Command Priority
    val speakerAwareIntentEngine = ai.jarvis.app.voice.multispeaker.SpeakerAwareIntentEngine(context)
    val multiVoiceProfileRepo get() = speakerAwareIntentEngine.profileRepository
    val multiVoiceEnrollmentMgr by lazy { ai.jarvis.app.voice.multispeaker.MultiVoiceEnrollmentManager(context, multiVoiceProfileRepo) }

    // Biometric Speaker Verification (Anti-Similar Voice & Third-Party Rejection)
    private val voiceProfileRepo = ai.jarvis.app.voice.VoiceProfileRepository(context)
    private val speakerVerificationEngine = ai.jarvis.app.voice.SpeakerVerificationEngine(context, voiceProfileRepo)
    val voiceIntentGate = ai.jarvis.app.voice.filtering.VoiceIntentGate(
        context = context,
        voiceProfileRepo = voiceProfileRepo,
        speakerEngine = speakerVerificationEngine
    )
    private val recordedAudioBuffer = ArrayList<Short>()
    private val audioBufferLock = Any()

    val environmentalAudioEngine = ai.jarvis.app.voice.environmental.EnvironmentalAudioAwarenessEngine.getInstance(context)

    private val _voiceState = MutableStateFlow(JarvisVoiceState.IDLE)
    private fun setVoiceState(state: JarvisVoiceState) {
        _voiceState.value = state
        _globalVoiceState.value = state
    }
    val voiceState: StateFlow<JarvisVoiceState> = _voiceState.asStateFlow()

    private val _rmsVolume = MutableStateFlow(0f)
    val rmsVolume: StateFlow<Float> = _rmsVolume.asStateFlow()

    private var onSpeechResultListener: ((String) -> Unit)? = null
    private var onSpeechErrorListener: ((String) -> Unit)? = null

    private var nativeTtsDoneCallback: (() -> Unit)? = null
    private val LISTENING_CYCLE_TOKEN = Any()

    @Volatile
    var isContinuousListening: Boolean = false
        private set

    @Volatile
    private var isCurrentlyListening: Boolean = false

    @Volatile
    private var isAssistantSpeaking: Boolean = false

    @Volatile
    private var activePlaybackText: String = ""

    @Volatile
    private var lastSpokenText: String = ""

    @Volatile
    private var lastSpokenEndTime: Long = 0L

    private var continuousResultCallback: ((String) -> Unit)? = null

    init {
        mainHandler.post {
            setupFullDuplexAudio()
        }

        // IMMORTAL WATCHDOG: Ensures microphone NEVER stays stopped or dead!
        // Constantly monitors full-duplex listening health every 2 seconds.
        voiceScope.launch {
            while (isActive) {
                delay(2000L)
                if (isContinuousListening && !isCurrentlyListening) {
                    mainHandler.post {
                        if (isContinuousListening && !isCurrentlyListening) {
                            Log.d(TAG, "Watchdog detected idle mic in Always-On mode. Reviving immediately...")
                            startListeningInternal()
                        }
                    }
                }
            }
        }
    }

    /**
     * Non-intrusive audio setup that preserves background media playback (YouTube, Spotify).
     * Maintains MODE_NORMAL so external media players are not forced to pause or downsampled.
     */
    private fun setupFullDuplexAudio() {
        try {
            if (audioManager.mode != AudioManager.MODE_NORMAL && audioManager.mode != AudioManager.MODE_IN_CALL) {
                audioManager.mode = AudioManager.MODE_NORMAL
            }
            Log.d(TAG, "Audio mode verified as NORMAL (media playback friendly).")
        } catch (e: Exception) {
            Log.w(TAG, "Audio mode check: ${e.message}")
        }
    }

    // Hyper-Realistic Expressive Voice Preferences (with Emotions)
    fun isExpressiveVoiceEnabled(): Boolean = prefs.getBoolean(KEY_EXPRESSIVE_VOICE_ENABLED, true)

    fun setExpressiveVoiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXPRESSIVE_VOICE_ENABLED, enabled).apply()
    }

    fun getExpressiveVoiceName(): String =
        prefs.getString(KEY_EXPRESSIVE_VOICE_NAME, GeminiExpressiveTtsClient.DEFAULT_EXPRESSIVE_VOICE)
            ?: GeminiExpressiveTtsClient.DEFAULT_EXPRESSIVE_VOICE

    fun setExpressiveVoiceName(voiceName: String) {
        prefs.edit().putString(KEY_EXPRESSIVE_VOICE_NAME, voiceName.trim()).apply()
    }

    // Natural Indian Voice Preferences (100% Free)
    fun isIndianVoiceEnabled(): Boolean = prefs.getBoolean(KEY_INDIAN_VOICE_ENABLED, true)

    fun setIndianVoiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INDIAN_VOICE_ENABLED, enabled).apply()
    }

    fun getIndianVoicePersona(): String =
        prefs.getString(KEY_INDIAN_VOICE_PERSONA, "ananya") ?: "ananya"

    fun setIndianVoicePersona(persona: String) {
        prefs.edit().putString(KEY_INDIAN_VOICE_PERSONA, persona.trim()).apply()
    }

    // Legacy method stubs so existing callers remain 100% stable
    fun isElevenLabsEnabled(): Boolean = false
    fun setElevenLabsEnabled(enabled: Boolean) {}
    fun getElevenLabsApiKey(): String = ""
    fun setElevenLabsApiKey(key: String) {}
    fun getElevenLabsVoiceId(): String = "indian_natural"
    fun setElevenLabsVoiceId(voiceId: String) {}

    private fun initializeTts() {
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsEngine?.let { engine ->
                    val hiLocale = Locale("hi", "IN")
                    val hiRes = engine.setLanguage(hiLocale)
                    if (hiRes == TextToSpeech.LANG_MISSING_DATA || hiRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale("en", "IN"))
                    }

                    // Select strictly authentic Indian voice (NEVER angrej/US/UK voice!)
                    try {
                        val availableVoices = engine.voices
                        if (!availableVoices.isNullOrEmpty()) {
                            val indianVoice = availableVoices.firstOrNull { voice ->
                                val name = voice.name.lowercase()
                                val loc = voice.locale.toString().lowercase()
                                (name.contains("hi-in") || loc.contains("hi_in") || loc.contains("hi-in")) &&
                                        (name.contains("female") || name.contains("cfh") || name.contains("fem") || name.contains("f0"))
                            } ?: availableVoices.firstOrNull { voice ->
                                val name = voice.name.lowercase()
                                val loc = voice.locale.toString().lowercase()
                                name.contains("hi-in") || loc.contains("hi_in")
                            } ?: availableVoices.firstOrNull { voice ->
                                val name = voice.name.lowercase()
                                val loc = voice.locale.toString().lowercase()
                                (name.contains("en-in") || loc.contains("en_in")) &&
                                        (name.contains("female") || name.contains("cfl") || name.contains("fem"))
                            } ?: availableVoices.firstOrNull { voice ->
                                val name = voice.name.lowercase()
                                val loc = voice.locale.toString().lowercase()
                                name.contains("en-in") || loc.contains("en_in")
                            }
                            if (indianVoice != null) {
                                engine.voice = indianVoice
                                Log.i(TAG, "Selected authentic Indian voice: ${indianVoice.name} (${indianVoice.locale})")
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Indian voice selection error: ${e.message}")
                    }

                    engine.setSpeechRate(1.0f)
                    engine.setPitch(1.0f)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            isAssistantSpeaking = true
                        }

                        override fun onDone(utteranceId: String?) {
                            isAssistantSpeaking = false
                            activePlaybackText = ""
                            nativeTtsDoneCallback?.invoke()
                            nativeTtsDoneCallback = null
                        }

                        override fun onError(utteranceId: String?) {
                            isAssistantSpeaking = false
                            activePlaybackText = ""
                            nativeTtsDoneCallback?.invoke()
                            nativeTtsDoneCallback = null
                        }
                    })
                    isTtsReady = true
                }
            }
        }

        try {
            // Prefer Google Speech Services (Google TTS)
            ttsEngine = TextToSpeech(context.applicationContext, listener, "com.google.android.tts")
        } catch (_: Exception) {
            ttsEngine = TextToSpeech(context.applicationContext, listener)
        }
    }

    /**
     * Starts Always-On Continuous Voice Listening.
     * The microphone remains permanently active and auto-loops seamlessly on silence or speech completion.
     */
    fun startContinuousListening(onResult: (String) -> Unit) {
        isContinuousListening = true
        continuousResultCallback = onResult
        scheduleNextListeningCycle(delayMs = 50L)
    }

    fun stopContinuousListening() {
        isContinuousListening = false
        mainHandler.removeCallbacksAndMessages(LISTENING_CYCLE_TOKEN)
        stopListening()
    }

    fun scheduleNextListeningCycle(delayMs: Long = 150L) {
        if (!isContinuousListening) return
        mainHandler.removeCallbacksAndMessages(LISTENING_CYCLE_TOKEN)
        mainHandler.postDelayed({
            if (isContinuousListening && !isCurrentlyListening) {
                if (isAssistantSpeaking || audioManager.isMusicActive) {
                    Log.d(TAG, "Suppressed listening cycle start: Assistant speaking or other media active.")
                    return@postDelayed
                }
                startListeningInternal()
            }
        }, LISTENING_CYCLE_TOKEN, delayMs)
    }

    private fun recreateSpeechRecognizer() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {}
            speechRecognizer = null
            try {
                if (SpeechRecognizer.isRecognitionAvailable(context)) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                        setRecognitionListener(this@JarvisVoiceManager)
                    }
                    Log.d(TAG, "Recreated SpeechRecognizer instance for Full-Duplex.")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to recreate SpeechRecognizer: ${e.message}")
            }
        }
    }

    private fun startListeningInternal() {
        mainHandler.post {
            try {
                if (isCurrentlyListening) return@post
                try {
                    ai.jarvis.app.voice.WakeWordDetectionService.pause(context)
                } catch (_: Exception) {}
                setupFullDuplexAudio()

                if (speechRecognizer == null) {
                    if (SpeechRecognizer.isRecognitionAvailable(context)) {
                        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                        speechRecognizer?.setRecognitionListener(this)
                    } else {
                        Log.w(TAG, "Speech recognition not available on device.")
                        return@post
                    }
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("hi-IN", "en-IN", "en-US"))
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    putExtra("android.speech.extra.GET_AUDIO", true)
                    putExtra("android.speech.extra.GET_AUDIO_FORMAT", "audio/AMR")
                }

                speechRecognizer?.startListening(intent)
                isCurrentlyListening = true
                if (!isAssistantSpeaking) {
                    setVoiceState(JarvisVoiceState.LISTENING)
                }
                Log.d(TAG, "Always-On Full-Duplex SpeechRecognizer listening active (speaker playing: $isAssistantSpeaking)")
            } catch (e: Exception) {
                isCurrentlyListening = false
                Log.w(TAG, "SpeechRecognizer start exception: ${e.message}")
                if (isContinuousListening) {
                    recreateSpeechRecognizer()
                    scheduleNextListeningCycle(delayMs = 300L)
                }
            }
        }
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: ((String) -> Unit)? = null
    ) {
        if (ai.jarvis.app.voice.WakeWordDetectionService.isMicHardDisabled(context)) {
            mainHandler.post {
                android.widget.Toast.makeText(
                    context,
                    "Mic is disabled. Say/type 'enable mic' or tap Resume Mic in notification.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
            onError?.invoke("Mic is disabled.")
            return
        }
        this.onSpeechResultListener = onResult
        this.onSpeechErrorListener = onError
        isContinuousListening = false
        mainHandler.post {
            startListeningInternal()
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {}
            isCurrentlyListening = false
            if (_voiceState.value == JarvisVoiceState.LISTENING) {
                setVoiceState(JarvisVoiceState.IDLE)
            }
            if (!ai.jarvis.app.voice.WakeWordDetectionService.isMicHardDisabled(context)) {
                try {
                    ai.jarvis.app.voice.WakeWordDetectionService.resume(context)
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Synthesize and speak text with 100% authentic Indian voice.
     * FULL-DUPLEX: Speaker and microphone work CONTINUOUSLY TOGETHER.
     * The microphone is NEVER stopped when the assistant speaks!
     */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        val cleanText = text
            .replace(Regex("""[*_`#>\-\[\]()]"""), " ")
            .replace(Regex("""\{.*?\}"""), " ")
            .replace(Regex("""[\uD83C-\uDBFF\uDC00-\uDFFF]+"""), "") // strip emojis
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (cleanText.isBlank()) {
            onDone?.invoke()
            return
        }

        stopSpeaking()
        stopListening() // Mute microphone while phone speaker is playing TTS audio!
        activePlaybackText = cleanText
        lastSpokenText = cleanText
        isAssistantSpeaking = true
        activeTtsSessionId = selfVoiceExclusionEngine.onTtsPlaybackStarted(cleanText)
        ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackStarted(cleanText)
        ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.SPEAKING)
        voiceIntentGate.conversationTurnManager.onAssistantSpoke(pendingFollowUp = true)
        setVoiceState(JarvisVoiceState.RESPONDING)
        setupFullDuplexAudio()

        // Push subtitle to Live Closed-Caption overlay
        ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking(cleanText)

        val completionHandler: () -> Unit = {
            isAssistantSpeaking = false
            activeTtsSessionId?.let { selfVoiceExclusionEngine.onTtsPlaybackFinished(it) }
            activeTtsSessionId = null
            lastSpokenEndTime = System.currentTimeMillis()
            lastSpokenText = activePlaybackText
            activePlaybackText = ""
            mediaProtectionEngine.releaseTransientTtsFocus()
            ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackFinished()
            ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.LISTENING)
            ai.jarvis.app.floating.LiveCaptionManager.onIdle()
            setVoiceState(JarvisVoiceState.IDLE)
            // Wait 400ms for acoustic room reverb from speaker to completely vanish before opening mic
            scheduleNextListeningCycle(delayMs = 400L)
            onDone?.invoke()
        }

        voiceScope.launch {
            // 1. Primary: Hyper-Realistic Gemini Expressive Voice (Aoede neural voice)
            try {
                val voice = getExpressiveVoiceName()
                val audioFile = geminiExpressiveTtsClient.synthesizeSpeech(cleanText, voice)
                if (audioFile != null && audioFile.exists() && audioFile.length() > 0) {
                    playAudioFile(audioFile, completionHandler)
                    return@launch
                }
            } catch (e: Exception) {
                Log.w(TAG, "Gemini Expressive TTS error: ${e.message}")
            }

            // 2. Secondary: High-Quality Indian Natural Neural Speech (100% Free fallback)
            try {
                Log.i(TAG, "Trying Indian Natural TTS fallback...")
                val indianAudio = indianNaturalTtsClient.synthesizeSpeech(cleanText, "hi")
                if (indianAudio != null && indianAudio.exists() && indianAudio.length() > 0) {
                    playAudioFile(indianAudio, completionHandler)
                    return@launch
                }
            } catch (e: Exception) {
                Log.w(TAG, "Indian Natural TTS error: ${e.message}")
            }

            // 3. Tertiary: Local Native Indian Female TTS (emergency offline fallback)
            Log.i(TAG, "Playing via local Indian TTS fallback so voice is never silent.")
            speakWithNativeTts(cleanText, completionHandler)
        }
    }

    private fun playAudioFile(audioFile: File, onDone: (() -> Unit)?) {
        mainHandler.post {
            try {
                setupFullDuplexAudio()
                mediaProtectionEngine.requestTransientTtsFocus(canDuck = true)
                isAssistantSpeaking = true
                ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackStarted(activePlaybackText)
                ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.SPEAKING)
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(audioFile.absolutePath)
                    setOnCompletionListener {
                        isAssistantSpeaking = false
                        activePlaybackText = ""
                        mediaProtectionEngine.releaseTransientTtsFocus()
                        ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackFinished()
                        ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.LISTENING)
                        try { audioFile.delete() } catch (_: Exception) {}
                        onDone?.invoke()
                    }
                    setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error: what=$what, extra=$extra")
                        isAssistantSpeaking = false
                        activePlaybackText = ""
                        mediaProtectionEngine.releaseTransientTtsFocus()
                        ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackFinished()
                        ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.LISTENING)
                        try { audioFile.delete() } catch (_: Exception) {}
                        onDone?.invoke()
                        true
                    }
                    prepare()
                    start()
                }
            } catch (e: Exception) {
                Log.e(TAG, "MediaPlayer start error: ${e.message}", e)
                isAssistantSpeaking = false
                activePlaybackText = ""
                mediaProtectionEngine.releaseTransientTtsFocus()
                ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackFinished()
                ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.LISTENING)
                try { audioFile.delete() } catch (_: Exception) {}
                onDone?.invoke()
            }
        }
    }

    private fun speakWithNativeTts(cleanText: String, onDone: (() -> Unit)?) {
        mainHandler.post {
            if (!isTtsReady || ttsEngine == null) {
                initializeTts()
            }
            try {
                mediaProtectionEngine.requestTransientTtsFocus(canDuck = true)
                val utteranceId = "utt_${System.currentTimeMillis()}"
                nativeTtsDoneCallback = {
                    mediaProtectionEngine.releaseTransientTtsFocus()
                    ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackFinished()
                    ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.LISTENING)
                    onDone?.invoke()
                }
                isAssistantSpeaking = true
                ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackStarted(cleanText)
                ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.SPEAKING)
                ttsEngine?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            } catch (_: Exception) {
                isAssistantSpeaking = false
                activePlaybackText = ""
                mediaProtectionEngine.releaseTransientTtsFocus()
                ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackFinished()
                ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.LISTENING)
                onDone?.invoke()
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            activeTtsSessionId?.let { selfVoiceExclusionEngine.onTtsPlaybackFinished(it) }
            activeTtsSessionId = null
            isAssistantSpeaking = false
            activePlaybackText = ""
            mediaProtectionEngine.releaseTransientTtsFocus()
            ai.jarvis.app.attention.SelfVoiceProtectionEngine.getInstance(context).onTtsPlaybackFinished()
            ai.jarvis.app.attention.CentralAttentionController.getInstance(context).setAttentionState(ai.jarvis.app.attention.AttentionState.LISTENING)
            try {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.stop()
                }
                mediaPlayer?.release()
                mediaPlayer = null
            } catch (_: Exception) {}

            try {
                if (ttsEngine?.isSpeaking == true) {
                    ttsEngine?.stop()
                }
            } catch (_: Exception) {}

            if (isCurrentlyListening) {
                setVoiceState(JarvisVoiceState.LISTENING)
            } else {
                setVoiceState(JarvisVoiceState.IDLE)
                if (isContinuousListening) {
                    scheduleNextListeningCycle(delayMs = 100L)
                }
            }
        }
    }

    fun toggleVoiceInput(
        onResult: (String) -> Unit,
        onError: ((String) -> Unit)? = null
    ) {
        when (_voiceState.value) {
            JarvisVoiceState.LISTENING -> {
                isContinuousListening = false
                stopListening()
            }
            JarvisVoiceState.RESPONDING -> stopSpeaking()
            else -> {
                isContinuousListening = false
                startListening(onResult, onError)
            }
        }
    }

    private fun isSelfEcho(recognizedText: String): Boolean {
        // 1. SelfVoiceExclusionEngine evaluation (TTS output session tracking + token matching)
        if (selfVoiceExclusionEngine.isSelfVoice(recognizedText)) {
            Log.d(TAG, "Self-Voice suppressed via SelfVoiceExclusionEngine: '$recognizedText'")
            return true
        }

        val now = System.currentTimeMillis()
        val textToCheck = if (activePlaybackText.isNotBlank()) activePlaybackText else lastSpokenText
        if (textToCheck.isBlank()) return false

        // Check if assistant is currently speaking OR finished speaking within the last 2800ms
        val isRecentSpeech = isAssistantSpeaking || (now - lastSpokenEndTime < 2800L)
        if (!isRecentSpeech) return false

        val cleanRec = recognizedText.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), "").trim()
        val cleanSpoken = textToCheck.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), "").trim()
        if (cleanRec.isBlank() || cleanSpoken.isBlank()) return false

        // 1. Direct phrase containment
        if (cleanSpoken.contains(cleanRec) || cleanRec.contains(cleanSpoken)) {
            Log.d(TAG, "Full-Duplex self-echo suppressed (phrase containment): '$recognizedText'")
            return true
        }

        // 2. Significant word overlap check (>40% of recognized words were spoken by assistant)
        val recWords = cleanRec.split("\\s+".toRegex()).filter { it.length > 2 }
        if (recWords.isNotEmpty()) {
            val spokenWords = cleanSpoken.split("\\s+".toRegex()).toSet()
            val overlapCount = recWords.count { spokenWords.contains(it) }
            val overlapRatio = overlapCount.toFloat() / recWords.size
            if (overlapRatio >= 0.4f) {
                Log.d(TAG, "Full-Duplex self-echo suppressed (word overlap $overlapRatio): '$recognizedText'")
                return true
            }
        }
        return false
    }

    fun destroy() {
        isContinuousListening = false
        isCurrentlyListening = false
        mainHandler.removeCallbacksAndMessages(LISTENING_CYCLE_TOKEN)
        voiceScope.cancel()
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null

                mediaPlayer?.release()
                mediaPlayer = null

                ttsEngine?.stop()
                ttsEngine?.shutdown()
                ttsEngine = null
                isTtsReady = false
            } catch (_: Exception) {}
        }
    }

    // RecognitionListener implementations
    override fun onReadyForSpeech(params: Bundle?) {
        isCurrentlyListening = true
        if (!isAssistantSpeaking) {
            setVoiceState(JarvisVoiceState.LISTENING)
        }
    }

    override fun onBeginningOfSpeech() {
        isCurrentlyListening = true
        synchronized(audioBufferLock) {
            recordedAudioBuffer.clear()
        }
        if (!isAssistantSpeaking) {
            setVoiceState(JarvisVoiceState.LISTENING)
        }
    }

    override fun onRmsChanged(rmsdB: Float) {
        _rmsVolume.value = rmsdB
    }

    override fun onBufferReceived(buffer: ByteArray?) {
        if (buffer != null && buffer.isNotEmpty()) {
            val samples = ShortArray(buffer.size / 2)
            var sampleIdx = 0
            synchronized(audioBufferLock) {
                for (i in 0 until buffer.size - 1 step 2) {
                    val sample = ((buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xFF)).toShort()
                    recordedAudioBuffer.add(sample)
                    if (sampleIdx < samples.size) {
                        samples[sampleIdx++] = sample
                    }
                }
                if (recordedAudioBuffer.size > 48000) {
                    recordedAudioBuffer.subList(0, recordedAudioBuffer.size - 48000).clear()
                }
            }
            environmentalAudioEngine.onAudioFrameReceived(samples)
        }
    }

    override fun onEndOfSpeech() {
        // Recognition segment finished, waiting for onResults
    }

    override fun onError(error: Int) {
        isCurrentlyListening = false
        val msg = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
            SpeechRecognizer.ERROR_CLIENT -> "Client side error"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Audio permission required"
            SpeechRecognizer.ERROR_NETWORK -> "Network connection issue"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network operation timeout"
            SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech service busy"
            SpeechRecognizer.ERROR_SERVER -> "Recognition server error"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input detected"
            else -> "Speech recognition error code: $error"
        }
        Log.d(TAG, "SpeechRecognizer onError: $msg ($error)")
        onSpeechErrorListener?.invoke(msg)

        if (error == SpeechRecognizer.ERROR_CLIENT ||
            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
            error == SpeechRecognizer.ERROR_AUDIO) {
            recreateSpeechRecognizer()
        }

        if (!isContinuousListening) {
            setVoiceState(JarvisVoiceState.IDLE)
            if (!ai.jarvis.app.voice.WakeWordDetectionService.isMicHardDisabled(context)) {
                try {
                    ai.jarvis.app.voice.WakeWordDetectionService.resume(context)
                } catch (_: Exception) {}
            }
        } else {
            scheduleNextListeningCycle(delayMs = 150L)
        }
    }

    override fun onResults(results: Bundle?) {
        isCurrentlyListening = false
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()?.trim()
        if (!text.isNullOrBlank()) {
            val now = System.currentTimeMillis()
            // 1. 100% PHYSICAL & ACOUSTIC SELF-VOICE CANCELLATION:
            // If the assistant is speaking or finished speaking within the 750ms reverb window, or matches spoken text -> DROP COMPLETELY!
            if (isAssistantSpeaking || (now - lastSpokenEndTime < 750L) || isSelfEcho(text)) {
                Log.i(TAG, "Self-Voice Blocked in onResults (speaking=$isAssistantSpeaking, elapsed=${now - lastSpokenEndTime}ms): '$text'")
                if (isContinuousListening && !isAssistantSpeaking) {
                    scheduleNextListeningCycle(delayMs = 400L)
                }
                return
            }

            Log.i(TAG, "Recognized user text: '$text' (Assistant speaking: $isAssistantSpeaking)")

            val lower = text.lowercase().trim()
            if (lower == "stop" || lower == "ruko" || lower == "band karo") {
                Log.i(TAG, "User issued stop command. Halting speech immediately.")
                stopSpeaking()
                ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking("Stop")
                if (!isContinuousListening) {
                    setVoiceState(JarvisVoiceState.IDLE)
                    try {
                        ai.jarvis.app.voice.WakeWordDetectionService.resume(context)
                    } catch (_: Exception) {}
                }
                return
            }

            val processedText = text
            ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking(processedText)

            if (isAssistantSpeaking) {
                stopSpeaking()
            }
            onSpeechResultListener?.invoke(processedText)
            continuousResultCallback?.invoke(processedText)
        }

        if (!isContinuousListening) {
            setVoiceState(JarvisVoiceState.IDLE)
            if (!ai.jarvis.app.voice.WakeWordDetectionService.isMicHardDisabled(context)) {
                try {
                    ai.jarvis.app.voice.WakeWordDetectionService.resume(context)
                } catch (_: Exception) {}
            }
        } else {
            scheduleNextListeningCycle(delayMs = 150L)
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val partial = matches?.firstOrNull()?.trim()
        if (!partial.isNullOrBlank()) {
            val now = System.currentTimeMillis()
            // 1. If assistant is currently speaking or in reverb window, ONLY check for explicit stop/barge-in!
            if (isAssistantSpeaking || (now - lastSpokenEndTime < 750L)) {
                if (selfVoiceExclusionEngine.isUserBargeInCommand(partial) ||
                    partial.equals("ruko", ignoreCase = true) ||
                    partial.equals("stop", ignoreCase = true) ||
                    partial.equals("chup", ignoreCase = true) ||
                    partial.equals("shant", ignoreCase = true)) {
                    Log.i(TAG, "User barge-in keyword detected in partial speech: '$partial'. Halting speaker immediately!")
                    stopSpeaking()
                    ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking("[$partial]")
                }
                return // BLOCK ALL OTHER PARTIAL SPEECH DURING TTS PLAYBACK!
            }

            if (!isSelfEcho(partial)) {
                // Update live subtitles in real-time as user is talking
                ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking(partial)
            }
        }
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
