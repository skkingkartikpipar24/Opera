package ai.jarvis.app.autonomy

import android.content.Context
import android.media.AudioManager
import android.util.Log
import ai.jarvis.app.awareness.ScreenContextManager
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.notification.NotificationContextManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.Calendar

data class ProactiveSuggestion(
    val id: String,
    val title: String,
    val text: String,
    val actionDirective: String,
    val timestamp: Long = System.currentTimeMillis()
)

class ContextContinuityManager {

    companion object {
        private const val TAG = "ContextContinuityMgr"
        val instance = ContextContinuityManager()
    }

    private var activeTaskGoal: String? = null
    private var taskMetadata = mutableMapOf<String, Any?>()

    fun setOngoingGoal(goal: String) {
        activeTaskGoal = goal
        taskMetadata.clear()
        Log.i(TAG, "Active goal set: '$goal'")
    }

    fun getOngoingGoal(): String? = activeTaskGoal

    fun updateMetadata(key: String, value: Any?) {
        taskMetadata[key] = value
    }

    fun getMetadata(key: String): Any? = taskMetadata[key]

    fun clearGoal() {
        activeTaskGoal = null
        taskMetadata.clear()
    }
}

class ProactiveSuggestionEngine(
    private val context: Context,
    private val profileManager: UserProfileManager = UserProfileManager(context),
    private val screenContextManager: ScreenContextManager = ScreenContextManager.instance,
    private val notifContextManager: NotificationContextManager = NotificationContextManager.instance
) {

    companion object {
        private const val TAG = "ProactiveSuggestionEng"
        @Volatile
        private var INSTANCE: ProactiveSuggestionEngine? = null

        fun getInstance(context: Context): ProactiveSuggestionEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ProactiveSuggestionEngine(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _suggestions = MutableSharedFlow<ProactiveSuggestion>(extraBufferCapacity = 5)
    val suggestions: SharedFlow<ProactiveSuggestion> = _suggestions.asSharedFlow()

    private var lastSuggestionTime = 0L

    fun evaluateOpportunities() {
        val now = System.currentTimeMillis()
        // Rate limit: at most one proactive suggestion every 90 seconds
        if (now - lastSuggestionTime < 90_000L) return

        // 1. Check quiet conditions: Calls, media playing, quiet hours
        if (isUserInCallOrMedia() || isQuietHoursActive()) {
            return
        }

        // 2. Check if user is typing a message or email (focused text field with > 20 characters)
        val screen = screenContextManager.getSnapshot()
        val focused = screen?.activeEditableField
        if (focused != null && focused.currentText.length > 20) {
            lastSuggestionTime = now
            val suggestion = ProactiveSuggestion(
                id = "sug_${now}",
                title = "Writing Assistance",
                text = "Draft improve karoon ya professional bana doon?",
                actionDirective = "Is draft ko thoda professional bana do."
            )
            _suggestions.tryEmit(suggestion)
            Log.d(TAG, "Emitted proactive writing suggestion.")
            return
        }

        // 3. Check if an unanswered incoming WhatsApp message exists
        val latestNotif = notifContextManager.getLatestMessage()
        if (latestNotif != null && (now - latestNotif.timestamp) < 60_000L) {
            lastSuggestionTime = now
            val suggestion = ProactiveSuggestion(
                id = "sug_${now}",
                title = "WhatsApp Reply",
                text = "${latestNotif.sender} ka message aaya hai. Kya reply draft karoon?",
                actionDirective = "Uska reply bana do."
            )
            _suggestions.tryEmit(suggestion)
            Log.d(TAG, "Emitted proactive WhatsApp suggestion.")
            return
        }
    }

    private fun isUserInCallOrMedia(): Boolean {
        val mode = audioManager.mode
        val isCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
        val isMusic = audioManager.isMusicActive
        return isCall || isMusic
    }

    private fun isQuietHoursActive(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        // Default quiet hours: 11 PM to 7 AM
        return hour >= 23 || hour < 7
    }
}
