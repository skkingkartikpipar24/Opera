package ai.jarvis.app.floating

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import ai.jarvis.app.MainActivity
import ai.jarvis.app.agent.AgentOrchestrator
import ai.jarvis.app.agent.AgentTurnState
import ai.jarvis.app.agent.executor.ActionExecutor
import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionAuditLogger
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.gemini.GeminiKeyRotationManager
import ai.jarvis.app.model.JarvisVoiceState
import ai.jarvis.app.service.voice.JarvisVoiceManager
import ai.jarvis.app.voice.VoiceActivationManager
import ai.jarvis.app.voice.VoiceTriggerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Floating Assistant Service for JARVIS / Opera.
 *
 * Requirements:
 * 1. Animated Floating Button:
 *    - When listening to user ("meri baat sune"): glows and shines ("chamakne lage").
 *    - When processing ("process kare"): spins in a full continuous 360-degree circle ("fulll gol ghumne lag jayega").
 *    - Responding & Idle states.
 * 2. 24/7 Background Mic Continuity:
 *    - Operates when app is closed / in background.
 *    - Intercepts voice activation events, listens, processes via Gemini & Action Engine, and speaks back.
 */
class FloatingAssistantService : Service() {

    companion object {
        private const val TAG = "FloatingAssistant"
        private const val NOTIFICATION_ID = 2002

        var isBubbleVisible = false
            private set

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) {
                Log.w(TAG, "Cannot start FloatingAssistantService: SYSTEM_ALERT_WINDOW not granted.")
                return
            }
            try {
                val intent = Intent(context, FloatingAssistantService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to start FloatingAssistantService: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingAssistantService::class.java)
            context.stopService(intent)
        }
    }

    private var windowManager: WindowManager? = null
    private var floatingView: FrameLayout? = null
    private var floatingCaptionView: FloatingCaptionView? = null
    private var quickTypeOverlayView: android.view.View? = null
    private val tapHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private var backgroundVoiceManager: JarvisVoiceManager? = null
    private var agentOrchestrator: AgentOrchestrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        try {
            val notification = androidx.core.app.NotificationCompat.Builder(this, ai.jarvis.app.JarvisApplication.SYSTEM_CHANNEL_ID)
                .setContentTitle("JARVIS Live CC Companion")
                .setContentText("Transparent live caption overlay active.")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
                .build()
            startForeground(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to startForeground for FloatingAssistantService: ${e.message}")
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        // Initialize Background Intelligence Engines
        val keyManager = GeminiKeyRotationManager(this)
        val toolRegistry = ToolRegistry(this)
        val capabilityRegistry = CapabilityRegistry(this)
        val auditLogger = PermissionAuditLogger(this)
        val policyEngine = PermissionPolicyEngine(this, toolRegistry, capabilityRegistry, auditLogger)
        val actionExecutor = ActionExecutor(this)
        val geminiClient = GeminiApiClient(this, keyManager, toolRegistry)

        agentOrchestrator = AgentOrchestrator(
            context = this,
            geminiClient = geminiClient,
            toolRegistry = toolRegistry,
            capabilityRegistry = capabilityRegistry,
            auditLogger = auditLogger,
            policyEngine = policyEngine,
            actionExecutor = actionExecutor
        )

        backgroundVoiceManager = JarvisVoiceManager(this)
        val callEngine = ai.jarvis.app.telephony.LiveCallConversationEngine(
            context = this,
            geminiClient = geminiClient,
            voiceManager = backgroundVoiceManager!!
        )

        // Triple-tap quick text input & send popup overlay implementation
        var lastTapTime = 0L
        var tapCount = 0
        floatingView?.setOnClickListener {
            val currentTime = android.os.SystemClock.uptimeMillis()
            if (currentTime - lastTapTime < 500) {
                tapCount++
            } else {
                tapCount = 1
            }
            lastTapTime = currentTime

            if (tapCount >= 3) {
                tapCount = 0
                // Show floating quick text input dialog
                try {
                    val builder = android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    builder.setTitle("Opera Quick Send 🌸")
                    val input = android.widget.EditText(this)
                    input.hint = "Enter text to send..."
                    input.setTextColor(Color.WHITE)
                    input.setHintTextColor(Color.GRAY)
                    val container = FrameLayout(this)
                    val params = FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    params.leftMargin = 50
                    params.rightMargin = 50
                    input.layoutParams = params
                    container.addView(input)
                    builder.setView(container)

                    builder.setPositiveButton("Send") { _, _ ->
                        val textToSend = input.text.toString().trim()
                        if (textToSend.isNotEmpty()) {
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    agentOrchestrator?.geminiClient?.let { client ->
                                        // Process prompt or send message directly
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                    }
                    builder.setNegativeButton("Cancel", null)

                    val dialog = builder.create()
                    dialog.window?.setType(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        else
                            WindowManager.LayoutParams.TYPE_PHONE
                    )
                    dialog.show()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to show triple-tap input dialog: ${e.message}")
                }
            }
        }

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val profile = ai.jarvis.app.data.profile.UserProfileManager(this).getProfile()
        val (defGravity, defX, defY) = when (profile.transparentBoxPosition) {
            "Top Left" -> Triple(Gravity.TOP or Gravity.START, 24, 140)
            "Bottom Right" -> Triple(Gravity.BOTTOM or Gravity.END, 24, 220)
            "Bottom Left" -> Triple(Gravity.BOTTOM or Gravity.START, 24, 220)
            else -> Triple(Gravity.TOP or Gravity.END, 24, 140) // Default Top Right
        }

        // Position in screen corner by default, fully movable by dragging
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = defGravity
            x = defX
            y = defY
        }

        floatingCaptionView = FloatingCaptionView(this).apply {
            applyCustomDesign(profile.transparentBoxOpacity, profile.transparentBoxColor)
        }

        floatingView = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            addView(floatingCaptionView)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = false
        var tapCount = 0
        var lastTapAt = 0L
        var pendingSingleTap: Runnable? = null
        val charManager = FloatingCharacterManager.getInstance(this)
        var activeScale = charManager.characterScale.value
        val scaleDetector = android.view.ScaleGestureDetector(
            this,
            object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                    activeScale = (activeScale * detector.scaleFactor).coerceIn(0.55f, 2.2f)
                    floatingCaptionView?.applyCharacterScale(activeScale)
                    try { windowManager?.updateViewLayout(floatingView, params) } catch (_: Exception) {}
                    isClick = false
                    return true
                }

                override fun onScaleEnd(detector: android.view.ScaleGestureDetector) {
                    charManager.setCharacterScale(activeScale)
                }
            }
        )

        floatingView?.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (event.pointerCount > 1 || scaleDetector.isInProgress) {
                isClick = false
                return@setOnTouchListener true
            }
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                        isClick = false
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager?.updateViewLayout(floatingView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isClick) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapAt <= 650L) {
                            tapCount++
                        } else {
                            tapCount = 1
                        }
                        lastTapAt = now
                        pendingSingleTap?.let { tapHandler.removeCallbacks(it) }

                        if (tapCount >= 3) {
                            tapCount = 0
                            Log.i(TAG, "Floating bar TRIPLE-TAPPED: Opening quick-type input overlay.")
                            showQuickTypeOverlay()
                        } else {
                            val singleAction = Runnable {
                                tapCount = 0
                                Log.i(TAG, "Floating CC tapped: Interrupting speech & triggering voice input.")
                                ai.jarvis.app.voice.WakeWordDetectionService.stopSpeaking()
                                backgroundVoiceManager?.stopSpeaking()
                                ai.jarvis.app.voice.WakeWordDetectionService.startOneShotListening(
                                    onResult = { text ->
                                        val listener = MainActivity.pendingDirectiveListener
                                        if (MainActivity.isActivityVisible && listener != null) {
                                            listener.invoke(text)
                                        } else {
                                            handleRecognizedCommandInBackground(text)
                                        }
                                    }
                                )
                            }
                            pendingSingleTap = singleAction
                            tapHandler.postDelayed(singleAction, 320L)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        floatingView?.setOnLongClickListener {
            Log.i(TAG, "Floating CC long pressed: Launching main application.")
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            true
        }

        try {
            windowManager?.addView(floatingView, params)
            isBubbleVisible = true
            Log.i(TAG, "Movable Transparent CC Overlay attached successfully.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating overlay: ${e.message}", e)
        }

        // 1. Observe Global Live Caption State, Background Monitor "Online" Glow, & Real-Time % Progress
        var lastOnlineFlag = false
        serviceScope.launch {
            LiveCaptionManager.captionState.collect { caption ->
                floatingCaptionView?.setMonitorOnline(caption.isMonitorOnline, caption.monitorSummary)
                if (caption.isMonitorOnline != lastOnlineFlag && floatingView != null) {
                    lastOnlineFlag = caption.isMonitorOnline
                    if (caption.isMonitorOnline) {
                        params.flags = params.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    } else {
                        params.flags = params.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
                    }
                    try {
                        windowManager?.updateViewLayout(floatingView, params)
                    } catch (_: Exception) {}
                }
                floatingCaptionView?.updateProgress(
                    caption.progressPercent,
                    if (caption.speaker == LiveCaptionManager.Speaker.NONE) caption.progressLabel else ""
                )
                if (caption.progressPercent == null || caption.speaker == LiveCaptionManager.Speaker.ASSISTANT) {
                    when (caption.speaker) {
                        LiveCaptionManager.Speaker.USER -> {
                            floatingCaptionView?.showUserSpeech(caption.text)
                        }
                        LiveCaptionManager.Speaker.ASSISTANT -> {
                            floatingCaptionView?.showAssistantSpeech(caption.text)
                        }
                        LiveCaptionManager.Speaker.NONE -> {
                            if (caption.isProcessing) {
                                floatingCaptionView?.setVoiceState(JarvisVoiceState.PROCESSING)
                            } else if (caption.isListening) {
                                floatingCaptionView?.setVoiceState(JarvisVoiceState.LISTENING)
                            } else {
                                floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                            }
                        }
                    }
                }
            }
        }

        // 1B. Observe Live Self-Editable UI Config changes immediately
        serviceScope.launch {
            ai.jarvis.app.selfmod.LiveUiConfigManager.getInstance(this@FloatingAssistantService).config.collect { cfg ->
                floatingCaptionView?.applyLiveUiConfig(cfg)
            }
        }

        // 2. Observe Global Voice State
        serviceScope.launch {
            JarvisVoiceManager.globalVoiceState.collect { state ->
                if (LiveCaptionManager.captionState.value.progressPercent == null) {
                    floatingCaptionView?.setVoiceState(state)
                }
            }
        }

        // 3. Observe Background Voice Activation Events
        serviceScope.launch {
            VoiceActivationManager.activationEvents.collect { source ->
                if (!MainActivity.isActivityVisible) {
                    Log.i(TAG, "Background voice activation triggered via $source.")
                    startBackgroundVoiceSession()
                }
            }
        }
    }

    /**
     * Executes a complete voice session in the background when the main app is closed.
     * Glows while listening, shows live % progress while processing, and shares unified DB memory!
     */
    private fun startBackgroundVoiceSession() {
        val vm = backgroundVoiceManager ?: return
        if (vm.voiceState.value == JarvisVoiceState.RESPONDING ||
            VoiceActivationManager.isRecentSpeechReverbActive()) {
            return
        }

        floatingCaptionView?.setVoiceState(JarvisVoiceState.LISTENING)
        JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.LISTENING)

        vm.startListening(
            onResult = { recognizedText ->
                handleRecognizedCommandInBackground(recognizedText)
            },
            onError = { _ ->
                LiveCaptionManager.onIdle()
                floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
            }
        )
    }

    private fun handleRecognizedCommandInBackground(recognizedText: String) {
        val vm = backgroundVoiceManager ?: return
        val clean = recognizedText.trim()
        if (clean.isBlank()) {
            floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
            JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
            return
        }

        Log.i(TAG, "Background voice command recognized: '$clean'")
        LiveCaptionManager.onUserSpeaking(clean)
        floatingCaptionView?.showUserSpeech(clean)

        LiveCaptionManager.onProcessing("Understanding...")
        floatingCaptionView?.setVoiceState(JarvisVoiceState.PROCESSING)
        JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.PROCESSING)

        serviceScope.launch(Dispatchers.IO) {
            try {
                val db = ai.jarvis.app.data.local.JarvisDatabase.getInstance(applicationContext)
                val convRepo = ai.jarvis.app.data.repository.ConversationRepository(db.conversationDao(), db.messageDao())
                convRepo.ensureConversationExists("session_primary", "OPERA Chat")
                val history = try {
                    convRepo.getMessagesSync("session_primary")
                } catch (_: Exception) {
                    emptyList()
                }

                val orchestrator = agentOrchestrator ?: return@launch
                val turnResult = orchestrator.processUserTurn(clean, history)

                when (turnResult) {
                    is AgentTurnState.Completed -> {
                        val isMediaPlayback = turnResult.toolExecution?.toolName == "play_youtube_media" ||
                                (turnResult.toolExecution?.output?.get("hasMediaPlayback") == true)
                        val reply = if (turnResult.responseText.isBlank() && isMediaPlayback) {
                            turnResult.toolExecution?.summary ?: "YouTube par play kar rahi hoon 🎵"
                        } else {
                            turnResult.responseText.ifBlank { "Haan ji, command poori ho gayi!" }
                        }

                        try {
                            convRepo.addMessage("session_primary", true, clean)
                            convRepo.addMessage("session_primary", false, reply)
                        } catch (_: Exception) {}

                        if (isMediaPlayback) {
                            vm.stopSpeaking()
                            LiveCaptionManager.onIdle()
                            floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                            JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
                        } else {
                            LiveCaptionManager.onAssistantSpeaking(reply)
                            floatingCaptionView?.showAssistantSpeech(reply)
                            JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.RESPONDING)
                            vm.speak(reply) {
                                LiveCaptionManager.onIdle()
                                floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                                JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
                            }
                        }
                    }
                    is AgentTurnState.Failed -> {
                        val errMsg = turnResult.error
                        try {
                            convRepo.addMessage("session_primary", true, clean)
                            convRepo.addMessage("session_primary", false, errMsg)
                        } catch (_: Exception) {}
                        LiveCaptionManager.onAssistantSpeaking(errMsg)
                        floatingCaptionView?.showAssistantSpeech(errMsg)
                        JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.RESPONDING)
                        vm.speak(errMsg) {
                            LiveCaptionManager.onIdle()
                            floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                            JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
                        }
                    }
                    is AgentTurnState.RequiresConfirmation -> {
                        val confirmText = "Sir, ${turnResult.message} Kya main ye karoon?"
                        LiveCaptionManager.onAssistantSpeaking(confirmText)
                        floatingCaptionView?.showAssistantSpeech(confirmText)
                        JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.RESPONDING)
                        vm.speak(confirmText) {
                            LiveCaptionManager.onIdle()
                            floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                            JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
                        }
                    }
                    is AgentTurnState.RequiresPermission -> {
                        val permText = "Sir, is kaam ke liye permission chahiye."
                        LiveCaptionManager.onAssistantSpeaking(permText)
                        floatingCaptionView?.showAssistantSpeech(permText)
                        JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.RESPONDING)
                        vm.speak(permText) {
                            LiveCaptionManager.onIdle()
                            floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                            JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
                        }
                    }
                    else -> {
                        LiveCaptionManager.onIdle()
                        floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                        JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Background voice processing error: ${e.message}", e)
                LiveCaptionManager.onIdle()
                floatingCaptionView?.setVoiceState(JarvisVoiceState.IDLE)
                JarvisVoiceManager.updateGlobalVoiceState(JarvisVoiceState.IDLE)
            }
        }
    }

    private fun showQuickTypeOverlay() {
        if (quickTypeOverlayView != null) return
        val wm = windowManager ?: return
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()

        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#EE111320"))
                cornerRadius = 18 * density
                setStroke((1.5f * density).toInt(), Color.parseColor("#38BDF8"))
            }
        }

        val input = android.widget.EditText(this).apply {
            hint = "OPERA ko message ya command likhein..."
            setHintTextColor(Color.parseColor("#9CA3AF"))
            setTextColor(Color.WHITE)
            textSize = 14f
            background = null
            maxLines = 3
            layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val sendBtn = android.widget.Button(this).apply {
            text = "Send"
            setTextColor(Color.BLACK)
            textSize = 12f
            isAllCaps = false
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#38BDF8"))
                cornerRadius = 12 * density
            }
            setPadding((14 * density).toInt(), (6 * density).toInt(), (14 * density).toInt(), (6 * density).toInt())
            setOnClickListener {
                val msg = input.text?.toString()?.trim().orEmpty()
                dismissQuickTypeOverlay()
                if (msg.isNotBlank()) {
                    val listener = MainActivity.pendingDirectiveListener
                    if (MainActivity.isActivityVisible && listener != null) {
                        listener.invoke(msg)
                    } else {
                        handleRecognizedCommandInBackground(msg)
                    }
                }
            }
        }

        val closeBtn = android.widget.Button(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#F87171"))
            textSize = 13f
            background = null
            setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())
            setOnClickListener { dismissQuickTypeOverlay() }
        }

        container.addView(input)
        container.addView(sendBtn)
        container.addView(closeBtn)

        val overlayParams = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (90 * density).toInt()
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        try {
            wm.addView(container, overlayParams)
            quickTypeOverlayView = container
            input.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            tapHandler.postDelayed({
                imm?.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }, 120L)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show quick type overlay: ${e.message}")
        }
    }

    private fun dismissQuickTypeOverlay() {
        quickTypeOverlayView?.let { v ->
            try { windowManager?.removeView(v) } catch (_: Exception) {}
        }
        quickTypeOverlayView = null
    }

    override fun onDestroy() {
        super.onDestroy()
        isBubbleVisible = false
        tapHandler.removeCallbacksAndMessages(null)
        dismissQuickTypeOverlay()
        serviceScope.cancel()
        backgroundVoiceManager?.destroy()
        backgroundVoiceManager = null
        floatingView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {}
        }
        floatingView = null
        floatingCaptionView = null
        Log.i(TAG, "Floating assistant CC destroyed.")
    }
}
