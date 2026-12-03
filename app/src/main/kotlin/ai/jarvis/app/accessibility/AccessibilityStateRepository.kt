package ai.jarvis.app.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AccessibilityStateRepository {

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _isAutomationPaused = MutableStateFlow(false)
    val isAutomationPaused: StateFlow<Boolean> = _isAutomationPaused.asStateFlow()

    private val _currentAppPackage = MutableStateFlow<String?>(null)
    val currentAppPackage: StateFlow<String?> = _currentAppPackage.asStateFlow()

    private val _currentActivityName = MutableStateFlow<String?>(null)
    val currentActivityName: StateFlow<String?> = _currentActivityName.asStateFlow()

    private val _lastScreenSummary = MutableStateFlow<String>("")
    val lastScreenSummary: StateFlow<String> = _lastScreenSummary.asStateFlow()

    // Apps excluded from automation by privacy policy (Banking, Wallet, Passwords)
    val excludedPackages = setOf(
        "com.google.android.apps.walletnfcrel",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.sbi.lotusintouch",
        "com.hdfcbank.payzapp",
        "com.icicibank.mobile",
        "com.axis.mobile",
        "com.android.settings.password"
    )

    fun setConnected(connected: Boolean) {
        _isServiceConnected.value = connected
    }

    fun setAutomationPaused(paused: Boolean) {
        _isAutomationPaused.value = paused
    }

    fun updateActiveWindow(packageName: String?, activityName: String?) {
        _currentAppPackage.value = packageName
        _currentActivityName.value = activityName
    }

    fun updateScreenSummary(summary: String) {
        _lastScreenSummary.value = summary
    }

    fun isCurrentAppExcluded(): Boolean {
        val current = _currentAppPackage.value ?: return false
        return excludedPackages.any { current.lowercase().contains(it.lowercase()) }
    }
}
