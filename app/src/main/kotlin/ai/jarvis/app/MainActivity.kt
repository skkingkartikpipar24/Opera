package ai.jarvis.app

import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ai.jarvis.app.agent.AgentOrchestrator
import ai.jarvis.app.agent.AgentTurnState
import ai.jarvis.app.agent.executor.ActionExecutor
import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionAuditLogger
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.data.local.JarvisDatabase
import ai.jarvis.app.data.local.entity.MessageEntity
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.data.repository.ConversationRepository
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.gemini.GeminiKeyRotationManager
import ai.jarvis.app.gemini.GeminiMediaItem
import ai.jarvis.app.gemini.MediaHelper
import ai.jarvis.app.model.ChatMessage
import ai.jarvis.app.model.JarvisScreen
import ai.jarvis.app.model.JarvisVoiceState
import ai.jarvis.app.permission.PermissionManager
import ai.jarvis.app.permission.model.JarvisPermission
import ai.jarvis.app.service.voice.JarvisVoiceManager
import ai.jarvis.app.ui.screens.ConversationScreen
import ai.jarvis.app.ui.screens.OnboardingScreen
import ai.jarvis.app.ui.screens.PermissionCenterScreen
import ai.jarvis.app.ui.screens.PermissionDetailScreen
import ai.jarvis.app.ui.screens.PrivacyControlScreen
import ai.jarvis.app.ui.screens.SettingsScreen
import androidx.compose.ui.graphics.Color
import ai.jarvis.app.ui.theme.JarvisTheme
import ai.jarvis.app.ui.theme.ObsidianBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    companion object {
        @Volatile
        var isActivityVisible: Boolean = false
            private set
        var pendingDirectiveListener: ((String) -> Unit)? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Hide status bar completely (no time, icons, or battery overlay)
        val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())

        setContent {
            JarvisApp()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        val directive = intent?.getStringExtra("DIRECTIVE")
        android.util.Log.i("MainActivity", "onNewIntent received DIRECTIVE: '$directive'")
        if (!directive.isNullOrBlank()) {
            pendingDirectiveListener?.invoke(directive)
        }
    }

    override fun onResume() {
        super.onResume()
        isActivityVisible = true
        val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
    }

    override fun onPause() {
        super.onPause()
        isActivityVisible = false
    }

    override fun onDestroy() {
        super.onDestroy()
        isActivityVisible = false
    }
}

@Composable
fun JarvisApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var isDarkTheme by remember { mutableStateOf(true) }

    // 1. Singletons & Profile Managers
    val profileManager = remember { UserProfileManager(context) }
    val keyManager = remember { GeminiKeyRotationManager(context) }
    val voiceManager = remember { JarvisVoiceManager(context) }
    val permissionManager = remember { PermissionManager(context) }
    val database = remember { JarvisDatabase.getInstance(context) }
    val conversationRepository = remember {
        ConversationRepository(database.conversationDao(), database.messageDao())
    }

    // 2. Action & Policy Tools
    val toolRegistry = remember { ToolRegistry(context) }
    val capabilityRegistry = remember { CapabilityRegistry(context) }
    val auditLogger = remember { PermissionAuditLogger(context) }
    val policyEngine = remember {
        PermissionPolicyEngine(context, toolRegistry, capabilityRegistry, auditLogger)
    }
    val actionExecutor = remember { ActionExecutor(context) }

    // 3. Gemini Cloud AI Client & Agent Orchestrator
    val geminiClient = remember {
        GeminiApiClient(context, keyManager, toolRegistry)
    }
    val agentOrchestrator = remember {
        AgentOrchestrator(
            context = context,
            geminiClient = geminiClient,
            toolRegistry = toolRegistry,
            capabilityRegistry = capabilityRegistry,
            auditLogger = auditLogger,
            policyEngine = policyEngine,
            actionExecutor = actionExecutor,
            profileManager = profileManager
        )
    }

    // Determine initial screen based on onboarding & identity registration status
    var currentScreen by remember {
        mutableStateOf(
            when {
                !profileManager.isOnboardingCompleted() -> JarvisScreen.ONBOARDING
                !profileManager.isIdentityConfigured() -> JarvisScreen.IDENTITY_SETUP
                else -> JarvisScreen.CONVERSATION
            }
        )
    }

    val managerVoiceState by voiceManager.voiceState.collectAsState()
    val isServiceMicListening by ai.jarvis.app.voice.WakeWordDetectionService.isMicListening.collectAsState()
    var voiceState by remember { mutableStateOf(JarvisVoiceState.IDLE) }
    val activeVoiceState = when {
        isServiceMicListening -> JarvisVoiceState.LISTENING
        managerVoiceState != JarvisVoiceState.IDLE -> managerVoiceState
        else -> voiceState
    }

    var inspectedPermission by remember { mutableStateOf<JarvisPermission?>(null) }
    val agentTurnState by agentOrchestrator.agentState.collectAsState()
    val cooldownSeconds by keyManager.rateLimitCooldownSeconds.collectAsState()
    var isThinking by remember { mutableStateOf(false) }

    val interruptionManager = remember { ai.jarvis.app.voice.interruption.VoiceInterruptionManager(context) }
    val liveCallEngine = remember {
        ai.jarvis.app.telephony.LiveCallConversationEngine.instance ?: ai.jarvis.app.telephony.LiveCallConversationEngine(
            context = context,
            geminiClient = geminiClient,
            voiceManager = voiceManager
        )
    }

    // Runtime Permission Launcher
    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        permissionManager.refresh(context)
        inspectedPermission?.let { inspected ->
            val updated = permissionManager.permissions.value.find { it.id == inspected.id }
            if (updated != null) inspectedPermission = updated
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val neededPerms = listOf(
            android.Manifest.permission.READ_PHONE_STATE,
            android.Manifest.permission.ANSWER_PHONE_CALLS,
            android.Manifest.permission.CALL_PHONE,
            android.Manifest.permission.READ_CONTACTS,
            android.Manifest.permission.READ_CALL_LOG
        ).filter {
            androidx.core.content.ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (neededPerms.isNotEmpty()) {
            runtimePermissionLauncher.launch(neededPerms.toTypedArray())
        }
    }

    var attachedMediaName by remember { mutableStateOf<String?>(null) }
    var attachedMediaItem by remember { mutableStateOf<GeminiMediaItem?>(null) }

    // Media Launchers (Camera, Gallery, File) with Multimodal Base64 processing
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val name = "Photo_${System.currentTimeMillis() % 10000}.jpg"
            attachedMediaItem = MediaHelper.bitmapToGeminiMedia(bitmap, displayName = name)
            attachedMediaName = name
            android.widget.Toast.makeText(context, "Captured: $name", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            attachedMediaItem = MediaHelper.processUri(context, uri)
            attachedMediaName = attachedMediaItem?.displayName ?: "Image.jpg"
            android.widget.Toast.makeText(context, "Selected: $attachedMediaName", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            attachedMediaItem = MediaHelper.processUri(context, uri)
            attachedMediaName = attachedMediaItem?.displayName ?: "Document.pdf"
            android.widget.Toast.makeText(context, "Attached: $attachedMediaName", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val liveUiConfigManager = remember { ai.jarvis.app.selfmod.LiveUiConfigManager.getInstance(context) }
    val liveUiConfig by liveUiConfigManager.config.collectAsState()

    var currentSessionId by remember { mutableStateOf("session_primary") }
    val conversations by conversationRepository.getConversations().collectAsState(initial = emptyList())

    val userProfile = profileManager.getProfile()
    val defaultWelcomeText = if (userProfile.userName.isNotBlank() && userProfile.userName != "Sir") {
        "Namaste ${userProfile.userName}! 🌸 Main Opera hoon — aapki intelligent aur cheerful AI companion. Batayiye, aaj kis baare mein baat karna chahenge?"
    } else {
        "Namaste! 🌸 Main Opera hoon — aapki intelligent aur cheerful AI companion. Batayiye, aaj kis baare mein baat karna chahenge?"
    }
    val welcomeText = liveUiConfig.welcomeMessage.ifBlank { defaultWelcomeText }

    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                id = "m1",
                isUser = false,
                text = welcomeText,
                timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            )
        )
    }

    fun resetMessagesToWelcome() {
        messages.clear()
        messages.add(
            ChatMessage(
                id = "m1",
                isUser = false,
                text = welcomeText,
                timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            )
        )
    }

    suspend fun syncMessagesFromDatabase(sessionId: String = currentSessionId) {
        try {
            conversationRepository.ensureConversationExists(sessionId, "New conversation")
            val saved = conversationRepository.getMessagesSync(sessionId)
            val nonBlank = saved.filter { it.content.isNotBlank() }
            if (nonBlank.isNotEmpty()) {
                messages.clear()
                nonBlank.forEach { entity ->
                    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entity.timestamp))
                    messages.add(
                        ChatMessage(
                            id = entity.id,
                            isUser = entity.isUser,
                            text = entity.content,
                            timestamp = timeStr
                        )
                    )
                }
            } else {
                resetMessagesToWelcome()
            }
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Failed to load chat history: ${e.message}")
        }
    }

    // Lifecycle observer for permissions & syncing background voice history into chat UI
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionManager.refresh(context)
                inspectedPermission?.let { inspected ->
                    val updated = permissionManager.permissions.value.find { it.id == inspected.id }
                    if (updated != null) inspectedPermission = updated
                }
                if (!isThinking) {
                    coroutineScope.launch { syncMessagesFromDatabase() }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Load full persisted conversation history from database on startup & session switch
    androidx.compose.runtime.LaunchedEffect(currentSessionId) {
        syncMessagesFromDatabase(currentSessionId)
    }

    // Hardware Back Navigation
    BackHandler(enabled = currentScreen != JarvisScreen.CONVERSATION && currentScreen != JarvisScreen.ONBOARDING) {
        currentScreen = when (currentScreen) {
            JarvisScreen.PERMISSION_DETAIL, JarvisScreen.PRIVACY_CONTROLS -> JarvisScreen.PERMISSIONS
            JarvisScreen.PERMISSIONS -> JarvisScreen.SETTINGS
            JarvisScreen.SETTINGS, JarvisScreen.FLOATING_POSE_STUDIO -> JarvisScreen.CONVERSATION
            else -> JarvisScreen.CONVERSATION
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        ai.jarvis.app.floating.FloatingCharacterManager.getInstance(context).openPoseStudioSignal.collect {
            currentScreen = JarvisScreen.FLOATING_POSE_STUDIO
        }
    }

    fun sendUserMessage(text: String, mediaItem: GeminiMediaItem? = null) {
        val promptForDisplay = if (mediaItem != null && !text.contains(mediaItem.displayName)) {
            if (text.isNotBlank()) "[${mediaItem.displayName}] $text" else "[${mediaItem.displayName}] Please examine and describe this media."
        } else {
            text
        }
        if (mediaItem != null && mediaItem.mimeType.startsWith("image/", ignoreCase = true)) {
            try {
                val mediaDir = java.io.File(context.filesDir, "opera_system/attached_media").apply { mkdirs() }
                val savedImg = java.io.File(mediaDir, "latest_image.jpg")
                val bytes = android.util.Base64.decode(mediaItem.base64Data, android.util.Base64.DEFAULT)
                savedImg.writeBytes(bytes)
            } catch (_: Exception) {}
        }
        ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking(promptForDisplay)
        val timeNow = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val userMsgId = UUID.randomUUID().toString()
        val userMsg = ChatMessage(
            id = userMsgId,
            isUser = true,
            text = promptForDisplay,
            timestamp = timeNow
        )
        messages.add(userMsg)

        val activeSession = currentSessionId
        coroutineScope.launch {
            try {
                conversationRepository.addMessage(
                    conversationId = activeSession,
                    isUser = true,
                    content = promptForDisplay
                )
                val activeConv = conversations.find { it.id == activeSession }
                val defaultTitles = setOf("OPERA Chat", "New conversation", "Neural Link Session", "Directive Session")
                if (activeConv == null || activeConv.title in defaultTitles || activeConv.title.isBlank()) {
                    val cleanTitle = promptForDisplay.trim().replace(Regex("\\s+"), " ")
                    val titleSnippet = if (cleanTitle.length > 42) cleanTitle.take(39) + "..." else cleanTitle
                    if (titleSnippet.isNotBlank()) {
                        conversationRepository.renameConversation(activeSession, titleSnippet)
                    }
                }
            } catch (_: Exception) {}
        }

        voiceState = JarvisVoiceState.PROCESSING
        ai.jarvis.app.floating.LiveCaptionManager.onProcessing()
        isThinking = true

        val assistantMsgId = UUID.randomUUID().toString()
        val assistantMsg = ChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        )
        messages.add(assistantMsg)

        coroutineScope.launch {
            var accumulatedText = ""
            val dbMessages = messages
                .filter { it.text.isNotBlank() && it.id != assistantMsgId && it.id != userMsgId }
                .map {
                    MessageEntity(
                        id = it.id,
                        conversationId = currentSessionId,
                        isUser = it.isUser,
                        content = it.text,
                        timestamp = System.currentTimeMillis()
                    )
                }

            val finalState = agentOrchestrator.processUserTurn(
                userInput = text,
                history = dbMessages,
                mediaItems = if (mediaItem != null) listOf(mediaItem) else null,
                isEditPanelMode = (currentScreen == JarvisScreen.EDIT_PANEL),
                onPartialResponse = { chunk ->
                    accumulatedText = chunk
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(text = accumulatedText)
                    }
                }
            )

            isThinking = false

            when (finalState) {
                is AgentTurnState.OpenSystemSettings -> {
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(text = finalState.responseText)
                    }
                    try {
                        conversationRepository.addMessage(
                            conversationId = currentSessionId,
                            isUser = false,
                            content = finalState.responseText
                        )
                    } catch (_: Exception) {}
                    ai.jarvis.app.voice.WakeWordDetectionService.speak(finalState.responseText)
                    // Open the hidden system settings screen immediately!
                    currentScreen = JarvisScreen.SETTINGS
                }
                is AgentTurnState.OpenEditPanel -> {
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(text = finalState.responseText)
                    }
                    currentScreen = JarvisScreen.EDIT_PANEL
                }
                is AgentTurnState.OpenMemoryBar -> {
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(text = finalState.responseText)
                    }
                    currentScreen = JarvisScreen.MEMORY_BAR
                }
                is AgentTurnState.Completed -> {
                    val isMediaPlayback = finalState.toolExecution?.toolName == "play_youtube_media" ||
                            (finalState.toolExecution?.output?.get("hasMediaPlayback") == true)
                    val displayText = if (finalState.responseText.isBlank() && isMediaPlayback) {
                        finalState.toolExecution?.summary?.ifBlank { "YouTube par play kar rahi hoon 🎵" }
                            ?: "YouTube par play kar rahi hoon 🎵"
                    } else {
                        finalState.responseText
                    }

                    if (!isMediaPlayback) {
                        ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking(displayText)
                    } else {
                        ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                    }
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(text = displayText)
                    }
                    try {
                        conversationRepository.addMessage(
                            conversationId = currentSessionId,
                            isUser = false,
                            content = displayText
                        )
                    } catch (_: Exception) {}

                    val pref = profileManager.getProfile().voiceResponsePreference
                    if (pref != "Text Only" && displayText.isNotBlank() && !isMediaPlayback) {
                        ai.jarvis.app.voice.WakeWordDetectionService.speak(displayText)
                    } else if (isMediaPlayback) {
                        ai.jarvis.app.voice.WakeWordDetectionService.stopTts()
                    }
                }
                is AgentTurnState.RequiresConfirmation -> {
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(
                            text = "Mujhe aapki permission chahiye: **${finalState.toolName}** run karne ke liye. Kripya niche se approve kijiye 🌸"
                        )
                    }
                }
                is AgentTurnState.RequiresPermission -> {
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(
                            text = "Is kaam ke liye phone permission ki zaroorat hai. Kripya niche se allow kar dijiye 🌸"
                        )
                    }
                }
                is AgentTurnState.Failed -> {
                    val idx = messages.indexOfFirst { it.id == assistantMsgId }
                    if (idx != -1) {
                        messages[idx] = assistantMsg.copy(text = "Mujhe maaf kijiye: ${finalState.error}")
                    }
                }
                else -> {}
            }

            voiceState = JarvisVoiceState.IDLE
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        MainActivity.pendingDirectiveListener = { dir ->
            sendUserMessage(dir)
        }
        val initialDir = (context as? android.app.Activity)?.intent?.getStringExtra("DIRECTIVE")
        if (!initialDir.isNullOrBlank()) {
            sendUserMessage(initialDir)
        }
    }

    // OPERA Background Wake Word & Voice Coordination
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val voiceSessionManager = ai.jarvis.app.voice.VoiceSessionManager(context)
        ai.jarvis.app.voice.VoiceActivationManager.initialize(context, voiceSessionManager)

        val hasAudioPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (hasAudioPerm) {
            try {
                ai.jarvis.app.voice.WakeWordDetectionService.start(context)
            } catch (_: Exception) {}
        }

        if (android.provider.Settings.canDrawOverlays(context)) {
            val prof = profileManager.getProfile()
            if (prof.transparentBoxEnabled) {
                try {
                    ai.jarvis.app.floating.FloatingAssistantService.start(context)
                } catch (_: Exception) {}
            }
        }

        // Interruption listener: halt TTS playback if an interruption event fires
        coroutineScope.launch {
            interruptionManager.interruptionEvents.collect {
                voiceManager.stopSpeaking()
                agentOrchestrator.resetState()
            }
        }
    }

    fun handleConfirmAction(toolName: String, arguments: Map<String, Any?>, auditLogId: String) {
        coroutineScope.launch {
            voiceState = JarvisVoiceState.PROCESSING
            val result = agentOrchestrator.executeConfirmedAction(toolName, arguments, auditLogId)
            val dynamicPrompt = """
            User approved execution of action: $toolName
            Outcome: ${if (result.success) "SUCCESS: " + result.summary else "FAILURE: " + (result.error ?: result.summary)}
            Acknowledge warmly and delightfully in 1 short spontaneous sentence in your sweet Opera personality. Do not use canned template sentences.
            """.trimIndent()
            val profile = profileManager.getProfile()
            val systemPrompt = ai.jarvis.app.ai.ChatTemplateManager.buildGeminiSystemPrompt(profile)
            val geminiClient = ai.jarvis.app.gemini.GeminiApiClient(context)
            val dynamicReply = geminiClient.generateText(dynamicPrompt, systemPrompt)
            val replyText = if (dynamicReply.isNotBlank()) dynamicReply else (if (result.success) result.summary else "Action error: ${result.error ?: result.summary}")

            val confirmMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text = replyText,
                timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            )
            messages.add(confirmMsg)
            try {
                conversationRepository.addMessage(
                    conversationId = currentSessionId,
                    isUser = false,
                    content = confirmMsg.text
                )
            } catch (_: Exception) {}
            ai.jarvis.app.voice.WakeWordDetectionService.speak(confirmMsg.text)
            voiceState = JarvisVoiceState.IDLE
        }
    }

    fun handleCancelAction(toolName: String, auditLogId: String) {
        agentOrchestrator.cancelPendingAction(toolName, auditLogId)
        val cancelMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = false,
            text = "Action **$toolName** cancel kar diya gaya hai.",
            timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        )
        messages.add(cancelMsg)
    }

    JarvisTheme(darkTheme = isDarkTheme) {
        val activeMiniApp by ai.jarvis.app.selfmod.MiniAppManager.getInstance(context).activeMiniApp.collectAsState()
        val rootBg = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
            liveUiConfig.bgColorHex,
            if (isDarkTheme) Color(0xFF212121) else Color(0xFFFFFFFF)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(rootBg)
        ) {
            Crossfade(
                targetState = currentScreen,
                label = "screenTransition"
            ) { screen ->
                when (screen) {
                    JarvisScreen.ONBOARDING -> OnboardingScreen(
                        profileManager = profileManager,
                        keyManager = keyManager,
                        onOnboardingComplete = {
                            currentScreen = if (profileManager.isIdentityConfigured()) {
                                JarvisScreen.CONVERSATION
                            } else {
                                JarvisScreen.IDENTITY_SETUP
                            }
                        }
                    )

                    JarvisScreen.IDENTITY_SETUP -> ai.jarvis.app.ui.screens.OperaIdentitySetupScreen(
                        profileManager = profileManager,
                        onComplete = {
                            currentScreen = JarvisScreen.CONVERSATION
                            val p = profileManager.getProfile()
                            val hello = "Hey ${p.userName}! 🌸 Sab set ho gaya hai, batao aaj kya scene hai?"
                            voiceManager.speak(hello)
                        }
                    )

                    JarvisScreen.CONVERSATION -> ConversationScreen(
                        messages = messages,
                        isThinking = isThinking,
                        userName = userProfile.userName,
                        activeModelName = keyManager.getSelectedModel(),
                        agentTurnState = agentTurnState,
                        voiceState = activeVoiceState,
                        cooldownSeconds = cooldownSeconds,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = { isDarkTheme = !isDarkTheme },
                        onSendMessage = { text ->
                            val mediaToSend = attachedMediaItem
                            attachedMediaItem = null
                            attachedMediaName = null
                            sendUserMessage(text, mediaToSend)
                        },
                        onStopGeneration = {
                            isThinking = false
                            voiceManager.stopSpeaking()
                            agentOrchestrator.resetState()
                        },
                        onClearChat = {
                            resetMessagesToWelcome()
                            coroutineScope.launch {
                                try {
                                    conversationRepository.clearConversation(currentSessionId)
                                } catch (_: Exception) {}
                            }
                        },
                        conversations = conversations,
                        activeConversationId = currentSessionId,
                        onSelectConversation = { convId ->
                            if (convId != currentSessionId) {
                                currentSessionId = convId
                            }
                        },
                        onNewChat = {
                            coroutineScope.launch {
                                try {
                                    val newConv = conversationRepository.createNewConversation("New conversation")
                                    currentSessionId = newConv.id
                                    resetMessagesToWelcome()
                                } catch (_: Exception) {}
                            }
                        },
                        onDeleteConversation = { convId ->
                            coroutineScope.launch {
                                try {
                                    conversationRepository.deleteConversation(convId)
                                    if (convId == currentSessionId) {
                                        val next = conversations.firstOrNull { it.id != convId }
                                        if (next != null) {
                                            currentSessionId = next.id
                                        } else {
                                            val fresh = conversationRepository.createNewConversation("New conversation")
                                            currentSessionId = fresh.id
                                            resetMessagesToWelcome()
                                        }
                                    }
                                } catch (_: Exception) {}
                            }
                        },
                        onOpenSettings = {
                            currentScreen = JarvisScreen.SETTINGS
                        },
                        onConfirmAction = { tool, args, logId -> handleConfirmAction(tool, args, logId) },
                        onCancelAction = { tool, logId -> handleCancelAction(tool, logId) },
                        onRequestPermission = { perms ->
                            if (perms.isNotEmpty()) {
                                runtimePermissionLauncher.launch(perms.toTypedArray())
                            } else {
                                currentScreen = JarvisScreen.PERMISSIONS
                            }
                        },
                        onMicClick = {
                            voiceManager.stopSpeaking()
                            ai.jarvis.app.voice.WakeWordDetectionService.stopSpeaking()
                            if (ai.jarvis.app.voice.WakeWordDetectionService.isMicListening.value) {
                                ai.jarvis.app.voice.WakeWordDetectionService.stopOneShotListening()
                            } else {
                                ai.jarvis.app.voice.WakeWordDetectionService.startOneShotListening(
                                    onResult = { spokenText ->
                                        sendUserMessage(spokenText)
                                    },
                                    onError = { err ->
                                        android.util.Log.d("MainActivity", "Mic input: $err")
                                    }
                                )
                            }
                        },
                        onSpeakMessage = { text -> ai.jarvis.app.voice.WakeWordDetectionService.speak(text) },
                        attachedMediaName = attachedMediaName,
                        onClearAttachment = {
                            attachedMediaItem = null
                            attachedMediaName = null
                        },
                        onCameraAction = {
                            try {
                                cameraLauncher.launch(null)
                            } catch (_: Exception) {}
                        },
                        onGalleryAction = {
                            try {
                                galleryLauncher.launch("image/*")
                            } catch (_: Exception) {}
                        },
                        onFolderAction = {
                            try {
                                fileLauncher.launch(arrayOf("*/*"))
                            } catch (_: Exception) {}
                        },
                        liveUiConfig = liveUiConfig
                    )

                JarvisScreen.SETTINGS -> SettingsScreen(
                    keyManager = keyManager,
                    profileManager = profileManager,
                    voiceManager = voiceManager,
                    onClose = { currentScreen = JarvisScreen.CONVERSATION },
                    onNavigateToPermissions = { currentScreen = JarvisScreen.PERMISSIONS },
                    onNavigateToPrivacy = { currentScreen = JarvisScreen.PRIVACY_CONTROLS },
                    onClearChatHistory = {
                        coroutineScope.launch {
                            try {
                                conversationRepository.clearAll()
                                val fresh = conversationRepository.createNewConversation("New conversation")
                                currentSessionId = fresh.id
                                resetMessagesToWelcome()
                            } catch (_: Exception) {}
                        }
                    }
                )

                JarvisScreen.PERMISSIONS -> PermissionCenterScreen(
                    permissionManager = permissionManager,
                    onPermissionSelected = { perm ->
                        inspectedPermission = perm
                        currentScreen = JarvisScreen.PERMISSION_DETAIL
                    },
                    onRequestBatchRuntimePermissions = { perms ->
                        runtimePermissionLauncher.launch(perms.toTypedArray())
                    },
                    onNavigateToPrivacy = {
                        currentScreen = JarvisScreen.PRIVACY_CONTROLS
                    }
                )

                JarvisScreen.PERMISSION_DETAIL -> {
                    inspectedPermission?.let { perm ->
                        PermissionDetailScreen(
                            permission = perm,
                            permissionManager = permissionManager,
                            onRequestRuntimePermission = { perms ->
                                runtimePermissionLauncher.launch(perms.toTypedArray())
                            },
                            onBack = { currentScreen = JarvisScreen.PERMISSIONS }
                        )
                    } ?: run {
                        currentScreen = JarvisScreen.PERMISSIONS
                    }
                }

                JarvisScreen.PRIVACY_CONTROLS -> PrivacyControlScreen(
                    onBack = { currentScreen = JarvisScreen.PERMISSIONS }
                )

                JarvisScreen.FLOATING_POSE_STUDIO -> ai.jarvis.app.ui.screens.FloatingPoseStudioScreen(
                    onNavigateBack = { currentScreen = JarvisScreen.CONVERSATION }
                )

                JarvisScreen.EDIT_PANEL -> ai.jarvis.app.ui.screens.EditPanelScreen(
                    messages = messages,
                    isThinking = isThinking,
                    voiceState = activeVoiceState,
                    attachedMediaName = attachedMediaItem?.displayName,
                    onSendMessage = { text ->
                        val mediaToSend = attachedMediaItem
                        attachedMediaItem = null
                        sendUserMessage(text, mediaToSend)
                    },
                    onMicClick = {
                        if (activeVoiceState == JarvisVoiceState.LISTENING) {
                            voiceManager.stopListening()
                        } else {
                            voiceManager.startListening(
                                onResult = { recognized -> sendUserMessage(recognized) },
                                onError = {}
                            )
                        }
                    },
                    onStopGenerating = { isThinking = false },
                    onAttachMedia = { fileLauncher.launch(arrayOf("*/*")) },
                    onNavigateBack = { currentScreen = JarvisScreen.CONVERSATION }
                )
                JarvisScreen.MEMORY_BAR -> ai.jarvis.app.ui.screens.MemoryBarScreen(
                    onNavigateBack = { currentScreen = JarvisScreen.CONVERSATION }
                )
            }
            activeMiniApp?.let { miniApp ->
                ai.jarvis.app.ui.components.MiniAppDialog(
                    miniApp = miniApp,
                    onDismiss = { ai.jarvis.app.selfmod.MiniAppManager.getInstance(context).closeMiniApp() },
                    onSendCommand = { cmd ->
                        ai.jarvis.app.selfmod.MiniAppManager.getInstance(context).closeMiniApp()
                        sendUserMessage(cmd)
                    }
                )
            }
        }
    }
}
}
