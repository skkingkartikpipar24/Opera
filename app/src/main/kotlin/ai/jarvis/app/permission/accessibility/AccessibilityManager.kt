package ai.jarvis.app.permission.accessibility

import android.content.Context
import ai.jarvis.app.permission.checker.PermissionChecker
import ai.jarvis.app.permission.special.SpecialAccessManager
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.flow.StateFlow

class AccessibilityManager(private val context: Context) {

    val isServiceConnected: StateFlow<Boolean> = JarvisAccessibilityService.isRunning

    fun isAccessibilityEnabled(): Boolean {
        return PermissionChecker.isAccessibilityServiceEnabled(context)
    }

    fun openAccessibilitySettings() {
        SpecialAccessManager.openAccessibilitySettings(context)
    }

    companion object {
        const val PURPOSE_EXPLANATION =
            "OPERA Assistant utilizes the Android Accessibility API strictly for user-authorized on-screen understanding, contextual voice actions, and assistive navigation."

        const val DATA_ACCESS_POLICY =
            "No keystrokes, passwords, banking data, or screen content are recorded, stored, or transmitted off-device. Actions only execute in response to explicit commands."
    }
}
