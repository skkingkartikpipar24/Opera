package ai.jarvis.app.agent.monitor

import android.content.Context
import android.os.PowerManager
import android.util.Log
import ai.jarvis.app.agent.AgentOrchestrator
import ai.jarvis.app.agent.AgentTurnState
import ai.jarvis.app.agent.executor.ActionExecutor
import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionAuditLogger
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.data.local.JarvisDatabase
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.data.repository.ConversationRepository
import ai.jarvis.app.floating.FloatingAssistantService
import ai.jarvis.app.floating.LiveCaptionManager
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.gemini.GeminiKeyRotationManager
import ai.jarvis.app.gemini.GeminiMediaItem
import ai.jarvis.app.gemini.GeminiStreamEvent
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.voice.WakeWordDetectionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class WatchTaskSpec(
    val watchCondition: String,
    val followUpInstruction: String,
    val mode: String = "continuous", // Stays ON until user explicitly stops it
    val targetApp: String = "",
    val durationSeconds: Int = 0
)

/**
 * 2nd AI Screen-Watcher Engine running asynchronously inside the app using the configured Gemini API key.
 * Continuously observes live screen + visual frames while showing a glowing "Online" badge on the floating HUD,
 * keeps the screen awake cleanly, and automatically wakes primary OPERA AI + speaks aloud when ready.
 */
class ScreenWatcherEngine private constructor(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var watchJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val _isWatching = MutableStateFlow(false)
    val isWatching: StateFlow<Boolean> = _isWatching.asStateFlow()

    @Volatile
    private var currentTask: WatchTaskSpec? = null

    fun startWatch(spec: WatchTaskSpec): String {
        stopWatch(silent = true)

        currentTask = spec
        _isWatching.value = true
        LiveCaptionManager.setMonitorOnline(true, spec.watchCondition.take(48))
        FloatingAssistantService.start(context)
        acquireWakeLock()

        watchJob = scope.launch {
            runWatcherLoop(spec)
        }
        Log.i(TAG, "Started 2nd-AI ScreenWatcher [${spec.mode}]: '${spec.watchCondition}' -> '${spec.followUpInstruction}'")
        return "2nd-AI Screen Watcher started (${spec.mode}). Floating button is now glowing 'Online' and watching: ${spec.watchCondition}"
    }

    fun stopWatch(silent: Boolean = false): String {
        watchJob?.cancel()
        watchJob = null
        currentTask = null
        _isWatching.value = false
        LiveCaptionManager.setMonitorOnline(false)
        releaseWakeLock()
        if (!silent) {
            Log.i(TAG, "Stopped 2nd-AI ScreenWatcher.")
        }
        return "Background Screen Watcher band kar diya gaya hai. Floating button wapas normal ho gaya 🌸"
    }

    private suspend fun runWatcherLoop(spec: WatchTaskSpec) {
        val geminiClient = GeminiApiClient(context)
        val profileManager = UserProfileManager(context)
        val isContinuous = !spec.mode.equals("once_auto_stop", ignoreCase = true)
        val isActiveChatMode = isContinuous && Regex("""(?i)\b(chat|baat|talk|reply|converse|chatgpt|whatsapp|continue)\b""")
            .containsMatchIn("${spec.watchCondition} ${spec.followUpInstruction}")
        val isSingleActionGoal = !isActiveChatMode && Regex("""(?i)\b(download|save|open|install|send|share|click)\b""")
            .containsMatchIn(spec.followUpInstruction)
        val needsVisualFrames = Regex("""(?i)\b(image|photo|picture|pic|draw|generate|create|chatgpt|download|video|render|visual)\b""")
            .containsMatchIn("${spec.watchCondition} ${spec.followUpInstruction} ${spec.targetApp}")

        val startTimeMs = System.currentTimeMillis()
        var baselineSummary = ""
        var lastSignature = ""
        var lastTriggeredReason = ""
        var ticks = 0
        var waitingForOtherPartyAfterReply = false
        var hasCompletedOneShotAction = false

        // Short settle delay so initial action finishes cleanly
        delay(if (isActiveChatMode) 500L else 700L)

        while (kotlinx.coroutines.currentCoroutineContext().isActive && _isWatching.value) {
            try {
                if (spec.durationSeconds > 0 && (System.currentTimeMillis() - startTimeMs) >= spec.durationSeconds * 1000L) {
                    val mins = (spec.durationSeconds / 60).coerceAtLeast(1)
                    val doneMsg = "Boss, $mins minute ki continuous monitoring/chat complete ho gayi hai! 🌸"
                    stopWatch()
                    WakeWordDetectionService.speak(doneMsg)
                    break
                }

                if (JarvisAccessibilityService.instance == null || !JarvisAccessibilityService.isRunning.value) {
                    delay(1500L)
                    continue
                }

                // Do not scan while Opera herself is actively executing or speaking
                val cap = LiveCaptionManager.captionState.value
                if (cap.isProcessing || cap.isSpeaking) {
                    delay(800L)
                    continue
                }

                val sc = JarvisAccessibilityService.getCurrentScreenContext()
                if (sc.packageName == context.packageName) {
                    if (spec.targetApp.isNotBlank() && ticks < 2) {
                        delay(1000L)
                        ticks++
                        continue
                    }
                }

                // Full-screen hash so bottom-screen changes/popups are never missed!
                val signature = "${sc.packageName}|${sc.summaryText.length}|${sc.summaryText.hashCode()}"
                if (ticks == 0) {
                    baselineSummary = sc.summaryText.take(900)
                }

                // If a single-action follow-up (e.g. download image, open file) already completed, do not repeat it!
                if (isSingleActionGoal && hasCompletedOneShotAction) {
                    delay(1500L)
                    continue
                }

                // Skip Gemini API call when screen hasn't changed at all (0ms local check)
                if (ticks > 0 && signature == lastSignature) {
                    delay(900L)
                    continue
                }
                if (isActiveChatMode && waitingForOtherPartyAfterReply && signature == lastSignature) {
                    delay(900L)
                    continue
                }
                lastSignature = signature

                val mediaItems: List<GeminiMediaItem>? = if (needsVisualFrames) {
                    val b64 = try {
                        JarvisAccessibilityService.captureScreenAsBase64JpegSuspend()
                    } catch (_: Exception) {
                        null
                    }
                    if (!b64.isNullOrBlank()) {
                        listOf(GeminiMediaItem("image/jpeg", b64, "Watcher Screen Frame"))
                    } else null
                } else null

                val evalPrompt = buildString {
                    appendLine("You are the 2nd Background Screen-Watcher AI inside OPERA.")
                    appendLine("Target Watch Condition: ${spec.watchCondition}")
                    appendLine("Follow-up Goal when ready: ${spec.followUpInstruction}")
                    appendLine("Mode: ${spec.mode} (activeChat=$isActiveChatMode, waitingForReply=$waitingForOtherPartyAfterReply)")
                    if (baselineSummary.isNotBlank()) {
                        appendLine("Previous Baseline UI: ${baselineSummary.take(450)}")
                    }
                    appendLine("Current Active App: ${sc.friendlyAppName} (${sc.packageName ?: "unknown"})")
                    appendLine("Current Screen UI Elements: ${sc.summaryText.take(1100)}")
                    appendLine()
                    appendLine("Evaluate strictly:")
                    appendLine("- IMPORTANT: Apps like ChatGPT often leave a stale 'Creating image' label in accessibility text even AFTER the image is done! Trust the attached screenshot FIRST: if the image is visibly rendered OR 'Reply to ChatGPT' / Share / Copy / Download buttons are visible and 'Stop generating' is NOT shown, generation is FINISHED -> return triggered=true!")
                    appendLine("- Only return triggered=false if 'Stop generating' button or active loading spinner is still running and no finished image/reply is shown.")
                    if (isActiveChatMode) {
                        appendLine("- If this is active continuous chat and the chat input box is ready (not currently generating/streaming) and either Opera hasn't sent her turn yet OR a new reply from the other AI/person is visible, return triggered=true and summarize the latest visible reply on screen in 'reason'.")
                    } else {
                        appendLine("- If an image finished generating, a download finished, or a genuinely NEW message arrived, return triggered=true with exact details in reason.")
                    }
                    appendLine("Reply ONLY with raw JSON: {\"triggered\": true/false, \"reason\": \"short clear reason or latest message text\"}")
                }

                val responseBuf = StringBuilder()
                geminiClient.streamResponse(
                    userMessage = evalPrompt,
                    history = emptyList(),
                    systemPrompt = "You are a strict JSON-only background screen condition classifier. Output only valid JSON.",
                    includeTools = false,
                    mediaItems = mediaItems,
                    overrideModel = GeminiKeyRotationManager.DEFAULT_MODEL
                ).collect { ev ->
                    if (ev is GeminiStreamEvent.TextChunk) responseBuf.append(ev.text)
                }

                val parsed = parseDecisionJson(responseBuf.toString())
                val triggered = parsed.first
                val reason = parsed.second
                Log.i(TAG, "Watcher tick=$ticks app=${sc.packageName} triggered=$triggered reason='$reason'")

                if (triggered && reason.isNotBlank() && (isActiveChatMode || reason != lastTriggeredReason)) {
                    if (isSingleActionGoal && hasCompletedOneShotAction) {
                        delay(1500L)
                        continue
                    }
                    lastTriggeredReason = reason
                    Log.i(TAG, "Watcher AI condition MET! Reason='$reason'. Waking primary OPERA AI...")

                    if (isSingleActionGoal) {
                        hasCompletedOneShotAction = true
                    }
                    wakePrimaryOperaAndExecute(spec, reason, profileManager)

                    if (!isContinuous) {
                        _isWatching.value = false
                        LiveCaptionManager.setMonitorOnline(false)
                        releaseWakeLock()
                        break
                    }

                    // Stay ONLINE if continuous mode, without repeating the completed single-shot action
                    waitingForOtherPartyAfterReply = isActiveChatMode
                    delay(1500L)
                    val refreshed = JarvisAccessibilityService.getCurrentScreenContext()
                    baselineSummary = refreshed.summaryText.take(900)
                    lastSignature = "${refreshed.packageName}|${refreshed.summaryText.length}|${refreshed.summaryText.hashCode()}"
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Watcher tick error: ${e.message}")
            }

            ticks++
            delay(900L)
        }
    }

    private suspend fun wakePrimaryOperaAndExecute(
        spec: WatchTaskSpec,
        reason: String,
        profileManager: UserProfileManager
    ) {
        try {
            LiveCaptionManager.onProgress(20, "Ready: $reason")
            val orchestrator = createBackgroundOrchestrator()
            val profile = profileManager.getProfile()
            val db = JarvisDatabase.getInstance(context)
            val convRepo = ConversationRepository(db.conversationDao(), db.messageDao())
            withContext(Dispatchers.IO) {
                convRepo.ensureConversationExists("session_primary", "OPERA Chat")
            }
            val history = withContext(Dispatchers.IO) {
                try { convRepo.getMessagesSync("session_primary").takeLast(6) } catch (_: Exception) { emptyList() }
            }

            val isChatTask = spec.mode.equals("continuous", ignoreCase = true) &&
                Regex("""(?i)\b(chat|baat|talk|reply|converse|chatgpt|whatsapp|continue)\b""")
                    .containsMatchIn("${spec.watchCondition} ${spec.followUpInstruction}")
            val directiveForOpera = buildString {
                appendLine("[AUTO-WATCHER REPORT TO OPERA - EXECUTE IMMEDIATELY]")
                appendLine("Your background Screen-Watcher AI detected that your waiting condition is now READY:")
                appendLine("Observed on screen right now: $reason")
                appendLine("Pending follow-up action: ${spec.followUpInstruction}")
                if (isChatTask) {
                    appendLine("CRITICAL CONTINUOUS CHAT RULE: Do NOT just summarize the screen! You MUST directly call `enter_screen_text` (no need to click the input box first) with a fresh, natural next reply/question on the topic, then call `submit_screen_input` to SEND it in the chat app right now! Keep your spoken summary to 1 short sentence.")
                } else {
                    appendLine("CRITICAL EXECUTION RULE: Do NOT ask '${profile.userName}, kya main click karun?' or wait for user approval. Immediately execute ALL remaining steps right now using your screen tools (`click_screen_element`, `click_coordinates`, `enter_screen_text`, `submit_screen_input`, `open_application`, etc.) until the task is 100% completed, then give a concise confirmation to ${profile.userName} so Opera speaks it aloud.")
                }
            }

            val turnResult = orchestrator.processUserTurn(directiveForOpera, history)
            val reply = when (turnResult) {
                is AgentTurnState.Completed -> turnResult.responseText.ifBlank { "Kaam complete ho gaya ${profile.userName}! ✨" }
                is AgentTurnState.Failed -> "Maine try kiya ${profile.userName}, par dikkat aayi: ${turnResult.error}"
                else -> "Update check kar liya ${profile.userName}! 🌸"
            }

            withContext(Dispatchers.IO) {
                try {
                    convRepo.addMessage("session_primary", false, reply)
                } catch (_: Exception) {}
            }

            LiveCaptionManager.onAssistantSpeaking(reply)
            // "jab opera kaam karega tab opera bolegi" -> Always speak aloud on watcher trigger!
            WakeWordDetectionService.speak(reply)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to wake primary Opera AI: ${e.message}", e)
            LiveCaptionManager.clearProgress()
        }
    }

    private fun createBackgroundOrchestrator(): AgentOrchestrator {
        val keyMgr = GeminiKeyRotationManager(context)
        val toolReg = ToolRegistry(context)
        val capReg = CapabilityRegistry(context)
        val audit = PermissionAuditLogger(context)
        val policy = PermissionPolicyEngine(context, toolReg, capReg, audit)
        val executor = ActionExecutor(context)
        val gemini = GeminiApiClient(context, keyMgr, toolReg)
        return AgentOrchestrator(
            context = context,
            geminiClient = gemini,
            toolRegistry = toolReg,
            capabilityRegistry = capReg,
            auditLogger = audit,
            policyEngine = policy,
            actionExecutor = executor
        )
    }

    private fun parseDecisionJson(raw: String): Pair<Boolean, String> {
        return try {
            val match = Regex("""\{[\s\S]*\}""").find(raw) ?: return Pair(false, "")
            val obj = JSONObject(match.value)
            Pair(obj.optBoolean("triggered", false), obj.optString("reason", "").trim())
        } catch (_: Exception) {
            Pair(false, "")
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Opera::ScreenWatcherLock").apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L) // Up to 30 min max safety timeout
            }
        } catch (_: Exception) {}
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
        wakeLock = null
    }

    companion object {
        private const val TAG = "ScreenWatcherEngine"

        @Volatile
        private var instance: ScreenWatcherEngine? = null

        fun getInstance(context: Context): ScreenWatcherEngine {
            return instance ?: synchronized(this) {
                instance ?: ScreenWatcherEngine(context.applicationContext).also { instance = it }
            }
        }
    }
}
