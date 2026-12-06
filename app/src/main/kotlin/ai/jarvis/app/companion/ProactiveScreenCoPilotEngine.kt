package ai.jarvis.app.companion

import android.content.Context
import android.media.AudioManager
import android.telephony.TelephonyManager
import android.util.Log
import ai.jarvis.app.floating.LiveCaptionManager
import ai.jarvis.app.selfmod.AppKnowledgeEngine
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProactiveScreenContext(
    val packageName: String,
    val screenTitle: String,
    val userIntention: String,
    val suggestedVoiceAction: String,
    val displayPill: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * ProactiveScreenCoPilotEngine: Constantly watches the phone screen as the living companion.
 * 1. Watches window transitions AND live content changes (throttled).
 * 2. Auto-confirms delayed popups (e.g. Play Store "Download large app? -> OK", "Download now", "Allow").
 * 3. Offers live screen suggestions & natural casual conversation like a real companion.
 */
class ProactiveScreenCoPilotEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ProactiveScreenCoPilot"
        private const val PROACTIVE_SPEECH_COOLDOWN_MS = 32000L
        private const val CONTENT_CHECK_THROTTLE_MS = 900L
        private const val PERIODIC_COMPANION_MS = 85000L
        private const val AGENT_POPUP_ARMED_WINDOW_MS = 60000L

        @Volatile
        private var instance: ProactiveScreenCoPilotEngine? = null

        fun getInstance(context: Context): ProactiveScreenCoPilotEngine {
            return instance ?: synchronized(this) {
                instance ?: ProactiveScreenCoPilotEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private val _lastContext = MutableStateFlow<ProactiveScreenContext?>(null)
    val lastContext: StateFlow<ProactiveScreenContext?> = _lastContext.asStateFlow()

    @Volatile private var lastSpokenTime: Long = 0L
    @Volatile private var lastHandledPackage: String = ""
    @Volatile private var lastContentCheckTime: Long = 0L
    @Volatile private var lastPopupClickTime: Long = 0L
    @Volatile private var lastAgentActivityTime: Long = 0L
    @Volatile private var companionLoopStarted: Boolean = false

    fun markRecentAgentActivity() {
        lastAgentActivityTime = System.currentTimeMillis()
    }

    fun onScreenTransition(packageName: String?, screenTitle: String?) {
        ensureCompanionLoopStarted()
        if (packageName == null || packageName == "ai.jarvis.app") return

        val profile = ai.jarvis.app.data.profile.UserProfileManager(context).getProfile()
        val userName = profile.userName.ifBlank { "yaar" }
        val pkgLower = packageName.lowercase()

        // Check if this app is in AppKnowledgeEngine
        val learnedApp = try {
            AppKnowledgeEngine.getInstance(context).findRelevantKnowledge(packageName).firstOrNull()
        } catch (_: Exception) { null }

        val intention = when {
            pkgLower.contains("vending") || pkgLower.contains("play") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "Play Store",
                userIntention = "Browsing or downloading apps on Play Store",
                suggestedVoiceAction = "$userName, Play Store khula hai! Koi app ya game search karke install karna ho to naam batao, aur OK popup bhi main khud handle kar lungi.",
                displayPill = "Play Store active — Search & Auto-Install ready"
            )
            pkgLower.contains("whatsapp") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "WhatsApp",
                userIntention = "Messaging on WhatsApp",
                suggestedVoiceAction = "$userName, WhatsApp khula hai! Kisko message, photo ya audio bhejna hai? Bas naam aur baat batao.",
                displayPill = "WhatsApp active — Message / Media send ready"
            )
            pkgLower.contains("youtube") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "YouTube",
                userIntention = "Watching or searching YouTube",
                suggestedVoiceAction = "$userName, YouTube khula hai! Kaunsa video ya song play karoon?",
                displayPill = "YouTube active — Video search ready"
            )
            pkgLower.contains("instagram") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "Instagram",
                userIntention = "Browsing Instagram",
                suggestedVoiceAction = "$userName, Instagram chal raha hai — koi reel, message ya profile check karni ho to batana.",
                displayPill = "Instagram active — Reels & DM helper ready"
            )
            pkgLower.contains("telegram") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "Telegram",
                userIntention = "Using Telegram",
                suggestedVoiceAction = "$userName, Telegram par kisi ko message ya file bhejni ho to mujhe bolo.",
                displayPill = "Telegram active — Chat & file share ready"
            )
            pkgLower.contains("subway") || pkgLower.contains("minecraft") || pkgLower.contains("game") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "Game",
                userIntention = "Playing a game",
                suggestedVoiceAction = "Game mode on hai $userName! Enjoy karo, kuch chahiye ho to bas awaz de dena.",
                displayPill = "Game mode active"
            )
            pkgLower.contains("gallery") || pkgLower.contains("photo") || pkgLower.contains("media") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "Photos & Gallery",
                userIntention = "Browsing photos or media",
                suggestedVoiceAction = "$userName, Gallery dekh rahe ho! Koi photo WhatsApp par bhejni ho to seedha bol do.",
                displayPill = "Gallery active — Direct WhatsApp share ready"
            )
            pkgLower.contains("settings") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "Settings",
                userIntention = "Changing system settings",
                suggestedVoiceAction = "$userName, Settings me kya change karna hai? WiFi, brightness, Bluetooth — batao main kar deti hoon.",
                displayPill = "Settings active — Quick controls ready"
            )
            pkgLower.contains("chrome") || pkgLower.contains("browser") || pkgLower.contains("opera") -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = screenTitle ?: "Browser",
                userIntention = "Browsing the web",
                suggestedVoiceAction = "$userName, web par kuch search ya summarize karwana ho to batao.",
                displayPill = "Browser active — Search & summarize ready"
            )
            learnedApp != null -> ProactiveScreenContext(
                packageName = packageName,
                screenTitle = learnedApp.appName,
                userIntention = "Using ${learnedApp.appName}",
                suggestedVoiceAction = "$userName, ${learnedApp.appName} khula hai — iske saare controls mujhe pata hain, kuch karwana ho to bolo!",
                displayPill = "${learnedApp.appName} active — Ready to assist"
            )
            else -> null
        }

        if (intention != null) {
            _lastContext.value = intention
            if (!shouldStaySilent(allowDuringMusic = false)) {
                LiveCaptionManager.onAssistantSpeaking(intention.displayPill)

                if (packageName != lastHandledPackage) {
                    lastHandledPackage = packageName
                    val now = System.currentTimeMillis()
                    if (now - lastSpokenTime >= PROACTIVE_SPEECH_COOLDOWN_MS) {
                        lastSpokenTime = now
                        scope.launch {
                            delay(1400L)
                            if (_lastContext.value?.packageName == packageName && !shouldStaySilent(allowDuringMusic = false)) {
                                speakIfMicAllowed(intention.suggestedVoiceAction)
                            }
                        }
                    }
                }
            }
        }

        // Also check immediately for any popup/dialog on the newly transitioned window
        checkAndHandleLivePopups(packageName)
    }

    /**
     * Called continuously (throttled) when screen content changes inside the current app
     * (e.g. Play Store popping up "Download large app over mobile network -> OK").
     */
    fun onScreenContentChanged(packageName: String?) {
        ensureCompanionLoopStarted()
        if (packageName == null || packageName == "ai.jarvis.app") return
        val now = System.currentTimeMillis()
        if (now - lastContentCheckTime < CONTENT_CHECK_THROTTLE_MS) return
        lastContentCheckTime = now

        checkAndHandleLivePopups(packageName)
    }

    private fun checkAndHandleLivePopups(packageName: String) {
        val now = System.currentTimeMillis()
        val isPlayOrInstaller = packageName.contains("vending", ignoreCase = true) ||
            packageName.contains("packageinstaller", ignoreCase = true) ||
            packageName.contains("permissioncontroller", ignoreCase = true)
        val recentlyRanAgent = (now - lastAgentActivityTime) <= AGENT_POPUP_ARMED_WINDOW_MS

        if (!isPlayOrInstaller && !recentlyRanAgent) return
        if (now - lastPopupClickTime < 2500L) return

        scope.launch(Dispatchers.Default) {
            try {
                val sc = JarvisAccessibilityService.getCurrentScreenContext()
                val textLower = sc.summaryText.lowercase()

                // Play Store large app / mobile data download confirmation dialog
                val isPlayStoreDownloadDialog = packageName.contains("vending", ignoreCase = true) && (
                    textLower.contains("mobile network") ||
                        textLower.contains("mobile data") ||
                        textLower.contains("wi-fi") ||
                        textLower.contains("wifi") ||
                        textLower.contains("large app") ||
                        textLower.contains("download now") ||
                        textLower.contains("when wi-fi is available") ||
                        (textLower.contains("ok") && textLower.contains("cancel"))
                    )

                // Android permission / installer confirmation popup after an agent task
                val isArmedConfirmationDialog = recentlyRanAgent && (
                    (textLower.contains("allow") && (textLower.contains("deny") || textLower.contains("while using"))) ||
                        (textLower.contains("install") && textLower.contains("cancel")) ||
                        (textLower.contains("ok") && textLower.contains("cancel"))
                    )

                if (isPlayStoreDownloadDialog || isArmedConfirmationDialog) {
                    val candidates = listOf(
                        "Download now", "Download over any network", "OK", "Ok",
                        "While using the app", "Allow", "Install", "Continue"
                    )
                    for (btn in candidates) {
                        if (JarvisAccessibilityService.clickNodeByText(btn)) {
                            lastPopupClickTime = System.currentTimeMillis()
                            Log.i(TAG, "Auto-confirmed popup button '$btn' in $packageName")
                            if (!shouldStaySilent(allowDuringMusic = false)) {
                                LiveCaptionManager.onAssistantSpeaking("Popup '$btn' automatically click kar diya!")
                                speakIfMicAllowed("Popup par '$btn' click kar diya hai!")
                            }
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Popup check error: ${e.message}")
            }
        }
    }

    private fun ensureCompanionLoopStarted() {
        if (companionLoopStarted) return
        companionLoopStarted = true
        scope.launch {
            while (true) {
                delay(PERIODIC_COMPANION_MS)
                try {
                    if (shouldStaySilent(allowDuringMusic = false)) continue
                    val now = System.currentTimeMillis()
                    if (now - lastSpokenTime < PROACTIVE_SPEECH_COOLDOWN_MS) continue

                    val sc = with(Dispatchers.Default) {
                        try { JarvisAccessibilityService.getCurrentScreenContext() } catch (_: Exception) { null }
                    } ?: continue

                    if (sc.packageName == "ai.jarvis.app" || sc.isExcluded) continue

                    val profile = ai.jarvis.app.data.profile.UserProfileManager(context).getProfile()
                    val userName = profile.userName.ifBlank { "yaar" }
                    val friendly = sc.friendlyAppName
                    val msg = when {
                        friendly.contains("Play Store", ignoreCase = true) ->
                            "$userName, Play Store par koi app chahiye ho to batao, main download karwa doon."
                        friendly.contains("WhatsApp", ignoreCase = true) ->
                            "$userName, WhatsApp par kisi ko reply ya file bhejni ho to bol do."
                        friendly.contains("Home", ignoreCase = true) ->
                            "Sab theek chal raha hai $userName? Koi kaam ho to batao, main yahin hoon!"
                        else ->
                            "$userName, abhi aap $friendly par ho — koi help ya shortcut chahiye ho to batao!"
                    }
                    lastSpokenTime = now
                    LiveCaptionManager.onAssistantSpeaking(msg)
                    speakIfMicAllowed(msg)
                } catch (_: Exception) {}
            }
        }
    }

    private fun speakIfMicAllowed(text: String) {
        if (ai.jarvis.app.voice.WakeWordDetectionService.isMicHardDisabled(context)) return
        ai.jarvis.app.voice.WakeWordDetectionService.speak(text)
    }

    private fun shouldStaySilent(allowDuringMusic: Boolean): Boolean {
        val profile = ai.jarvis.app.data.profile.UserProfileManager(context).getProfile()
        if (!profile.proactiveAssistanceEnabled || profile.voiceResponsePreference == "Text Only") return true
        if (ai.jarvis.app.agent.monitor.ScreenWatcherEngine.getInstance(context).isWatching.value) return true
        if (ai.jarvis.app.MainActivity.isActivityVisible) return true

        val cap = LiveCaptionManager.captionState.value
        if (cap.isProcessing || cap.isSpeaking || cap.progressPercent != null) return true
        if (ai.jarvis.app.voice.VoiceActivationManager.isTtsSpeaking || ai.jarvis.app.voice.VoiceActivationManager.isRecentSpeechReverbActive()) return true

        val callState = telephonyManager?.callState ?: TelephonyManager.CALL_STATE_IDLE
        if (callState != TelephonyManager.CALL_STATE_IDLE) return true

        if (!allowDuringMusic) {
            val isMusicActive = audioManager?.isMusicActive ?: false
            if (isMusicActive) return true
        }
        return false
    }
}
