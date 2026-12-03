package ai.jarvis.app.awareness

import android.util.Log

data class AppTransition(
    val packageName: String,
    val activityName: String?,
    val timestamp: Long
)

class ForegroundAppTracker {

    companion object {
        private const val TAG = "ForegroundAppTracker"
        private const val MAX_HISTORY = 10
    }

    private val switchHistory = mutableListOf<AppTransition>()
    var currentPackage: String? = null
        private set
    var currentActivity: String? = null
        private set
    var lastSwitchedTimestamp: Long = 0L
        private set

    @Synchronized
    fun onAppForegroundChanged(packageName: String?, activityName: String?) {
        if (packageName.isNullOrBlank() || packageName == currentPackage) {
            currentActivity = activityName
            return
        }

        currentPackage = packageName
        currentActivity = activityName
        lastSwitchedTimestamp = System.currentTimeMillis()

        switchHistory.add(AppTransition(packageName, activityName, lastSwitchedTimestamp))
        if (switchHistory.size > MAX_HISTORY) {
            switchHistory.removeAt(0)
        }
        Log.d(TAG, "Foreground app switched to: $packageName ($activityName)")
    }

    @Synchronized
    fun getPreviousApp(): AppTransition? {
        return if (switchHistory.size >= 2) {
            switchHistory[switchHistory.size - 2]
        } else null
    }

    @Synchronized
    fun getRecentTransitions(): List<AppTransition> = switchHistory.toList()
}
