package ai.jarvis.app.companion

import android.content.Context
import android.media.AudioManager
import android.telephony.TelephonyManager
import android.util.Log
import ai.jarvis.app.floating.LiveCaptionManager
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
 * ProactiveScreenCoPilotEngine: Constantly watches the phone screen as the living soul of the phone.
 * Spontaneously speaks to the user and offers proactive assistance without requiring the user to ask first.
 */
class ProactiveScreenCoPilotEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ProactiveScreenCoPilot"
        private const val PROACTIVE_SPEECH_COOLDOWN_MS = 35000L // 35s between voice interventions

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

    private var lastSpokenTime: Long = 0L
    private var lastHandledPackage: String = ""

    /**
     * Called on window transitions and content changes by JarvisAccessibilityService.
     */
    fun onScreenTransition(packageName: String?, screenTitle: String?) {
        if (packageName == null || packageName == "ai.jarvis.app") return

        val pkgLower = packageName.lowercase()
        val titleLower = (screenTitle ?: "").lowercase()

        val intention = when {
            pkgLower.contains("whatsapp") -> {
                ProactiveScreenContext(
                    packageName = packageName,
                    screenTitle = screenTitle ?: "WhatsApp",
                    userIntention = "Messaging someone on WhatsApp",
                    suggestedVoiceAction = "Boss, WhatsApp khola hai! Kisko message likhoon ya bhejna hai? Bol dijiye main send kar deti hoon! 🌸",
                    displayPill = "💬 WhatsApp active - Boliye kisse baat karni hai?"
                )
            }
            pkgLower.contains("youtube") -> {
                ProactiveScreenContext(
                    packageName = packageName,
                    screenTitle = screenTitle ?: "YouTube",
                    userIntention = "Watching or searching videos on YouTube",
                    suggestedVoiceAction = "Boss, YouTube khula hai! Kaunsa gaana ya video search karke play karoon? 🌸",
                    displayPill = "▶️ YouTube active - Video search ready!"
                )
            }
            pkgLower.contains("subway") || pkgLower.contains("minecraft") || pkgLower.contains("game") -> {
                ProactiveScreenContext(
                    packageName = packageName,
                    screenTitle = screenTitle ?: "Game",
                    userIntention = "Playing a game",
                    suggestedVoiceAction = "Game on hai Boss! Jump, slide ya mining ke liye bas mujhe voice command dein! 🎮✨",
                    displayPill = "🎮 Game mode active - Voice controls ready!"
                )
            }
            pkgLower.contains("gallery") || pkgLower.contains("photo") || pkgLower.contains("media") -> {
                ProactiveScreenContext(
                    packageName = packageName,
                    screenTitle = screenTitle ?: "Photos & Gallery",
                    userIntention = "Browsing photos or media",
                    suggestedVoiceAction = "Boss, Gallery me photos dekh rahe hain! Koi specific photo ya video dhoondhni hai to mujhe boliye, main turant nikal leti hoon! 📸",
                    displayPill = "📸 Gallery active - Photos search ready!"
                )
            }
            pkgLower.contains("video") || pkgLower.contains("editor") || pkgLower.contains("capcut") -> {
                ProactiveScreenContext(
                    packageName = packageName,
                    screenTitle = screenTitle ?: "Video Editor",
                    userIntention = "Editing video",
                    suggestedVoiceAction = "Boss, video editing shuru karein? Cut, trim ya music add karna ho to main kar deti hoon! 🎬✨",
                    displayPill = "🎬 Video Editor active - Timeline cut/split ready!"
                )
            }
            pkgLower.contains("settings") -> {
                ProactiveScreenContext(
                    packageName = packageName,
                    screenTitle = screenTitle ?: "Settings",
                    userIntention = "Changing system settings",
                    suggestedVoiceAction = "Settings me hain Boss! Brightness, sound ya WiFi me kuch change karna hai to main turant set kar deti hoon! ⚙️",
                    displayPill = "⚙️ Settings active - Boliye kya change karoon?"
                )
            }
            pkgLower.contains("chrome") || pkgLower.contains("browser") -> {
                ProactiveScreenContext(
                    packageName = packageName,
                    screenTitle = screenTitle ?: "Browser",
                    userIntention = "Browsing the web",
                    suggestedVoiceAction = "Boss, web par kya dhoondhna hai? Bol dijiye main search karke summarize kar deti hoon! 🌐",
                    displayPill = "🌐 Browser active - Web search ready!"
                )
            }
            else -> null
        }

        if (intention != null) {
            _lastContext.value = intention
            if (shouldStaySilent()) return

            LiveCaptionManager.onAssistantSpeaking(intention.displayPill)

            if (packageName != lastHandledPackage) {
                lastHandledPackage = packageName
                val now = System.currentTimeMillis()
                if (now - lastSpokenTime >= PROACTIVE_SPEECH_COOLDOWN_MS) {
                    lastSpokenTime = now
                    scope.launch {
                        delay(1500L) // Wait for screen & active agent tasks to settle before speaking
                        if (_lastContext.value?.packageName == packageName && !shouldStaySilent()) {
                            Log.i(TAG, "Proactively speaking companion thought: '${intention.suggestedVoiceAction}'")
                            ai.jarvis.app.voice.WakeWordDetectionService.speak(intention.suggestedVoiceAction)
                        }
                    }
                }
            }
        }
    }

    private fun shouldStaySilent(): Boolean {
        val profile = ai.jarvis.app.data.profile.UserProfileManager(context).getProfile()
        if (!profile.proactiveAssistanceEnabled || profile.voiceResponsePreference == "Text Only") return true
        if (ai.jarvis.app.agent.monitor.ScreenWatcherEngine.getInstance(context).isWatching.value) return true
        if (ai.jarvis.app.MainActivity.isActivityVisible) return true

        val cap = LiveCaptionManager.captionState.value
        if (cap.isProcessing || cap.isSpeaking || cap.progressPercent != null) return true
        if (ai.jarvis.app.voice.VoiceActivationManager.isTtsSpeaking || ai.jarvis.app.voice.VoiceActivationManager.isRecentSpeechReverbActive()) return true

        // Do not interrupt phone calls
        val callState = telephonyManager?.callState ?: TelephonyManager.CALL_STATE_IDLE
        if (callState != TelephonyManager.CALL_STATE_IDLE) return true

        // Do not interrupt if user is actively watching video or listening to music
        val isMusicActive = audioManager?.isMusicActive ?: false
        if (isMusicActive) return true

        return false
    }
}
