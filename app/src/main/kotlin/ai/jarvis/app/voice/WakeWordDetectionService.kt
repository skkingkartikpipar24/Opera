package ai.jarvis.app.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import ai.jarvis.app.MainActivity
import ai.jarvis.app.R
import ai.jarvis.app.ai.ChatTemplateManager
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class WakeWordDetectionService : Service() {

    companion object {
        private const val TAG = "WakeWordService"
        private const val NOTIFICATION_ID = 2001
        private const val CHANNEL_ID = "opera_wake_word_channel"

        const val ACTION_START = "ai.jarvis.app.voice.START_WAKE_WORD"
        const val ACTION_STOP = "ai.jarvis.app.voice.STOP_WAKE_WORD"
        const val ACTION_PAUSE = "ai.jarvis.app.voice.PAUSE_WAKE_WORD"
        const val ACTION_RESUME = "ai.jarvis.app.voice.RESUME_WAKE_WORD"
        const val ACTION_DISABLE_MIC = "ai.jarvis.app.voice.DISABLE_MIC"
        const val ACTION_ENABLE_MIC = "ai.jarvis.app.voice.ENABLE_MIC"

        private const val MIC_PREFS = "opera_mic_prefs"
        private const val KEY_MIC_DISABLED = "mic_disabled"

        var isServiceRunning = false
            private set
        var isPaused = false
            private set

        var instance: WakeWordDetectionService? = null
            private set

        private val _isMicListening = MutableStateFlow(false)
        val isMicListening: StateFlow<Boolean> = _isMicListening.asStateFlow()

        private val _isMicDisabled = MutableStateFlow(false)
        val isMicDisabled: StateFlow<Boolean> = _isMicDisabled.asStateFlow()

        fun isMicHardDisabled(context: Context): Boolean {
            val disabled = context.getSharedPreferences(MIC_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_MIC_DISABLED, false)
            _isMicDisabled.value = disabled
            return disabled
        }

        private fun saveMicDisabled(context: Context, disabled: Boolean) {
            context.getSharedPreferences(MIC_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_MIC_DISABLED, disabled)
                .apply()
            _isMicDisabled.value = disabled
        }

        fun disableMic(context: Context) {
            saveMicDisabled(context, true)
            isPaused = true
            _isMicListening.value = false
            instance?.let { svc ->
                svc.mainHandler.post {
                    svc.mainHandler.removeCallbacksAndMessages(null)
                    svc.oneShotCallback = null
                    svc.oneShotErrorCallback = null
                    svc.stopListening()
                    svc.updateNotification(
                        "OPERA Mic Disabled (Muted)",
                        "Kuch nahi sun rahi — 'enable mic' likhein ya Resume Mic dabayein"
                    )
                }
            }
            try {
                if (isServiceRunning) {
                    val intent = Intent(context, WakeWordDetectionService::class.java).apply {
                        action = ACTION_DISABLE_MIC
                    }
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun enableMic(context: Context) {
            saveMicDisabled(context, false)
            isPaused = false
            try {
                val intent = Intent(context, WakeWordDetectionService::class.java).apply {
                    action = if (isServiceRunning) ACTION_ENABLE_MIC else ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isServiceRunning) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun start(context: Context) {
            val intent = Intent(context, WakeWordDetectionService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordDetectionService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun stopSpeaking() {
            try {
                instance?.voiceSessionManager?.ttsManager?.stopSpeaking()
            } catch (_: Exception) {}
            VoiceActivationManager.setTtsSpeaking(false)
        }

        fun pause(context: Context) {
            try {
                val intent = Intent(context, WakeWordDetectionService::class.java).apply {
                    action = ACTION_PAUSE
                }
                context.startService(intent)
            } catch (_: Exception) {}
        }

        fun resume(context: Context) {
            try {
                val intent = Intent(context, WakeWordDetectionService::class.java).apply {
                    action = ACTION_RESUME
                }
                context.startService(intent)
            } catch (_: Exception) {}
        }

        /**
         * Called when user taps the microphone button directly in the Chat UI.
         * Captures user voice without requiring them to say "Opera" first.
         */
        fun startOneShotListening(onResult: (String) -> Unit, onError: ((String) -> Unit)? = null) {
            instance?.triggerOneShotListening(onResult, onError)
        }

        fun stopOneShotListening() {
            instance?.cancelOneShotListening()
        }

        fun speak(text: String, onDone: (() -> Unit)? = null) {
            instance?.speakDirectly(text, onDone)
        }

        fun stopTts() {
            instance?.voiceSessionManager?.ttsManager?.stopSpeaking()
            VoiceActivationManager.setTtsSpeaking(false)
        }
    }

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private val mainHandler = Handler(Looper.getMainLooper())

    // Background Autonomous Engines (Full Tool & Screen-Aware Orchestrator with Shared Memory)
    private val voiceSessionManager by lazy { VoiceSessionManager(applicationContext) }
    private val toolRegistry by lazy { ai.jarvis.app.agent.tool.ToolRegistry(applicationContext) }
    private val capabilityRegistry by lazy { ai.jarvis.app.agent.policy.CapabilityRegistry(applicationContext) }
    private val auditLogger by lazy { ai.jarvis.app.agent.policy.PermissionAuditLogger(applicationContext) }
    private val policyEngine by lazy {
        ai.jarvis.app.agent.policy.PermissionPolicyEngine(applicationContext, toolRegistry, capabilityRegistry, auditLogger)
    }
    private val keyManager by lazy { ai.jarvis.app.gemini.GeminiKeyRotationManager(applicationContext) }
    private val geminiClient by lazy { GeminiApiClient(applicationContext, keyManager, toolRegistry) }
    private val profileManager by lazy { UserProfileManager(applicationContext) }
    private val actionExecutor by lazy { ai.jarvis.app.agent.executor.ActionExecutor(applicationContext) }
    private val agentOrchestrator by lazy {
        ai.jarvis.app.agent.AgentOrchestrator(
            context = applicationContext,
            geminiClient = geminiClient,
            toolRegistry = toolRegistry,
            capabilityRegistry = capabilityRegistry,
            auditLogger = auditLogger,
            policyEngine = policyEngine,
            actionExecutor = actionExecutor,
            profileManager = profileManager
        )
    }
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    private var isLoopActive = false
    private var oneShotCallback: ((String) -> Unit)? = null
    private var oneShotErrorCallback: ((String) -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        isMicHardDisabled(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListening()
                stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_DISABLE_MIC -> {
                saveMicDisabled(this, true)
                isPaused = true
                mainHandler.removeCallbacksAndMessages(null)
                oneShotCallback = null
                oneShotErrorCallback = null
                stopListening()
                updateNotification(
                    "OPERA Mic Disabled (Muted)",
                    "Kuch nahi sun rahi — 'enable mic' likhein ya Resume Mic dabayein"
                )
                return START_STICKY
            }
            ACTION_PAUSE -> {
                isPaused = true
                updateNotification("OPERA Voice Paused", "Background listening paused.")
                stopListening()
                return START_STICKY
            }
            ACTION_ENABLE_MIC, ACTION_RESUME -> {
                saveMicDisabled(this, false)
                isPaused = false
                updateNotification("OPERA Active (Background)", "Listening for 'Opera'...")
                scheduleNextListeningCycle(100L)
                return START_STICKY
            }
            else -> {
                isServiceRunning = true
                val hardDisabled = isMicHardDisabled(this)
                isPaused = hardDisabled
                if (hardDisabled) {
                    startForeground(
                        NOTIFICATION_ID,
                        buildNotification(
                            "OPERA Mic Disabled (Muted)",
                            "Kuch nahi sun rahi — 'enable mic' likhein ya Resume Mic dabayein"
                        )
                    )
                    stopListening()
                } else {
                    startForeground(NOTIFICATION_ID, buildNotification("OPERA Active (Background)", "Listening 24/7 for 'Opera'..."))
                    scheduleNextListeningCycle(300L)
                }
            }
        }
        return START_STICKY
    }

    fun isOperaWakeTrigger(text: String): Boolean {
        val clean = text.lowercase(Locale.ROOT).trim()
        val words = clean.split(Regex("[\\s,.:;!?]+"))
        val triggers = setOf(
            "opera", "oprah", "apra", "apera", "upera", "ubra", "oopra", "copera", "popera", "sopra",
            "upara", "aura", "ओपेरा", "ओपरा", "ऑपेरा", "उपरा", "अपेरा", "ओपर्‍हा"
        )
        if (words.any { triggers.contains(it) }) return true
        return clean.contains("opera") ||
               clean.contains("oprah") ||
               clean.contains("o para") ||
               clean.contains("oh para") ||
               clean.contains("wake up") ||
               clean.contains("uth jao") ||
               clean.contains("jaag jao") ||
               clean.contains("ओपेरा") ||
               clean.contains("ओपरा") ||
               clean.contains("ऑपेरा")
    }

    fun stripOperaWakeTrigger(text: String): String {
        val regex = Regex("(?i)^(wake\\s+up\\s+opera|uth\\s+jao\\s+opera|jaag\\s+jao\\s+opera|utho\\s+opera|ok\\s+opera|suno\\s+opera|suno\\s+oprah|hey\\s+opera|hey\\s+oprah|hello\\s+opera|hi\\s+opera|sun\\s+opera|sunie\\s+opera|opera\\s+utho|opera\\s+jaago|opera|oprah|सुनो\\s+ओपेरा|सुनो\\s+ओपरा|हे\\s+ओपेरा|हाय\\s+ओपेरा|ओपेरा\\s+उठो|जाग\\s+जाओ\\s+ओपेरा|ओपेरा|ओपरा|ऑपेरा)[,\\s:]*", RegexOption.IGNORE_CASE)
        var result = text.replace(regex, "").trim()
        if (result.startsWith("opera", ignoreCase = true) || result.startsWith("oprah", ignoreCase = true)) {
            result = result.replaceFirst(Regex("(?i)^op(era|rah)[,\\s:]*"), "").trim()
        }
        return result
    }

    fun triggerOneShotListening(onResult: (String) -> Unit, onError: ((String) -> Unit)? = null) {
        if (_isMicDisabled.value || isMicHardDisabled(this)) {
            onError?.invoke("Mic is disabled. Type 'enable mic' to turn it back on.")
            return
        }
        mainHandler.post {
            oneShotCallback = onResult
            oneShotErrorCallback = onError
            voiceSessionManager.ttsManager.stopSpeaking()
            stopListening()
            startListeningInternal()
        }
    }

    fun cancelOneShotListening() {
        mainHandler.post {
            oneShotCallback = null
            oneShotErrorCallback = null
            stopListening()
            scheduleNextListeningCycle(200L)
        }
    }

    fun speakDirectly(text: String, onDone: (() -> Unit)? = null) {
        mainHandler.post {
            stopListening()
            VoiceActivationManager.setTtsSpeaking(true)
            ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking(text)
            voiceSessionManager.speakResponse(text, allowElevenLabs = false) {
                VoiceActivationManager.setTtsSpeaking(false)
                ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                onDone?.invoke()
                if (!_isMicDisabled.value) {
                    scheduleNextListeningCycle(300L)
                }
            }
        }
    }

    private fun scheduleNextListeningCycle(delayMs: Long = 200L) {
        if (!isServiceRunning || isPaused || _isMicDisabled.value) return
        mainHandler.postDelayed({
            if (!isServiceRunning || isPaused || _isMicDisabled.value) return@postDelayed
            startListeningInternal()
        }, delayMs)
    }

    private fun startListeningInternal() {
        if (!isServiceRunning || isPaused || _isMicDisabled.value) return

        // 0. MEDIA PLAYBACK PROTECTION:
        // Pause mic for external music/videos (YouTube/Spotify), but allow barge-in listening during Opera's own TTS!
        val isExternalMediaPlaying = (audioManager?.isMusicActive == true) && !VoiceActivationManager.isTtsSpeaking
        if (isExternalMediaPlaying && oneShotCallback == null) {
            Log.d(TAG, "Other media playing (Music/Video active). Mic is automatically paused.")
            _isMicListening.value = false
            scheduleNextListeningCycle(1000L)
            return
        }

        // 1. ACTIVE PROCESSING PROTECTION (allow barge-in while speaking, pause only while thinking/calling tools):
        val captionState = ai.jarvis.app.floating.LiveCaptionManager.captionState.value
        if (captionState.isProcessing && oneShotCallback == null) {
            scheduleNextListeningCycle(700L)
            return
        }

        if (isLoopActive) return
        isLoopActive = true
        _isMicListening.value = true

        try {
            val isExplicitOneShot = oneShotCallback != null
            val started = voiceSessionManager.startSession(
                stopTts = isExplicitOneShot,
                onRecognized = { recognizedText ->
                    isLoopActive = false
                    _isMicListening.value = false
                    Log.i(TAG, "Speech recognized: '$recognizedText'")

                    // Case A: User explicitly clicked Mic in foreground Chat UI
                    val singleShot = oneShotCallback
                    if (singleShot != null) {
                        ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking(recognizedText)
                        oneShotCallback = null
                        oneShotErrorCallback = null
                        singleShot(recognizedText)
                        scheduleNextListeningCycle(500L)
                        return@startSession
                    }

                    // Filter out Opera's own speaker echo when she is speaking
                    if (VoiceActivationManager.isLikelySelfEcho(recognizedText)) {
                        Log.d(TAG, "Ignored self-echo during TTS: '$recognizedText'")
                        scheduleNextListeningCycle(450L)
                        return@startSession
                    }

                    val trimmedLower = recognizedText.trim().lowercase()
                    val isStopInterrupt = trimmedLower in setOf("stop", "ruko", "ruk", "ruk jao", "chup", "bas", "opera stop", "opera ruko", "quiet")
                    if (VoiceActivationManager.isTtsSpeaking && isStopInterrupt) {
                        Log.i(TAG, "Voice barge-in STOP received: '$recognizedText'")
                        voiceSessionManager.ttsManager.stopSpeaking()
                        VoiceActivationManager.setTtsSpeaking(false)
                        ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                        scheduleNextListeningCycle(400L)
                        return@startSession
                    }

                    // Case B: Background / Foreground Wake-Word OR Barge-In while Opera is speaking!
                    val isForegroundBargeIn = MainActivity.isActivityVisible && VoiceActivationManager.isTtsSpeaking && recognizedText.trim().length >= 3
                    if (isOperaWakeTrigger(recognizedText) || isForegroundBargeIn) {
                        if (VoiceActivationManager.isTtsSpeaking || captionState.isSpeaking) {
                            Log.i(TAG, "Voice barge-in interrupting current speech for new command: '$recognizedText'")
                            voiceSessionManager.ttsManager.stopSpeaking()
                            VoiceActivationManager.setTtsSpeaking(false)
                        }
                        val cleanCmd = if (isOperaWakeTrigger(recognizedText)) stripOperaWakeTrigger(recognizedText) else recognizedText.trim()
                        handleBackgroundOperaCommand(cleanCmd)
                    } else {
                        Log.d(TAG, "Silently ignored background utterance: did not address Opera ('$recognizedText')")
                        scheduleNextListeningCycle(800L)
                    }
                },
                onError = { err ->
                    isLoopActive = false
                    _isMicListening.value = false
                    Log.d(TAG, "Speech listener error or timeout: $err")

                    val singleErr = oneShotErrorCallback
                    if (singleErr != null) {
                        oneShotCallback = null
                        oneShotErrorCallback = null
                        singleErr(err)
                    }

                    val retryDelay = if (err.contains("7") || err.contains("6")) 1200L else 800L
                    scheduleNextListeningCycle(retryDelay)
                }
            )
            if (!started) {
                isLoopActive = false
                _isMicListening.value = false
                scheduleNextListeningCycle(300L)
            }
        } catch (e: Exception) {
            isLoopActive = false
            _isMicListening.value = false
            Log.e(TAG, "Error starting voice session: ${e.message}")
            scheduleNextListeningCycle(500L)
        }
    }

    private fun stopListening() {
        isLoopActive = false
        _isMicListening.value = false
        voiceSessionManager.sttManager.stopListening()
    }

    private fun handleBackgroundOperaCommand(cleanCmd: String) {
        val cmdLower = cleanCmd.lowercase(Locale.ROOT).trim().replace(Regex("""[.,!?]"""), "")
        val wantsDisableMic = Regex("""(?i)\b(disa?ble\s+mic|mic\s+disa?ble|mic\s+band|mic\s+off|turn\s+off\s+mic|mute\s+mic|kuch\s+mat\s+suno|kuch\s+na\s+suno|sunna\s+band)\b""").containsMatchIn(cmdLower)
        if (wantsDisableMic) {
            disableMic(applicationContext)
            speakDirectly("Theek hai, mic band kar diya hai. Ab main kuch nahi sunungi.")
            return
        }
        serviceScope.launch {
            try {
                VoiceActivationManager.setTtsSpeaking(true)
                stopListening()
                val profile = profileManager.getProfile()
                val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

                // If user said "Opera" alone without a follow-up command:
                if (cleanCmd.isBlank()) {
                    val greeting = "Haanji! 🌸 Main sun rahi hoon, batayiye kya help karoon?"
                    ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking(greeting)
                    voiceSessionManager.speakResponse(greeting, allowElevenLabs = false) {
                        VoiceActivationManager.setTtsSpeaking(false)
                        ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                        // Immediately listen for the user's follow-up request!
                        scheduleNextListeningCycle(100L)
                    }
                    return@launch
                }

                // 1. If MainActivity is currently active in foreground, hand over command to UI and return!
                if (MainActivity.isActivityVisible && MainActivity.pendingDirectiveListener != null) {
                    Log.i(TAG, "MainActivity is visible in foreground. Delegating turn to UI to prevent duplicate audio.")
                    VoiceActivationManager.setTtsSpeaking(false)
                    MainActivity.pendingDirectiveListener?.invoke(cleanCmd)
                    scheduleNextListeningCycle(1200L)
                    return@launch
                }

                ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking(cleanCmd)
                ai.jarvis.app.floating.LiveCaptionManager.onProcessing("Understanding...")

                val db = ai.jarvis.app.data.local.JarvisDatabase.getInstance(applicationContext)
                val convRepo = ai.jarvis.app.data.repository.ConversationRepository(db.conversationDao(), db.messageDao())
                withContext(Dispatchers.IO) {
                    convRepo.ensureConversationExists("session_primary", "OPERA Chat")
                }
                val history = withContext(Dispatchers.IO) {
                    try {
                        convRepo.getMessagesSync("session_primary")
                    } catch (_: Exception) {
                        emptyList()
                    }
                }

                // 2. Execute via full tool-enabled, screen-aware AgentOrchestrator with shared DB memory!
                val turnState = withContext(Dispatchers.IO) {
                    agentOrchestrator.processUserTurn(cleanCmd, history)
                }

                val (spokenReply, isMediaPlayback) = when (turnState) {
                    is ai.jarvis.app.agent.AgentTurnState.Completed -> {
                        val isYt = turnState.toolExecution?.toolName == "play_youtube_media" ||
                                (turnState.toolExecution?.output?.get("hasMediaPlayback") == true)
                        val text = if (turnState.responseText.isBlank() && isYt) {
                            turnState.toolExecution?.summary ?: "YouTube par play kar rahi hoon 🎵"
                        } else {
                            turnState.responseText
                        }
                        Pair(text, isYt)
                    }
                    is ai.jarvis.app.agent.AgentTurnState.Failed -> Pair(turnState.error, false)
                    is ai.jarvis.app.agent.AgentTurnState.RequiresConfirmation ->
                        Pair("Mujhe '${turnState.toolName}' chalane ki permission chahiye. Ek baar app kholkar approve kijiye 🌸", false)
                    is ai.jarvis.app.agent.AgentTurnState.RequiresPermission ->
                        Pair("Is kaam ke liye phone permission chahiye 🌸", false)
                    else -> Pair("Haanji Boss, ho gaya! 🌸", false)
                }

                // Save both turns to shared persistent database so Chat UI & Background Voice NEVER forget!
                withContext(Dispatchers.IO) {
                    try {
                        convRepo.addMessage("session_primary", true, cleanCmd)
                        if (spokenReply.isNotBlank()) {
                            convRepo.addMessage("session_primary", false, spokenReply)
                        }
                    } catch (_: Exception) {}
                }

                if (isMediaPlayback || spokenReply.isBlank()) {
                    VoiceActivationManager.setTtsSpeaking(false)
                    ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                    scheduleNextListeningCycle(800L)
                    return@launch
                }

                Log.i(TAG, "Opera speaking background response: '$spokenReply'")
                ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking(spokenReply)
                voiceSessionManager.speakResponse(spokenReply, allowElevenLabs = false) {
                    VoiceActivationManager.setTtsSpeaking(false)
                    ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                    scheduleNextListeningCycle(500L)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling background command: ${e.message}", e)
                VoiceActivationManager.setTtsSpeaking(false)
                ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                scheduleNextListeningCycle(400L)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "OPERA Background Voice Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Maintains 24/7 background voice listening for OPERA."
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, content: String): Notification {
        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pauseOrResumeIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordDetectionService::class.java).apply {
                action = if (_isMicDisabled.value) ACTION_ENABLE_MIC else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, WakeWordDetectionService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(launchIntent)
            .setOngoing(true)
            .addAction(
                if (_isMicDisabled.value) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (_isMicDisabled.value) "Resume Mic" else "Pause",
                pauseOrResumeIntent
            )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(title: String, content: String) {
        val notification = buildNotification(title, content)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        isServiceRunning = false
        _isMicListening.value = false
        serviceJob.cancel()
        stopListening()
    }
}
