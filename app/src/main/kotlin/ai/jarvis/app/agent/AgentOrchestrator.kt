package ai.jarvis.app.agent

import android.content.Context
import ai.jarvis.app.agent.executor.ActionExecutionResult
import ai.jarvis.app.agent.executor.ActionExecutor
import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionAuditLogger
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.agent.policy.PolicyDecisionType
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.ai.ChatTemplateManager
import ai.jarvis.app.context.ConversationContextEngine
import ai.jarvis.app.context.OfferType
import ai.jarvis.app.context.PendingOfferManager
import ai.jarvis.app.context.TurnRecord
import ai.jarvis.app.context.TurnType
import ai.jarvis.app.data.local.entity.MessageEntity
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.device.ActionPreChecker
import ai.jarvis.app.device.DeviceIntelligenceEngine
import ai.jarvis.app.device.PreCheckDecision
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.gemini.GeminiMediaItem
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.gemini.GeminiStreamEvent
import ai.jarvis.app.notification.NotificationIntelligenceEngine
import ai.jarvis.app.multitask.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class AgentTurnState {
    object Idle : AgentTurnState()
    data class Processing(val statusText: String) : AgentTurnState()
    data class OpenSystemSettings(val responseText: String) : AgentTurnState()
    data class OpenEditPanel(val responseText: String) : AgentTurnState()
    data class OpenMemoryBar(val responseText: String) : AgentTurnState()
    data class RequiresConfirmation(
        val toolName: String,
        val arguments: Map<String, Any?>,
        val title: String,
        val message: String,
        val auditLogId: String
    ) : AgentTurnState()
    data class RequiresPermission(
        val toolName: String,
        val arguments: Map<String, Any?>,
        val missingPermissions: List<String>,
        val missingSpecialAccess: List<String>,
        val rationale: String,
        val auditLogId: String
    ) : AgentTurnState()
    data class Completed(
        val responseText: String,
        val toolExecution: ActionExecutionResult? = null
    ) : AgentTurnState()
    data class Failed(val error: String) : AgentTurnState()
}

class AgentOrchestrator(
    private val context: Context,
    val geminiClient: GeminiApiClient,
    val toolRegistry: ToolRegistry,
    val capabilityRegistry: CapabilityRegistry,
    val auditLogger: PermissionAuditLogger,
    val policyEngine: PermissionPolicyEngine,
    val actionExecutor: ActionExecutor,
    val profileManager: UserProfileManager = UserProfileManager(context)
) {

    private val _agentState = MutableStateFlow<AgentTurnState>(AgentTurnState.Idle)
    val agentState: StateFlow<AgentTurnState> = _agentState.asStateFlow()

    val deviceEngine: DeviceIntelligenceEngine = DeviceIntelligenceEngine.getInstance(context)
    val actionPreChecker: ActionPreChecker = ActionPreChecker(context, deviceEngine)
    val notifEngine: NotificationIntelligenceEngine = NotificationIntelligenceEngine.getInstance(context)
    val pendingOfferManager: PendingOfferManager = PendingOfferManager.instance
    val contextEngine: ConversationContextEngine = ConversationContextEngine.getInstance(context)
    val naturalResponseEngine: NaturalResponseEngine = NaturalResponseEngine(context, geminiClient, profileManager)

    // Step 13 Multi-Task, Continuous Conversation & Natural Voice Approval Engines
    val concurrentTaskEngine: ConcurrentTaskEngine = ConcurrentTaskEngine(context)
    val voiceApprovalEngine: VoiceApprovalEngine = VoiceApprovalEngine(context)
    val continuousConversationEngine: ContinuousConversationEngine = ContinuousConversationEngine(context, concurrentTaskEngine, voiceApprovalEngine)
    val multiTaskCoordinator: MultiTaskCoordinator = MultiTaskCoordinator(context, notifEngine, deviceEngine)
    private val orchestratorScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    companion object {
        private val pastScreenViews = ArrayDeque<String>()
        private val persistentMemoryMap = java.util.concurrent.ConcurrentHashMap<String, String>()

        fun storePersistentMemory(key: String, value: String) {
            persistentMemoryMap[key.lowercase().trim()] = value
        }

        fun getPersistentMemory(key: String): String? {
            return persistentMemoryMap[key.lowercase().trim()]
        }

        fun getAllPersistentMemories(): Map<String, String> {
            return persistentMemoryMap.toMap()
        }

        private fun recordScreenView(appName: String, summary: String) {
            val clean = summary.replace("\n", " ").take(260)
            val entry = "$appName -> $clean"
            synchronized(pastScreenViews) {
                if (pastScreenViews.lastOrNull() != entry) {
                    if (pastScreenViews.size >= 5) pastScreenViews.removeFirst()
                    pastScreenViews.addLast(entry)
                }
            }
        }
        private fun getPastScreenMemoryText(): String {
            synchronized(pastScreenViews) {
                if (pastScreenViews.isEmpty()) return ""
                return pastScreenViews.mapIndexed { idx, s -> "${idx + 1}) $s" }.joinToString("\n")
            }
        }
    }

    suspend fun processUserTurn(
        userInput: String,
        history: List<MessageEntity>,
        mediaItems: List<GeminiMediaItem>? = null,
        isEditPanelMode: Boolean = false,
        onPartialResponse: (String) -> Unit = {}
    ): AgentTurnState {
        _agentState.value = AgentTurnState.Processing("Opera thinking...")

        val cleanLower = userInput.lowercase().trim().replace(Regex("""[.,!?]"""), "")

        val wantsWatcherOn = Regex("""(?i)^(opera\s+)?((on|start|chalu|enable)\s+(the\s+)?(background\s+)?watcher|(background\s+)?watcher\s+(on|start|chalu|enable)(\s+karo?)?)$""").matches(cleanLower)
        if (wantsWatcherOn) {
            val res = ai.jarvis.app.agent.monitor.ScreenWatcherEngine.getInstance(context).startWatch(
                ai.jarvis.app.agent.monitor.WatchTaskSpec(
                    watchCondition = "Continuously watch live screen for new replies, popups, downloads, or user-relevant screen changes",
                    followUpInstruction = "Monitor screen continuously and help/act when needed",
                    mode = "continuous",
                    durationSeconds = 0
                )
            )
            val msg = "Background Watcher ON kar diya hai! Floating button par 'Online' active hai — jab tak aap band karne ko nahi kahenge, yeh chalta rahega."
            onPartialResponse(msg)
            val state = AgentTurnState.Completed(msg)
            _agentState.value = state
            return state
        }

        val wantsWatcherOff = Regex("""(?i)^(opera\s+)?((off|stop|band|disable)\s+(the\s+)?(background\s+)?watcher|(background\s+)?watcher\s+(off|stop|band|disable)(\s+karo?)?)$""").matches(cleanLower)
        if (wantsWatcherOff) {
            val msg = ai.jarvis.app.agent.monitor.ScreenWatcherEngine.getInstance(context).stopWatch()
            onPartialResponse(msg)
            val state = AgentTurnState.Completed(msg)
            _agentState.value = state
            return state
        }
        val wantsDisableMic = Regex("""(?i)^(opera\s+)?(disa?ble\s+mic|mic\s+disa?ble|mic\s+band(\s+karo?)?|mic\s+off|turn\s+off\s+mic|mute\s+mic|kuch\s+mat\s+suno|kuch\s+na\s+suno|sunna\s+band(\s+karo?)?)$""").matches(cleanLower)
        if (wantsDisableMic) {
            ai.jarvis.app.voice.WakeWordDetectionService.disableMic(context)
            val msg = "Mic completely band kar diya gaya hai. Ab main kuch nahi sunungi — wapas on karne ke liye 'enable mic' likhein."
            onPartialResponse(msg)
            val state = AgentTurnState.Completed(msg)
            _agentState.value = state
            return state
        }

        val wantsEnableMic = Regex("""(?i)^(opera\s+)?(enable\s+mic|mic\s+enable|mic\s+chalu(\s+karo?)?|mic\s+on|turn\s+on\s+mic|unmute\s+mic)$""").matches(cleanLower)
        if (wantsEnableMic) {
            ai.jarvis.app.voice.WakeWordDetectionService.enableMic(context)
            val msg = "Mic wapas chalu ho gaya hai. Ab main sun rahi hoon!"
            onPartialResponse(msg)
            val state = AgentTurnState.Completed(msg)
            _agentState.value = state
            return state
        }

        if (cleanLower == "open edit panel" ||
            cleanLower == "open edit pannel" ||
            cleanLower == "edit panel kholo" ||
            cleanLower == "edit pannel kholo" ||
            cleanLower == "edit panel" ||
            cleanLower == "edit pannel"
        ) {
            val state = AgentTurnState.OpenEditPanel("Edit Panel active.")
            _agentState.value = state
            return state
        }

        if (cleanLower == "open memory bar" ||
            cleanLower == "memory bar kholo" ||
            cleanLower == "memory bar" ||
            cleanLower == "open memory" ||
            cleanLower == "memory kholo"
        ) {
            val state = AgentTurnState.OpenMemoryBar("Memory Bar active.")
            _agentState.value = state
            return state
        }

        // Optional internal settings trigger
        if (cleanLower == "tumhara system kholo" ||
            cleanLower == "tumhara system khol" ||
            cleanLower.contains("system kholo") ||
            cleanLower.contains("open system") ||
            cleanLower == "open settings" ||
            cleanLower == "settings kholo"
        ) {
            val state = AgentTurnState.OpenSystemSettings("Bilkul! Main aapka settings panel open kar rahi hoon 🌸✨")
            _agentState.value = state
            return state
        }

        // In-chat dynamic personality / prompt override triggers
        val isPersonalityReset = cleanLower == "reset personality" || cleanLower == "default personality" ||
                cleanLower == "normal ho jao" || cleanLower == "wapas opera ban jao" || cleanLower == "reset prompt" ||
                cleanLower == "original personality"

        if (isPersonalityReset) {
            profileManager.updateCustomPersonalityPrompt("")
            val resetMsg = "Arre Boss! Main wapas apni cheerful aur sweet Opera personality mein aa gayi hoon 🌸 Bataiye ab kya karein?"
            onPartialResponse(resetMsg)
            val state = AgentTurnState.Completed(resetMsg)
            _agentState.value = state
            return state
        }

        val personalityChangeMatch = Regex(
            """(?i)^(?:opera\s*,?\s*)?(?:change\s*(?:your\s*)?personality\s*(?:to|into|as)?\s*:?|personality\s*change\s*karo\s*:?|ab\s*se\s*tum\s*(.+?)\s*ki\s*tarah\s*(?:baat\s*karo|act\s*karo|behave\s*karo)?|act\s*like\s*(.+)|pretend\s*to\s*be\s*(.+)|set\s*(?:custom\s*)?prompt\s*:?)\s*(.*)$"""
        ).find(userInput.trim())

        if (personalityChangeMatch != null) {
            val rawExtracted = personalityChangeMatch.groupValues[4].trim().ifBlank {
                personalityChangeMatch.groupValues[1].ifBlank {
                    personalityChangeMatch.groupValues[2].ifBlank {
                        personalityChangeMatch.groupValues[3]
                    }
                }.trim()
            }

            if (rawExtracted.isNotBlank()) {
                val fullCustomPrompt = if (!rawExtracted.contains("You are", ignoreCase = true) &&
                    !rawExtracted.contains("Tum", ignoreCase = true) &&
                    !rawExtracted.contains("Aap", ignoreCase = true)
                ) {
                    "You are $rawExtracted. You must speak, act, reason, and behave completely in this persona at all times. Everything about your tone, vocabulary, attitude, and answers must reflect this role."
                } else {
                    rawExtracted
                }

                profileManager.updateCustomPersonalityPrompt(fullCustomPrompt)
                val newProfile = profileManager.getProfile()
                val newSystemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(newProfile)

                val confirmGreeting = try {
                    geminiClient.generateText(
                        "The user just commanded you to adopt this new personality. Enthusiastically confirm and greet them completely in-character in 1-2 punchy sentences!",
                        newSystemPrompt
                    )
                } catch (_: Exception) {
                    "Understood. Personality updated to: $rawExtracted"
                }

                val finalGreeting = confirmGreeting.trim().ifBlank {
                    "Done! My personality has been updated to: $rawExtracted"
                }
                onPartialResponse(finalGreeting)
                val state = AgentTurnState.Completed(finalGreeting)
                _agentState.value = state
                return state
            }
        }

        val profile = profileManager.getProfile()

        // Deterministic fast-path action dispatcher (executes real phone tasks & AI dynamic skills immediately!)
        val directAction = ai.jarvis.app.agent.action.DirectActionDispatcher.dispatch(userInput, profile, actionExecutor)
        if (directAction != null) {
            ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
            onPartialResponse(directAction.spokenConfirmation)
            contextEngine.recordTurn(
                TurnRecord(
                    userInput = userInput,
                    turnType = TurnType.NEW_REQUEST,
                    executedTool = directAction.toolName,
                    actionResultSummary = directAction.executionResult.summary,
                    assistantReply = directAction.spokenConfirmation
                )
            )
            val state = AgentTurnState.Completed(directAction.spokenConfirmation, directAction.executionResult)
            _agentState.value = state
            return state
        }

        val systemFileManager = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val capabilitiesContext = systemFileManager.buildCapabilitiesSummaryForPrompt(toolRegistry)
        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile, capabilitiesContext)

        // Proactive Real-Time Screen Awareness + Multimodal Visual Screen Analysis
        var effectiveMediaItems = mediaItems
        val isVisualQuery = cleanLower.contains("photo") || cleanLower.contains("video") ||
                cleanLower.contains("analyse") || cleanLower.contains("analyze") ||
                cleanLower.contains("image") || cleanLower.contains("tasveer") ||
                cleanLower.contains("kya dikh raha") || cleanLower.contains("kya chal raha") ||
                cleanLower.contains("screen dekho") || cleanLower.contains("dikh raha hai") ||
                cleanLower.contains("yeh kya hai") || cleanLower.contains("ye kya hai")

        if (effectiveMediaItems.isNullOrEmpty() && isVisualQuery && JarvisAccessibilityService.instance != null) {
            try {
                val base64Jpeg = JarvisAccessibilityService.captureScreenAsBase64JpegSuspend()
                if (!base64Jpeg.isNullOrBlank()) {
                    effectiveMediaItems = listOf(
                        ai.jarvis.app.gemini.GeminiMediaItem(
                            mimeType = "image/jpeg",
                            base64Data = base64Jpeg,
                            displayName = "Live Screen Capture"
                        )
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("AgentOrchestrator", "Screen visual capture error: ${e.message}")
            }
        }

        val screenDims = try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val b = wm.maximumWindowMetrics.bounds
                "${b.width()}x${b.height()}"
            } else {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                "${dm.widthPixels}x${dm.heightPixels}"
            }
        } catch (_: Exception) {
            val dm = context.resources.displayMetrics
            "${dm.widthPixels}x${dm.heightPixels}"
        }

        fun buildScreenContextSnippet(): String {
            if (!profile.screenAwarenessEnabled) return ""
            val a11y = JarvisAccessibilityService.instance
            if (a11y == null || !JarvisAccessibilityService.isRunning.value) {
                return "[SYSTEM TRUTH: Accessibility Automation is currently OFF.]"
            }
            return try {
                val sc = JarvisAccessibilityService.getCurrentScreenContext()
                if (sc.isExcluded) {
                    "[SYSTEM TRUTH OVERRIDE: Accessibility Automation is 100% ACTIVE ($screenDims). Current Screen: Protected privacy app]"
                } else {
                    recordScreenView(sc.friendlyAppName, sc.summaryText)
                    val pastMem = getPastScreenMemoryText()
                    val memBlock = if (pastMem.isNotBlank()) " | Past Screen Views:\n$pastMem" else ""
                    "[SYSTEM TRUTH OVERRIDE: Accessibility Automation is 100% ACTIVE ($screenDims). Match icons visually + use @(x,y) coords with click_coordinates or click_screen_element (even at bottom of screen). After tapping Install/Download/Update/Send, ALWAYS check [Overlay / Popup Window] or bottom dialogs for 'OK' / 'Download now' / 'Allow' / 'Continue' (or call confirm_screen_popup) and tap it! Live Screen -> App: ${sc.friendlyAppName} | ${sc.summaryText.take(3600)}$memBlock]"
                }
            } catch (_: Exception) {
                "[SYSTEM TRUTH OVERRIDE: Accessibility Automation is 100% ACTIVE ($screenDims).]"
            }
        }

        val isPoseStudioRequest = (cleanLower.contains("pose") || cleanLower.contains("character") ||
            cleanLower.contains("avatar") || cleanLower.contains("floating") || cleanLower.contains("floting") ||
            cleanLower.contains("feeling") || cleanLower.contains("blink") ||
            cleanLower.contains("gussa") || cleanLower.contains("naraj") ||
            cleanLower.contains("happy") || cleanLower.contains("sad") || cleanLower.contains("sorry")) &&
            (cleanLower.contains("edit") || cleanLower.contains("upload") || cleanLower.contains("pose") ||
            cleanLower.contains("studio") || cleanLower.contains("set") || cleanLower.contains("change") ||
            cleanLower.contains("badlo") || cleanLower.contains("kholo") || cleanLower.contains("lagao") ||
            cleanLower.contains("add") || cleanLower.contains("daal"))

        val ghCloudConfig = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).getConfig()
        val mentionsExternalTask = cleanLower.contains("youtube") || cleanLower.contains("whatsapp") ||
            cleanLower.contains("chatgpt") || cleanLower.contains("chrome") ||
            cleanLower.contains("instagram") || cleanLower.contains("spotify") ||
            cleanLower.contains("flashlight") || cleanLower.contains("torch") ||
            cleanLower.contains("volume") || cleanLower.contains("bluetooth") ||
            cleanLower.contains("alarm") || cleanLower.contains("call ") ||
            cleanLower.contains("sms")
        val mentionsOperaSelf = cleanLower.contains("tumhare app") || cleanLower.contains("apne app") ||
            cleanLower.contains("opera app") || cleanLower.contains("opera me") ||
            cleanLower.contains("opera ke") || cleanLower.contains("khud ko") ||
            cleanLower.contains("khud me") || cleanLower.contains("apne code") ||
            cleanLower.contains("source code") || cleanLower.contains("github") ||
            cleanLower.contains("cloud build") || cleanLower.contains("self build") ||
            cleanLower.contains("deepthink") || cleanLower.contains("suggestion") ||
            cleanLower.contains("sidebar") || cleanLower.contains("drawer") ||
            (cleanLower.contains("feature") && !mentionsExternalTask)
        val hasModAction = cleanLower.contains("hata") || cleanLower.contains("remove") ||
            cleanLower.contains("delete") || cleanLower.contains("add") ||
            cleanLower.contains("banao") || cleanLower.contains("change") ||
            cleanLower.contains("edit") || cleanLower.contains("modify") ||
            cleanLower.contains("badlo") || cleanLower.contains("update") ||
            cleanLower.contains("upgrade") || cleanLower.contains("improve") ||
            cleanLower.contains("fix") || cleanLower.contains("customize") ||
            cleanLower.contains("develop") || cleanLower.contains("create") ||
            cleanLower.contains("implement") || cleanLower.contains("make") ||
            cleanLower.contains("move") || cleanLower.contains("shift") ||
            cleanLower.contains("daal") || cleanLower.contains("lagao")
        val isThemeOnlyRequest = (cleanLower.contains("color") || cleanLower.contains("colour") ||
            cleanLower.contains("theme") || cleanLower.contains("wallpaper") ||
            cleanLower.contains("background") || cleanLower.contains("corner")) &&
            !(cleanLower.contains("button") || cleanLower.contains("option") ||
            cleanLower.contains("deepthink") || cleanLower.contains("search") ||
            cleanLower.contains("menu") || cleanLower.contains("feature") ||
            cleanLower.contains("code") || cleanLower.contains("move") ||
            cleanLower.contains("shift"))
        val isReadOnlyInspection = isEditPanelMode &&
            Regex("""(?i)^(check|list|show|view|inspect|read|search|find|status)\b|\b(tool|tools|toool|status)\b""").containsMatchIn(cleanLower) &&
            !hasModAction &&
            !cleanLower.contains("feature") &&
            !cleanLower.contains("build") &&
            !cleanLower.contains("install") &&
            !cleanLower.contains("commit") &&
            !cleanLower.contains("push")
        val isLearnAppRequest = !isEditPanelMode && (
            Regex("""(?i)\b(learn\s+app|analyze\s+app|add\s+app\b|app\s+learn|app\s+seekh|system\s+me\s+add)\b""").containsMatchIn(cleanLower) ||
            (cleanLower.contains("online details") && cleanLower.contains("ui"))
        )
        val isSelfModRequest = !isPoseStudioRequest && !isLearnAppRequest && !isReadOnlyInspection && (isEditPanelMode || (mentionsOperaSelf && hasModAction && (!mentionsExternalTask || cleanLower.contains("github") || cleanLower.contains("source code"))))
        val isCodeSelfModRequest = !isLearnAppRequest && !isReadOnlyInspection && (isEditPanelMode || (isSelfModRequest && !isThemeOnlyRequest))

        val initialScreenSnippet = buildScreenContextSnippet()
        val relevantAppKnowledge = ai.jarvis.app.selfmod.AppKnowledgeEngine.getInstance(context)
            .let { engine -> engine.formatPromptContext(engine.findRelevantKnowledge("$userInput $initialScreenSnippet")) }
        var currentTurnPrompt = buildString {
            append(userInput)
            if (isLearnAppRequest) {
                append("\n\n[SYSTEM DIRECTIVE - LEARN APP]: The user wants you to check an app on the device, search its online details & latest UI, analyze all clicks/features, and save it to OPERA's system. Call `learn_app(app_name=...)` RIGHT NOW! Do NOT call GitHub cloud build tools.")
            }
            if (isEditPanelMode) {
                if (isReadOnlyInspection) {
                    append("\n\n[EDIT PANEL WORK-ONLY MODE - INSPECT/CHECK ONLY]: Do NOT chat, flirt, or make small talk. The user only wants to check/list/inspect tools, capabilities, status, or code. Do NOT edit files, do NOT commit, and do NOT trigger cloud build or APK install! Directly inspect/list the requested tools or code (using your known capabilities / opera_system_files / cloud_search_code / cloud_read_file only if needed) and output a concise technical report.")
                } else {
                    append("\n\n[EDIT PANEL WORK-ONLY MODE]: Do NOT chat, flirt, say 'Boss', or use emojis. GitHub Cloud Self-Build is ALREADY configured (${ghCloudConfig.owner}/${ghCloudConfig.repo}). NEVER call dev_bridge_* tools. Only execute the requested system/app customization directly using cloud_search_code -> cloud_read_file -> cloud_edit_file/cloud_write_file (pre-tested automatically before commit) -> cloud_build_status(wait=true) -> cloud_download_and_install_apk(wait=true), and output concise technical status.")
                }
            }
            if (isPoseStudioRequest) {
                append("\n\n[SYSTEM DIRECTIVE - LOCAL FLOATING POSE STUDIO]: The user wants to edit/upload/switch the Floating Character Pose locally (ZERO Cloud Build needed!). If they want to upload/edit a pose ('floating bar ke saath edit karo' / 'pose studio' / 'upload'), call open_floating_pose_editor RIGHT NOW. If they only asked to switch her current feeling (idle/blink/happy/sad/angry/sorry/working/speaking), call set_floating_character_pose(feeling=...).]")
            }
            if (isSelfModRequest) {
                if (ghCloudConfig.isReady) {
                    if (isCodeSelfModRequest) {
                        append("\n\n[SYSTEM DIRECTIVE - CLOUD SELF-BUILD READY (${ghCloudConfig.owner}/${ghCloudConfig.repo}@${ghCloudConfig.branch})]: The user is asking for a structural/UI/feature upgrade in OPERA. NO EXCUSES, NO LECTURES, and DO NOT stop after only checking status! Do NOT fake this with apply_live_ui_customization! Follow this exact 4-step workflow immediately:\n1. Call cloud_search_code(query='<keyword from request>') FIRST across the entire repo to get exact file path + line numbers.\n2. Call cloud_read_file on those exact line ranges (and check imports at lines 1..60 if adding icons/components; prefer Icons.Outlined.*, Box dividers, and explicit fontSize = 13.sp over MaterialTheme/HorizontalDivider).\n3. Call cloud_edit_file (or cloud_write_file) with exact verbatim target & replacement code (never leave dangling ')' or '}'!).\n4. Call cloud_build_status(wait=true) and cloud_download_and_install_apk(wait=true).\nNEVER reply 'Done' without calling cloud_edit_file!]")
                    } else {
                        append("\n\n[SYSTEM DIRECTIVE - UI/CLOUD SELF-BUILD READY (${ghCloudConfig.owner}/${ghCloudConfig.repo}@${ghCloudConfig.branch})]: Apply theme/color/wallpaper via apply_live_ui_customization, or use cloud_read_file -> cloud_edit_file if code changes are needed.]")
                    }
                } else {
                    append("\n\n[SYSTEM DIRECTIVE - CLOUD SELF-BUILD NOT CONFIGURED]: GitHub Owner/Repo/PAT is missing in Settings. Tell the user honestly to fill GitHub Owner, Repo Name, and PAT in Settings -> GITHUB CLOUD SELF-BUILD (ZERO PC).]")
                }
            }
            val latestMedia = java.io.File(context.filesDir, "opera_system/attached_media/latest_image.jpg")
            if (latestMedia.exists() && latestMedia.length() > 0L) {
                append("\n\n[Available User Image: A user-attached image is saved locally; if asked to set an image/photo as chat background/wallpaper, call apply_live_ui_customization(chat_background_image='latest').]")
            }
            if (effectiveMediaItems != null && effectiveMediaItems.any { it.displayName == "Live Screen Capture" }) {
                append("\n\n[Live Screen Frame Captured: Image is 1:1 exact pixel resolution ($screenDims). Use exact @(x,y) coords from Live Screen nodes, or exact pixel coords within $screenDims (pass coord_space='normalized_1000' only if using 0..1000 scale).]")
            }
            if (initialScreenSnippet.isNotBlank()) {
                append("\n\n$initialScreenSnippet")
            }
            if (relevantAppKnowledge.isNotBlank()) {
                append("\n\n$relevantAppKnowledge")
            }
        }

        val accumulatedText = StringBuilder()
        var streamError: String? = null
        var lastToolExecution: ActionExecutionResult? = null
        val executedStepsLog = mutableListOf<String>()
        val openedAppsThisTurn = mutableSetOf<String>()
        var didRunTools = false
        var didRunCloudEdit = false
        var lastCloudBuildSucceeded = false
        var lastCloudBuildError: String? = null
        var cloudErrorEncountered: String? = null
        var selfModRetries = 0

        var stepMediaItems: List<ai.jarvis.app.gemini.GeminiMediaItem>? = effectiveMediaItems

        try {
            val maxToolSteps = if (isCodeSelfModRequest && ghCloudConfig.isReady) 24 else 16
            for (stepIdx in 0 until maxToolSteps) {
                val basePct = (12 + stepIdx * 9).coerceAtMost(88)
                if (didRunTools) {
                    ai.jarvis.app.floating.LiveCaptionManager.onProgress(
                        basePct,
                        "Step ${stepIdx + 1} thinking..."
                    )
                }

                accumulatedText.clear()
                val stepToolCalls = mutableListOf<GeminiStreamEvent.ToolCall>()
                var stepStreamError: String? = null

                geminiClient.streamResponse(
                    userMessage = currentTurnPrompt,
                    history = history,
                    systemPrompt = systemPrompt,
                    includeTools = true,
                    mediaItems = stepMediaItems
                ).collect { event ->
                    when (event) {
                        is GeminiStreamEvent.TextChunk -> {
                            accumulatedText.append(event.text)
                            onPartialResponse(accumulatedText.toString())
                        }
                        is GeminiStreamEvent.ToolCall -> {
                            stepToolCalls.add(event)
                        }
                        is GeminiStreamEvent.Completed -> {}
                        is GeminiStreamEvent.Error -> {
                            stepStreamError = event.message
                        }
                    }
                }

                if (stepStreamError != null && stepToolCalls.isEmpty() && accumulatedText.isBlank()) {
                    streamError = stepStreamError
                    break
                }

                // If Gemini gave a direct natural response with no tool calls, verify it isn't hallucinating a self-mod edit!
                if (stepToolCalls.isEmpty()) {
                    if (isCodeSelfModRequest && ghCloudConfig.isReady && !didRunCloudEdit && cloudErrorEncountered == null && selfModRetries < 3) {
                        selfModRetries++
                        val rejectedPreview = accumulatedText.toString().take(120)
                        android.util.Log.w("AgentOrchestrator", "SelfMod guard (retry=$selfModRetries): Gemini did not call cloud_edit_file ('$rejectedPreview'); forcing cloud tool call.")
                        accumulatedText.clear()
                        val didSearch = executedStepsLog.any { it.startsWith("Tool 'cloud_search_code'") }
                        val didRead = executedStepsLog.any { it.startsWith("Tool 'cloud_read_file'") }
                        ai.jarvis.app.floating.LiveCaptionManager.onProgress(20, if (didRead) "Applying code edit on GitHub..." else "Searching OPERA source on GitHub...")
                        currentTurnPrompt = buildString {
                            appendLine("Original user request: $userInput")
                            if (executedStepsLog.isNotEmpty()) {
                                appendLine()
                                appendLine("Executed tool results so far (KEEP AND USE THESE):")
                                executedStepsLog.forEachIndexed { i, entry ->
                                    appendLine("${i + 1}. $entry")
                                }
                            }
                            appendLine()
                            appendLine("SYSTEM REJECTION: You replied in plain text without calling cloud_edit_file! (apply_live_ui_customization cannot move/remove/add layout buttons or menus.)")
                            when {
                                !didSearch -> appendLine("NEXT REQUIRED TOOL: Call cloud_search_code(query='<keyword>') RIGHT NOW to find the exact file and line numbers.")
                                !didRead -> appendLine("NEXT REQUIRED TOOL: Call cloud_read_file(path=..., start_line=..., end_line=...) on the matching file & lines above.")
                                else -> appendLine("NEXT REQUIRED TOOL: You ALREADY read the file lines above! Do NOT call cloud_search_code again! Call cloud_edit_file(path=..., target=..., replacement=...) RIGHT NOW using the exact verbatim code lines above (strip the '123: ' line-number prefix from target!), then call cloud_build_status(wait=true) and cloud_download_and_install_apk(wait=true).")
                            }
                        }
                        continue
                    }
                    if (didRunCloudEdit && !lastCloudBuildSucceeded && selfModRetries < 4) {
                        selfModRetries++
                        android.util.Log.w("AgentOrchestrator", "SelfMod build-verify guard (retry=$selfModRetries): forcing build check / self-fix.")
                        accumulatedText.clear()
                        currentTurnPrompt = buildString {
                            appendLine("Original user request: $userInput")
                            if (executedStepsLog.isNotEmpty()) {
                                appendLine()
                                appendLine("Executed tool results so far:")
                                executedStepsLog.forEachIndexed { i, entry -> appendLine("${i + 1}. $entry") }
                            }
                            appendLine()
                            if (lastCloudBuildError != null) {
                                appendLine("BUILD FAILED ERROR: $lastCloudBuildError")
                                appendLine("You MUST fix this exact compiler/build error right now using cloud_read_file + cloud_edit_file, then call cloud_build_status(wait=true) and cloud_download_and_install_apk(wait=true).")
                            } else {
                                appendLine("You committed an edit via cloud_edit_file, but you have NOT verified a SUCCEEDED build + install yet! Call cloud_build_status(wait=true) and then cloud_download_and_install_apk(wait=true) NOW.")
                            }
                        }
                        continue
                    }
                    if (!didRunTools) {
                        ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
                    }
                    break
                }

                didRunTools = true
                // Execute all tool calls requested in this reasoning step
                for ((callIdx, call) in stepToolCalls.withIndex()) {
                    val toolPct = (basePct + ((callIdx + 1) * 12)).coerceAtMost(95)
                    ai.jarvis.app.floating.LiveCaptionManager.onProgress(
                        toolPct,
                        "Running ${call.name.replace('_', ' ')}..."
                    )

                    val requestedAppKey = (call.arguments["app_name"] as? String
                        ?: call.arguments["package_name"] as? String)?.trim()?.lowercase()
                    val result = if (call.name == "open_application" && requestedAppKey != null && openedAppsThisTurn.contains(requestedAppKey)) {
                        ActionExecutionResult.success(
                            call.name,
                            "$requestedAppKey is already open on screen. Interact with its UI directly."
                        )
                    } else {
                        try {
                            android.util.Log.i("AgentOrchestrator", "Executing tool step=$stepIdx: ${call.name} args=${call.arguments}")
                            actionExecutor.execute(call.name, call.arguments)
                        } catch (e: Exception) {
                            ActionExecutionResult.failure(call.name, "Issue while running ${call.name}: ${e.message}")
                        }
                    }
                    if (call.name == "open_application" && result.success && requestedAppKey != null) {
                        openedAppsThisTurn.add(requestedAppKey)
                    }
                    if ((call.name == "cloud_edit_file" || call.name == "cloud_write_file") && result.success) {
                        didRunCloudEdit = true
                        lastCloudBuildSucceeded = false
                        lastCloudBuildError = null
                    }
                    if (call.name == "cloud_build_status" || call.name == "cloud_download_and_install_apk") {
                        if (result.success && (call.name == "cloud_download_and_install_apk" || result.summary.contains("SUCCEEDED", ignoreCase = true))) {
                            lastCloudBuildSucceeded = true
                            lastCloudBuildError = null
                        } else if (!result.success) {
                            lastCloudBuildSucceeded = false
                            lastCloudBuildError = result.error ?: result.summary
                        }
                    }
                    if (call.name.startsWith("cloud_") && !result.success) {
                        cloudErrorEncountered = result.error ?: result.summary
                    }
                    lastToolExecution = result

                    val outcomeStr = if (result.success) {
                        "SUCCESS: ${result.summary}"
                    } else {
                        "FAILED: ${result.error ?: result.summary}"
                    }
                    android.util.Log.i("AgentOrchestrator", "Tool '${call.name}' outcome: $outcomeStr")
                    executedStepsLog.add("Tool '${call.name}'(${call.arguments}) -> $outcomeStr")

                    // Media playback: exit immediately with silent voice so audio doesn't clash with YouTube
                    if (call.name == "play_youtube_media" && result.success) {
                        ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
                        val mediaMsg = result.summary.ifBlank { "YouTube par play kar rahi hoon 🎵" }
                        contextEngine.recordTurn(
                            TurnRecord(
                                userInput = userInput,
                                turnType = TurnType.NEW_REQUEST,
                                executedTool = call.name,
                                actionResultSummary = mediaMsg,
                                assistantReply = mediaMsg
                            )
                        )
                        val completed = AgentTurnState.Completed(mediaMsg, result)
                        _agentState.value = completed
                        return completed
                    }
                }

                // Wait for target app activity / Compose UI transition before inspecting next screen state
                val launchedApp = stepToolCalls.any { it.name == "open_application" || it.name == "open_whatsapp_chat" }
                val hadUiMutation = stepToolCalls.any {
                    it.name in listOf(
                        "open_application", "click_screen_element", "click_coordinates",
                        "enter_screen_text", "submit_screen_input", "scroll_screen",
                        "perform_global_action", "open_whatsapp_chat"
                    )
                }
                if (launchedApp) {
                    kotlinx.coroutines.delay(450L)
                } else if (hadUiMutation) {
                    kotlinx.coroutines.delay(150L)
                }

                // Fast screen vision: only attach heavy JPEG when a click/action failed or screen lacks clickable nodes
                val updatedSc = if (JarvisAccessibilityService.instance != null) {
                    try { JarvisAccessibilityService.getCurrentScreenContext() } catch (_: Exception) { null }
                } else null
                val hasSparseNodes = updatedSc != null && updatedSc.summaryText.split("@(").size <= 2
                val needsVisualStepCapture = (lastToolExecution != null && !lastToolExecution!!.success) ||
                    hasSparseNodes ||
                    stepToolCalls.any { it.name == "inspect_screen" || it.name == "read_screen" }
                stepMediaItems = if (needsVisualStepCapture && JarvisAccessibilityService.instance != null) {
                    try {
                        val b64 = JarvisAccessibilityService.captureScreenAsBase64JpegSuspend()
                        if (!b64.isNullOrBlank()) {
                            listOf(ai.jarvis.app.gemini.GeminiMediaItem("image/jpeg", b64, "Live Screen Step Capture"))
                        } else null
                    } catch (_: Exception) { null }
                } else null

                val updatedScreenSnippet = buildScreenContextSnippet()
                currentTurnPrompt = buildString {
                    appendLine("Original user request: $userInput")
                    appendLine()
                    appendLine("Executed tool results so far:")
                    executedStepsLog.forEachIndexed { i, entry ->
                        appendLine("${i + 1}. $entry")
                    }
                    if (updatedScreenSnippet.isNotBlank()) {
                        appendLine()
                        appendLine("Updated Screen State right now: $updatedScreenSnippet")
                    }
                    appendLine()
                    appendLine("If more steps/tools are still needed to finish the user's request, call the next tool now. Otherwise, reply directly to ${profile.userName} in your exact persona summarizing what you genuinely completed (or honestly explaining any missing permission/issue like Accessibility if a step failed). NEVER output raw package names or debug logs.")
                }
            }
        } catch (e: Exception) {
            ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
            val errState = AgentTurnState.Failed("Communication error: ${e.message}")
            _agentState.value = errState
            return errState
        }

            val errMsg = streamError
            if (errMsg != null && accumulatedText.isBlank()) {
            ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
            val cooldownSeconds = geminiClient.keyManager.getSecondsUntilNextKeyAvailable()
            val completedText = if (cooldownSeconds > 0) {
                "Sabhi Gemini API keys ki limit reach ho chuki hai. Agli key **$cooldownSeconds seconds** mein reset hogi ⏳"
            } else {
                errMsg
            }
            contextEngine.recordTurn(
                TurnRecord(
                    userInput = userInput,
                    turnType = TurnType.NEW_REQUEST,
                    assistantReply = completedText
                )
            )
            val completed = AgentTurnState.Completed(completedText, lastToolExecution)
            _agentState.value = completed
            return completed
        }

        // If the final loop step ran tools without emitting a conversational reply, do one final text-only synthesis step
        if (didRunTools && accumulatedText.isBlank()) {
            try {
                geminiClient.streamResponse(
                    userMessage = "$currentTurnPrompt\n(Tool step budget reached. Now summarize honestly in your persona without calling any tools.)",
                    history = history,
                    systemPrompt = systemPrompt,
                    includeTools = false,
                    mediaItems = null
                ).collect { event ->
                    if (event is GeminiStreamEvent.TextChunk) {
                        accumulatedText.append(event.text)
                        onPartialResponse(accumulatedText.toString())
                    }
                }
            } catch (_: Exception) {}
        }

        // Auto-start safety guard: if user requested continuous/timed watching or Gemini claimed watcher is active without calling start_background_watcher, start it!
        val watcherAlreadyStarted = executedStepsLog.any { it.contains("start_background_watcher") }
        val userWantsWatcher = Regex("""(?i)\b(watcher|monitor|continue\s+rakh|handle\s+kar|baat\s+kar(?:te|o)?\s+r(?:ah|eh)|jab\s+ban\s+jaye|jab\s+reply|min(?:ute)?\s+tak)\b""")
            .containsMatchIn(userInput) && !userInput.contains("[AUTO-WATCHER", ignoreCase = true)
        val replyClaimedWatcher = Regex("""(?i)\b(screen[- ]watcher|online\s+kar|nazar\s+rakh|continue\s+rakhungi|sambhal(?:ti|ungi)|agla\s+.*minute\s+tak)\b""")
            .containsMatchIn(accumulatedText.toString())
        if (!watcherAlreadyStarted && (userWantsWatcher || replyClaimedWatcher) && !ai.jarvis.app.agent.monitor.ScreenWatcherEngine.getInstance(context).isWatching.value) {
            val minMatch = Regex("""(?i)(\d+)\s*(?:min|minute)""").find(userInput)
            val secMatch = Regex("""(?i)(\d+)\s*(?:sec|second)""").find(userInput)
            val parsedDurationSec = minMatch?.groupValues?.get(1)?.toIntOrNull()?.times(60)
                ?: secMatch?.groupValues?.get(1)?.toIntOrNull()
                ?: 120
            val isCont = Regex("""(?i)\b(continue|baat|chat|handle|minute|min\s+tak)\b""").containsMatchIn(userInput)
            actionExecutor.execute(
                "start_background_watcher",
                mapOf(
                    "watch_condition" to if (isCont) "Target app chat input is ready or a new reply is visible on screen" else "Requested operation finishes on screen",
                    "follow_up_instruction" to userInput,
                    "mode" to if (isCont) "continuous" else "once_auto_stop",
                    "duration_seconds" to 0
                )
            )
        }

        if (isCodeSelfModRequest && ghCloudConfig.isReady && !didRunCloudEdit) {
            accumulatedText.clear()
            val honestMsg = if (cloudErrorEncountered != null) {
                "Boss, GitHub Cloud Self-Build me error aaya: $cloudErrorEncountered. Isliye code edit nahi ho paya — kripya Settings me GitHub config/PAT check karein."
            } else {
                "Boss, maine GitHub se source code read kiya tha lekin edit commit (`cloud_edit_file`) complete nahi ho paya. Maine koi jhootha/fake change apply nahi kiya — ek baar phir se bolein ya thoda specific batayein."
            }
            accumulatedText.append(honestMsg)
            onPartialResponse(honestMsg)
        } else if (didRunCloudEdit && !lastCloudBuildSucceeded) {
            accumulatedText.clear()
            val buildFailMsg = if (!lastCloudBuildError.isNullOrBlank()) {
                "Boss, maine code edit GitHub par commit kiya tha, lekin Cloud APK Build fail ho gaya:\n$lastCloudBuildError\nIsliye naya update install nahi hua hai."
            } else {
                "Boss, maine code edit GitHub par commit kar diya hai, lekin Cloud APK Build abhi complete/verify nahi hua. Ek minute baad 'Check cloud_build_status and install' bolein."
            }
            accumulatedText.append(buildFailMsg)
            onPartialResponse(buildFailMsg)
        }

        if (didRunTools) {
            ai.jarvis.app.companion.ProactiveScreenCoPilotEngine.getInstance(context).markRecentAgentActivity()
            ai.jarvis.app.floating.LiveCaptionManager.onProgress(100, "Complete")
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                kotlinx.coroutines.delay(2200L)
                if (ai.jarvis.app.floating.LiveCaptionManager.captionState.value.progressPercent == 100) {
                    ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
                }
            }
        } else {
            ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
        }

        // Conversational response completed
        val finalText = accumulatedText.toString().trim()
        val lastExec = lastToolExecution
        val fallbackSummary = if (executedStepsLog.isNotEmpty() && lastExec != null) {
            lastExec.summary
        } else {
            "Haanji ${profile.userName}, main yahin hoon! 🌸 Batayiye main aapki kya madad karoon?"
        }
        val completedText = finalText.ifBlank { fallbackSummary }
        contextEngine.recordTurn(
            TurnRecord(
                userInput = userInput,
                turnType = TurnType.NEW_REQUEST,
                executedTool = lastToolExecution?.toolName,
                actionResultSummary = lastToolExecution?.summary,
                assistantReply = completedText
            )
        )
        val completed = AgentTurnState.Completed(completedText, lastToolExecution)
        _agentState.value = completed
        return completed
    }

    private suspend fun handleToolExecution(
        toolName: String,
        arguments: Map<String, Any?>,
        originalInput: String
    ): AgentTurnState {
        // Step 12: Action Pre-Check against live device reality
        val preCheck = actionPreChecker.preCheckAction(toolName, arguments)
        if (preCheck.decision == PreCheckDecision.NO_ACTION_ALREADY_IN_STATE) {
            val reply = naturalResponseEngine.generateRedundantActionResponse(originalInput, preCheck)
            contextEngine.recordTurn(
                TurnRecord(
                    userInput = originalInput,
                    turnType = TurnType.NEW_REQUEST,
                    executedTool = toolName,
                    toolArguments = arguments,
                    actionResultSummary = preCheck.explanation,
                    assistantReply = reply,
                    isRedundant = true
                )
            )
            val completed = AgentTurnState.Completed(reply)
            _agentState.value = completed
            return completed
        }

        _agentState.value = AgentTurnState.Processing("Evaluating policy for '$toolName'...")
        val evaluation = policyEngine.evaluatePolicy(toolName, arguments)
        val auditEntry = auditLogger.recordEvaluation(toolName, arguments, evaluation)

        when (evaluation.decision) {
            PolicyDecisionType.ALLOW_IMMEDIATE -> {
                _agentState.value = AgentTurnState.Processing("Executing $toolName...")
                val result = actionExecutor.execute(toolName, arguments)
                auditLogger.updateExecutionResult(auditEntry.id, result.success, result.summary)

                // Verify Hardware State After Execution
                val verifiedState = when (toolName) {
                    "toggle_flashlight", "turn_on_flashlight" -> {
                        val state = deviceEngine.refreshTorchState()
                        contextEngine.updateDeviceState("flashlight", state.value)
                        "Flashlight is now ${if (state.value == true) "ON" else "OFF"}"
                    }
                    "toggle_bluetooth", "enable_bluetooth" -> {
                        val state = deviceEngine.refreshBluetoothState()
                        contextEngine.updateDeviceState("bluetooth", state.value)
                        "Bluetooth is now ${if (state.value == true) "ON" else "OFF"}"
                    }
                    "toggle_wifi", "enable_wifi" -> {
                        val state = deviceEngine.refreshWifiState()
                        contextEngine.updateDeviceState("wifi", state.value)
                        "Wi-Fi is now ${if (state.value == true) "ON" else "OFF"}"
                    }
                    else -> result.summary
                }

                val responseText = naturalResponseEngine.generateVerifiedActionResponse(
                    userInput = originalInput,
                    toolName = toolName,
                    arguments = arguments,
                    result = result,
                    verifiedState = verifiedState
                )

                contextEngine.recordTurn(
                    TurnRecord(
                        userInput = originalInput,
                        turnType = TurnType.NEW_REQUEST,
                        executedTool = toolName,
                        toolArguments = arguments,
                        actionResultSummary = result.summary,
                        assistantReply = responseText,
                        isRedundant = false
                    )
                )

                val completed = AgentTurnState.Completed(responseText, result)
                _agentState.value = completed
                return completed
            }

            PolicyDecisionType.REQUIRE_PERMISSION -> {
                val permList = evaluation.missingPermissions + evaluation.missingSpecialAccess
                val rationale = "Executing '${toolName}' requires authorization: ${permList.joinToString(", ")}."
                val reqPermState = AgentTurnState.RequiresPermission(
                    toolName = toolName,
                    arguments = arguments,
                    missingPermissions = evaluation.missingPermissions,
                    missingSpecialAccess = evaluation.missingSpecialAccess,
                    rationale = rationale,
                    auditLogId = auditEntry.id
                )
                _agentState.value = reqPermState
                return reqPermState
            }

            PolicyDecisionType.REQUIRE_CONFIRMATION -> {
                val desc = evaluation.confirmationMessage ?: "Please confirm execution of $toolName."
                val reqConfState = AgentTurnState.RequiresConfirmation(
                    toolName = toolName,
                    arguments = arguments,
                    title = evaluation.confirmationTitle ?: "Confirmation Required",
                    message = desc,
                    auditLogId = auditEntry.id
                )
                // Register in VoiceApprovalEngine for natural voice approval ("kar de", "haan", etc.)
                voiceApprovalEngine.registerPendingApproval(
                    PendingActionApproval(
                        actionType = toolName,
                        description = desc,
                        targetEntity = toolName,
                        parameters = arguments,
                        onExecute = {
                            val res = actionExecutor.execute(toolName, arguments)
                            TaskExecutionOutcome(res.success, res.summary, null, null)
                        }
                    )
                )
                _agentState.value = reqConfState
                return reqConfState
            }

            PolicyDecisionType.REJECT -> {
                val reason = evaluation.rejectionReason ?: "Action was rejected by security policy."
                val rejectedText = "Action Rejected: $reason"
                auditLogger.updateExecutionResult(auditEntry.id, false, rejectedText)
                val completed = AgentTurnState.Completed(rejectedText)
                _agentState.value = completed
                return completed
            }
        }
    }

    suspend fun executeConfirmedAction(
        toolName: String,
        arguments: Map<String, Any?>,
        auditLogId: String
    ): ActionExecutionResult {
        _agentState.value = AgentTurnState.Processing("Executing confirmed action '$toolName'...")
        val result = actionExecutor.execute(toolName, arguments)
        auditLogger.updateExecutionResult(auditLogId, result.success, result.summary)

        val responseText = if (result.success) {
            "Action Confirmed & Executed: ${result.summary}"
        } else {
            "Execution Failed: ${result.error ?: result.summary}"
        }
        _agentState.value = AgentTurnState.Completed(responseText, result)
        return result
    }

    fun cancelPendingAction(toolName: String, auditLogId: String) {
        auditLogger.updateExecutionResult(auditLogId, false, "Cancelled by user.")
        _agentState.value = AgentTurnState.Completed("Action '$toolName' was cancelled.")
    }

    fun resetState() {
        _agentState.value = AgentTurnState.Idle
    }

    private fun isNotificationQuery(input: String): Boolean {
        val clean = input.lowercase().trim()
        val hasNotifKeyword = clean.contains("notification") || clean.contains("notif")
        val hasQueryIntent = clean.contains("kitne") || clean.contains("kya") || clean.contains("aaye") ||
                clean.contains("aaya") || clean.contains("check") || clean.contains("batao") ||
                clean.contains("padho") || clean.contains("kholo") || clean.contains("dekh") ||
                clean.contains("read") || clean.contains("list") || clean.contains("show")
        return hasNotifKeyword && (hasQueryIntent || clean.length < 25)
    }
}
