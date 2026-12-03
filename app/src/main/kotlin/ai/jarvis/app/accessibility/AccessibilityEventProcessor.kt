package ai.jarvis.app.accessibility

import android.view.accessibility.AccessibilityEvent

class AccessibilityEventProcessor(
    private val onWindowChanged: (packageName: String?, className: String?) -> Unit,
    private val onContentChanged: (packageName: String?) -> Unit
) {
    private var lastEventTime = 0L
    private val DEBOUNCE_MS = 250L

    fun processEvent(event: AccessibilityEvent) {
        val now = System.currentTimeMillis()
        if (now - lastEventTime < DEBOUNCE_MS) return
        lastEventTime = now

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString()
                val cls = event.className?.toString()
                onWindowChanged(pkg, cls)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val pkg = event.packageName?.toString()
                onContentChanged(pkg)
            }
        }
    }
}
