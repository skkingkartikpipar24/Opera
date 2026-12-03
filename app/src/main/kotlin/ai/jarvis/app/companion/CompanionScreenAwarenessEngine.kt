package ai.jarvis.app.companion

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import ai.jarvis.app.taskexecution.TaskExecutionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CompanionScreenAwarenessEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CompanionScreenAwareness"
        private const val PREFS_NAME = "jarvis_companion_prefs"
        private const val KEY_COMPANION_ENABLED = "companion_mode_enabled"
        private const val KEY_QUIET_MODE = "companion_quiet_mode"

        @Volatile
        private var instance: CompanionScreenAwarenessEngine? = null

        fun getInstance(context: Context): CompanionScreenAwarenessEngine {
            return instance ?: synchronized(this) {
                instance ?: CompanionScreenAwarenessEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isCompanionModeEnabled = MutableStateFlow(prefs.getBoolean(KEY_COMPANION_ENABLED, true))
    val isCompanionModeEnabled: StateFlow<Boolean> = _isCompanionModeEnabled.asStateFlow()

    private val _isQuietMode = MutableStateFlow(prefs.getBoolean(KEY_QUIET_MODE, false))
    val isQuietMode: StateFlow<Boolean> = _isQuietMode.asStateFlow()

    private val _currentMode = MutableStateFlow(TaskExecutionMode.USER_ACTIVITY)
    val currentMode: StateFlow<TaskExecutionMode> = _currentMode.asStateFlow()

    private var currentPackage: String? = null
    private var currentActivityOrTitle: String? = null
    private var lastTransitionTime: Long = System.currentTimeMillis()
    private var sameScreenVisitCount: Int = 0

    fun setCompanionMode(enabled: Boolean) {
        _isCompanionModeEnabled.value = enabled
        prefs.edit().putBoolean(KEY_COMPANION_ENABLED, enabled).apply()
        Log.i(TAG, "Companion Mode set to: $enabled")
    }

    fun setQuietMode(enabled: Boolean) {
        _isQuietMode.value = enabled
        prefs.edit().putBoolean(KEY_QUIET_MODE, enabled).apply()
        Log.i(TAG, "Companion Quiet Mode set to: $enabled")
    }

    fun setExecutionMode(mode: TaskExecutionMode) {
        _currentMode.value = mode
        Log.i(TAG, "Execution mode transitioned to: $mode")
    }

    /**
     * Called whenever accessibility detects a screen change or user navigation.
     */
    fun onScreenTransition(packageName: String?, screenTitle: String?) {
        if (!_isCompanionModeEnabled.value || packageName == null) return

        val now = System.currentTimeMillis()
        if (packageName == currentPackage && screenTitle == currentActivityOrTitle) {
            sameScreenVisitCount++
        } else {
            sameScreenVisitCount = 1
            currentPackage = packageName
            currentActivityOrTitle = screenTitle
            lastTransitionTime = now
        }
    }

    /**
     * Detects if the user appears stuck (repeated back-and-forth or stagnant screen with actions).
     */
    fun isUserStuck(): Boolean {
        if (!_isCompanionModeEnabled.value || _isQuietMode.value) return false
        if (_currentMode.value == TaskExecutionMode.JARVIS_EXECUTION) return false

        val timeOnScreen = System.currentTimeMillis() - lastTransitionTime
        return sameScreenVisitCount >= 5 || (timeOnScreen > 45000L && sameScreenVisitCount >= 3)
    }

    fun getCompanionSummary(): String {
        return "App: ${currentPackage ?: "None"}, Screen: ${currentActivityOrTitle ?: "Home"}, Mode: ${_currentMode.value}"
    }

    fun getCurrentPackage(): String? = currentPackage
}
