package ai.jarvis.app.awareness

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import ai.jarvis.app.accessibility.AccessibilityNodeExplorer
import ai.jarvis.app.accessibility.AccessibleNode

class ScreenAwarenessEngine(
    private val privacyFilter: ContextPrivacyFilter,
    private val appTracker: ForegroundAppTracker = ForegroundAppTracker(),
    private val contextManager: ScreenContextManager = ScreenContextManager.instance,
    private val explorer: AccessibilityNodeExplorer = AccessibilityNodeExplorer()
) {

    companion object {
        private const val TAG = "ScreenAwarenessEngine"
        private const val DEBOUNCE_DELAY_MS = 300L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingDebounceRunnable: Runnable? = null
    private var lastProcessTimestamp = 0L

    fun onAccessibilityEvent(event: AccessibilityEvent, rootNode: AccessibilityNodeInfo?) {
        if (privacyFilter.isAwarenessPaused()) return

        val eventType = event.eventType
        val packageName = event.packageName?.toString()
        val className = event.className?.toString()

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            appTracker.onAppForegroundChanged(packageName, className)
        }

        // Debounce frequent content changes to conserve battery and CPU
        pendingDebounceRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingDebounceRunnable = Runnable {
            processScreenHierarchy(packageName ?: appTracker.currentPackage, className ?: appTracker.currentActivity, rootNode)
        }
        mainHandler.postDelayed(pendingDebounceRunnable!!, DEBOUNCE_DELAY_MS)
    }

    private fun processScreenHierarchy(
        packageName: String?,
        activityName: String?,
        rootNode: AccessibilityNodeInfo?
    ) {
        val now = System.currentTimeMillis()
        if (now - lastProcessTimestamp < 200L) return
        lastProcessTimestamp = now

        if (packageName.isNullOrBlank() || rootNode == null) return

        // 1. Check application exclusions
        if (privacyFilter.isPackageExcluded(packageName)) {
            Log.d(TAG, "Package $packageName is excluded by privacy filter. Suppressing awareness.")
            contextManager.updateSnapshot(
                ScreenSnapshot(
                    packageName = packageName,
                    activityName = activityName,
                    summary = "[Privacy Protected Application]",
                    visibleTexts = emptyList(),
                    clickableButtons = emptyList(),
                    activeEditableField = null,
                    isExcluded = true
                )
            )
            return
        }

        // 2. Explore visible hierarchy safely
        val nodes = explorer.exploreHierarchy(rootNode)
        val visibleTexts = mutableListOf<String>()
        val clickableButtons = mutableListOf<String>()
        var activeEditable: EditableFieldSnapshot? = null

        for (node in nodes) {
            // Never capture password fields or sensitive data
            if (node.isPassword) continue

            val text = node.text?.trim() ?: ""
            val desc = node.contentDescription?.trim() ?: ""

            if (node.isEditable) {
                val bounds = Rect(node.bounds.left, node.bounds.top, node.bounds.right, node.bounds.bottom)
                activeEditable = EditableFieldSnapshot(
                    currentText = text,
                    viewId = node.viewId,
                    hint = desc.ifBlank { null },
                    bounds = bounds
                )
            }

            if (node.isClickable && (text.isNotBlank() || desc.isNotBlank())) {
                clickableButtons.add(if (text.isNotBlank()) text else desc)
            } else if (text.isNotBlank()) {
                visibleTexts.add(text)
            }
        }

        // Build concise semantic summary
        val sb = StringBuilder()
        sb.append("App: $packageName\n")
        if (activeEditable != null) {
            sb.append("Focused Input: '${activeEditable.currentText}'\n")
        }
        if (visibleTexts.isNotEmpty()) {
            sb.append("Visible Content: ").append(visibleTexts.take(8).joinToString(" | ") { it.take(60) }).append("\n")
        }

        val snapshot = ScreenSnapshot(
            packageName = packageName,
            activityName = activityName,
            summary = sb.toString().trim(),
            visibleTexts = visibleTexts,
            clickableButtons = clickableButtons,
            activeEditableField = activeEditable,
            isExcluded = false,
            timestamp = now
        )

        contextManager.updateSnapshot(snapshot)
    }
}
