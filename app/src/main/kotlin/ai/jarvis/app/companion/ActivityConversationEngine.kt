package ai.jarvis.app.companion

import android.content.Context
import android.media.AudioManager
import android.telephony.TelephonyManager
import android.util.Log
import ai.jarvis.app.taskexecution.TaskExecutionMode
import ai.jarvis.app.taskexecution.UniversalTaskGoal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ActivityConversationEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ActivityConversationEng"
        private const val MIN_COOLDOWN_MS = 45000L // 45s between spontaneous companion remarks

        @Volatile
        private var instance: ActivityConversationEngine? = null

        fun getInstance(context: Context): ActivityConversationEngine {
            return instance ?: synchronized(this) {
                instance ?: ActivityConversationEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val companionEngine = CompanionScreenAwarenessEngine.getInstance(context)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private var lastRemarkTimestamp: Long = 0L

    private val _isConversing = MutableStateFlow(false)
    val isConversing: StateFlow<Boolean> = _isConversing.asStateFlow()

    /**
     * Checks if JARVIS should stay silent (call active, music/video playing, quiet mode).
     */
    fun shouldRemainSilent(): Boolean {
        if (!companionEngine.isCompanionModeEnabled.value) return true
        if (companionEngine.isQuietMode.value) return true

        // Check active call
        val callState = telephonyManager?.callState ?: TelephonyManager.CALL_STATE_IDLE
        if (callState != TelephonyManager.CALL_STATE_IDLE) {
            Log.d(TAG, "Suppressed companion speech: Call active")
            return true
        }

        // Check active media playback (music/video)
        val isMusicActive = audioManager?.isMusicActive ?: false
        if (isMusicActive && companionEngine.currentMode.value == TaskExecutionMode.USER_ACTIVITY) {
            Log.d(TAG, "Suppressed companion speech: Media is playing")
            return true
        }

        return false
    }

    /**
     * Determines if a spontaneous contextual remark can be made during user activity or when stuck.
     */
    fun canSpeakSpontaneously(): Boolean {
        if (shouldRemainSilent()) return false
        val now = System.currentTimeMillis()
        if (now - lastRemarkTimestamp < MIN_COOLDOWN_MS) return false
        return true
    }

    /**
     * Generates a natural remark or assistance prompt based on the current context.
     */
    fun generateContextualRemark(activeGoal: UniversalTaskGoal?): String? {
        if (!canSpeakSpontaneously()) return null

        lastRemarkTimestamp = System.currentTimeMillis()

        if (activeGoal != null && activeGoal.currentMode == TaskExecutionMode.JARVIS_EXECUTION) {
            val step = activeGoal.steps.getOrNull(activeGoal.currentStepIndex)
            return if (step != null) {
                "Main ${activeGoal.targetApp} me step process kar rahi hoon: ${step.description}."
            } else {
                "Main aapka kaam kar rahi hoon, aap continue kar sakte hain."
            }
        }

        if (companionEngine.isUserStuck()) {
            val pkg = companionEngine.getCurrentPackage() ?: "app"
            val simpleName = pkg.substringAfterLast('.')
            return "Kya aapko is screen par kisi specific option ko dhoondhne me madad chahiye?"
        }

        return null
    }

    /**
     * Called when the user starts speaking or explicitly interrupts JARVIS.
     */
    fun onUserInterrupt() {
        Log.i(TAG, "User interrupted companion speech.")
        _isConversing.value = false
    }
}
