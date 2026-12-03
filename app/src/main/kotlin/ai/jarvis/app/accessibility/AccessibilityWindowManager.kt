package ai.jarvis.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityWindowInfo

class AccessibilityWindowManager(private val serviceProvider: () -> AccessibilityService?) {

    data class WindowSummary(
        val id: Int,
        val title: String?,
        val type: Int,
        val isFocused: Boolean,
        val isActive: Boolean
    )

    fun getInteractiveWindows(): List<WindowSummary> {
        val service = serviceProvider() ?: return emptyList()
        return try {
            service.windows.map { win ->
                WindowSummary(
                    id = win.id,
                    title = win.title?.toString(),
                    type = win.type,
                    isFocused = win.isFocused,
                    isActive = win.isActive
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isAppWindowActive(): Boolean {
        val service = serviceProvider() ?: return false
        return try {
            service.windows.any { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive }
        } catch (_: Exception) {
            true
        }
    }
}
