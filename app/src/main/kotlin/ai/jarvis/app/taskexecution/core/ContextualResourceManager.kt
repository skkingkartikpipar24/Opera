package ai.jarvis.app.taskexecution.core

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * ContextualResourceManager: Maintains persistent references to user-selected resources,
 * generated outputs, active task state, user choices, and visible device constraints
 * across application transitions and lifecycle events.
 *
 * Implements Section 5 & 6 of Core Rearchitecture.
 */
data class TrackedMediaResource(
    val uri: Uri,
    val path: String? = null,
    val mimeType: String = "image/*",
    val displayName: String = "Selected Media",
    val timestamp: Long = System.currentTimeMillis()
)

data class TrackedContentResource(
    val contentId: String,
    val text: String,
    val sourceService: String,
    val promptContext: String,
    val isVerified: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

class ContextualResourceManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ContextualResourceMgr"
        private const val PREFS_NAME = "jarvis_contextual_decisions"

        @Volatile
        private var instance: ContextualResourceManager? = null

        fun getInstance(context: Context): ContextualResourceManager {
            return instance ?: synchronized(this) {
                instance ?: ContextualResourceManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // 1. Persistent Media Selection (e.g. Gallery -> destination app)
    private val _selectedMedia = MutableStateFlow<TrackedMediaResource?>(null)
    val selectedMedia: StateFlow<TrackedMediaResource?> = _selectedMedia.asStateFlow()

    // 2. Persistent Generated Content (e.g. ChatGPT -> Google Flow / Editor)
    private val _activeContent = MutableStateFlow<TrackedContentResource?>(null)
    val activeContent: StateFlow<TrackedContentResource?> = _activeContent.asStateFlow()

    // 3. Current Active Task Context & Goal
    private val _currentGoalObjective = MutableStateFlow<String?>(null)
    val currentGoalObjective: StateFlow<String?> = _currentGoalObjective.asStateFlow()

    private val _activeProjectName = MutableStateFlow<String?>(null)
    val activeProjectName: StateFlow<String?> = _activeProjectName.asStateFlow()

    // 4. In-memory and Persisted User Decisions (e.g., "google_flow" -> "browser")
    private val userDecisionCache = ConcurrentHashMap<String, String>()

    // 5. Observed Visible Balances (Only legitimate on-screen numbers, never guessed)
    private val observedCreditBalances = ConcurrentHashMap<String, String>()

    init {
        // Load saved decisions from SharedPreferences
        prefs.all.forEach { (key, value) ->
            if (value is String) {
                userDecisionCache[key] = value
            }
        }
    }

    /**
     * Preserves a selected media asset across app transitions.
     */
    fun setSelectedMedia(uri: Uri, path: String? = null, mimeType: String = "image/*", displayName: String = "Media") {
        Log.i(TAG, "Preserving selected media: $displayName ($uri)")
        _selectedMedia.value = TrackedMediaResource(uri, path, mimeType, displayName)
    }

    fun getSelectedMedia(): TrackedMediaResource? = _selectedMedia.value

    fun clearSelectedMedia() {
        _selectedMedia.value = null
    }

    /**
     * Preserves generated text content across app switches.
     */
    fun setActiveGeneratedContent(text: String, sourceService: String, promptContext: String, isVerified: Boolean = false) {
        val contentId = "CONTENT-${System.currentTimeMillis()}"
        Log.i(TAG, "Preserving generated content from $sourceService (${text.take(50)}...)")
        _activeContent.value = TrackedContentResource(contentId, text, sourceService, promptContext, isVerified)
    }

    fun getActiveGeneratedContent(): TrackedContentResource? = _activeContent.value

    fun updateContentVerification(isVerified: Boolean) {
        val current = _activeContent.value ?: return
        _activeContent.value = current.copy(isVerified = isVerified)
    }

    fun clearActiveContent() {
        _activeContent.value = null
    }

    /**
     * User Decision Management: Caches choices like using Chrome when an app is not installed,
     * so Opera does NOT ask the user repeatedly for the same service.
     */
    fun rememberUserDecision(serviceKey: String, decision: String) {
        val key = serviceKey.lowercase().trim()
        Log.i(TAG, "Remembering user decision for '$key' -> '$decision'")
        userDecisionCache[key] = decision
        prefs.edit().putString(key, decision).apply()
    }

    fun getUserDecision(serviceKey: String): String? {
        val key = serviceKey.lowercase().trim()
        return userDecisionCache[key]
    }

    /**
     * Dynamic Resource & Account Limitation Tracking (Section 5):
     * Records legitimate visible credit/capacity balances from accessibility node inspection.
     */
    fun recordObservedBalance(serviceKey: String, balanceText: String) {
        val key = serviceKey.lowercase().trim()
        Log.i(TAG, "Recorded observed balance for '$key': $balanceText")
        observedCreditBalances[key] = balanceText
    }

    fun getObservedBalance(serviceKey: String): String? {
        return observedCreditBalances[serviceKey.lowercase().trim()]
    }

    /**
     * Sets active goal context for cross-app continuity.
     */
    fun setActiveGoal(objective: String, projectName: String? = null) {
        _currentGoalObjective.value = objective
        _activeProjectName.value = projectName
    }

    fun clearTaskContext() {
        _currentGoalObjective.value = null
        _activeProjectName.value = null
        _selectedMedia.value = null
        _activeContent.value = null
    }
}
