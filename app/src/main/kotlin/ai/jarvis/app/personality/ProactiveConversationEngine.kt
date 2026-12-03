package ai.jarvis.app.personality

import android.content.Context
import android.content.SharedPreferences
import android.telephony.TelephonyManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

enum class ProactiveMessageType {
    GAME_PROPOSAL,
    RIDDLE_CHALLENGE,
    PLAYFUL_BREAK,
    CURIOUS_DISCUSSION
}

data class ProactiveMessage(
    val id: String,
    val type: ProactiveMessageType,
    val text: String,
    val suggestedAction: String? = null
)

/**
 * ProactiveConversationEngine: Manages autonomous conversation initiation,
 * frequency limits, quiet-hour compliance, and silence request handling.
 */
class ProactiveConversationEngine(
    private val context: Context,
    private val personalityEngine: PersonalityEngine = PersonalityEngine(context)
) {

    companion object {
        private const val TAG = "ProactiveConvEngine"
        private const val PREFS_NAME = "jarvis_proactive_prefs"
        private const val KEY_ENABLED = "proactive_conversation_enabled"
        private const val KEY_COOLDOWN_MINUTES = "cooldown_minutes"
        private const val KEY_SILENCE_UNTIL = "silence_until_timestamp"
        private const val KEY_LAST_TRIGGER = "last_trigger_timestamp"

        val SILENCE_TRIGGER_PHRASES = listOf(
            "chup raho",
            "abhi chup raho",
            "disturb mat karo",
            "baad mein baat karna",
            "baad me baat",
            "quiet",
            "shant raho",
            "don't disturb",
            "do not disturb",
            "stop talking"
        )
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _proactiveEvents = MutableSharedFlow<ProactiveMessage>(extraBufferCapacity = 5)
    val proactiveEvents: SharedFlow<ProactiveMessage> = _proactiveEvents.asSharedFlow()

    private var monitorJob: Job? = null

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        Log.i(TAG, "Proactive conversation enabled: $enabled")
    }

    fun getCooldownMinutes(): Int = prefs.getInt(KEY_COOLDOWN_MINUTES, 30)

    fun setCooldownMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_COOLDOWN_MINUTES, minutes.coerceAtLeast(10)).apply()
    }

    /**
     * Checks if user message is an explicit command to remain silent.
     */
    fun checkAndApplySilenceCommand(userText: String): Boolean {
        val lower = userText.lowercase().trim()
        val isSilence = SILENCE_TRIGGER_PHRASES.any { lower.contains(it) }
        if (isSilence) {
            // Silence for 45 minutes
            val until = System.currentTimeMillis() + (45 * 60 * 1000L)
            prefs.edit().putLong(KEY_SILENCE_UNTIL, until).apply()
            Log.i(TAG, "User requested silence. Proactive conversation paused until: $until")
            return true
        }
        return false
    }

    fun isSilenced(): Boolean {
        val until = prefs.getLong(KEY_SILENCE_UNTIL, 0L)
        return System.currentTimeMillis() < until
    }

    fun canInitiateConversation(): Boolean {
        if (!isEnabled()) return false
        if (isSilenced()) return false

        // 1. Quiet hours check (10:00 PM to 07:00 AM)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour >= 22 || hour < 7) {
            return false
        }

        // 2. Active phone call check
        try {
            val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            if (telephony?.callState != TelephonyManager.CALL_STATE_IDLE) {
                return false
            }
        } catch (_: Exception) {}

        // 3. Cooldown check
        val lastTrigger = prefs.getLong(KEY_LAST_TRIGGER, 0L)
        val cooldownMs = getCooldownMinutes() * 60 * 1000L
        if (System.currentTimeMillis() - lastTrigger < cooldownMs) {
            return false
        }

        return true
    }

    /**
     * Starts background supervisor loop that periodically checks for appropriate moments
     * to propose an activity or start a friendly interaction.
     */
    fun startMonitoring(scope: CoroutineScope) {
        if (monitorJob?.isActive == true) return

        monitorJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(60_000L) // Check every 60 seconds

                if (canInitiateConversation()) {
                    triggerProactiveEngagement(this)
                }
            }
        }
        Log.i(TAG, "Proactive conversation supervisor started.")
    }

    fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
    }

    fun triggerProactiveEngagement(scope: CoroutineScope? = null) {
        prefs.edit().putLong(KEY_LAST_TRIGGER, System.currentTimeMillis()).apply()

        val jobScope = scope ?: CoroutineScope(Dispatchers.IO)
        jobScope.launch(Dispatchers.IO) {
            try {
                val hasMinecraft = try {
                    context.packageManager.getPackageInfo("com.mojang.minecraftpe", 0) != null
                } catch (_: Exception) { false }

                val dynamicPrompt = """
                Generate 1 short, witty, completely fresh and spontaneous proactive sentence for the user in your warm Opera AI personality (Hindi/Hinglish).
                Context: The user is currently relaxing on their phone. ${if (hasMinecraft) "Minecraft is installed on their phone! You can playfully suggest hopping onto Minecraft to build something cool, mine diamonds, or explore." else "You can suggest doing something fun or chatting."}
                DO NOT use canned phrases or repetitive greetings. Be completely original and charming! (1-2 sentences max).
                """.trimIndent()

                val profile = ai.jarvis.app.data.profile.UserProfileManager(context).getProfile()
                val systemPrompt = ai.jarvis.app.ai.ChatTemplateManager.buildGeminiSystemPrompt(profile)
                val geminiClient = ai.jarvis.app.gemini.GeminiApiClient(context)
                val dynamicText = geminiClient.generateText(dynamicPrompt, systemPrompt)

                val text = if (dynamicText.isNotBlank()) {
                    dynamicText
                } else {
                    "Sir, thoda free hain? Chalo kuch interesting karte hain 🌸"
                }

                val message = ProactiveMessage(
                    id = java.util.UUID.randomUUID().toString(),
                    type = ProactiveMessageType.GAME_PROPOSAL,
                    text = text,
                    suggestedAction = if (hasMinecraft) "LAUNCH_MINECRAFT" else "CASUAL_CHAT"
                )
                _proactiveEvents.tryEmit(message)
                Log.i(TAG, "Proactive message emitted dynamically: ${message.text}")
            } catch (e: Exception) {
                Log.e(TAG, "Error generating proactive message: ${e.message}", e)
            }
        }
    }
}
