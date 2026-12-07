package ai.jarvis.app.input

import android.content.Context
import ai.jarvis.app.accessibility.AccessibilityActionExecutor
import ai.jarvis.app.accessibility.AccessibleNode
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService

class JarvisTextInputEngine(
    private val context: Context,
    private val actionExecutor: AccessibilityActionExecutor = JarvisAccessibilityService.getActionExecutor()
) {
    val keyboardState = KeyboardStateManager(context)
    val fieldInspector = TextFieldInspector()
    val entryExecutor = TextEntryExecutor(actionExecutor)
    val imeCompat = InputMethodCompatibility(context)

    fun enterTextIntoActiveField(text: String, query: String? = null): Boolean {
        val screenContext = JarvisAccessibilityService.getCurrentScreenContext()
        val targetField = JarvisAccessibilityService.getNodeExplorer().findEditableField(screenContext.rawNodes, query)
            ?: screenContext.rawNodes.firstOrNull { it.isEditable || it.className.contains("EditText", true) }
        android.util.Log.i("JarvisTextInput", "pkg=${screenContext.packageName} nodes=${screenContext.rawNodes.size} targetField=${targetField?.className}(editable=${targetField?.isEditable})")
        if (targetField == null) {
            return ai.jarvis.app.service.accessibility.JarvisAccessibilityService.typeTextIntoFocused(text)
        }

        val ok = entryExecutor.enterText(targetField, text)
        android.util.Log.i("JarvisTextInput", "entryExecutor.enterText -> $ok")
        if (!ok) {
            return ai.jarvis.app.service.accessibility.JarvisAccessibilityService.typeTextIntoFocused(text)
        }
        return ok
    }

    fun submitSearchOrForm(): Boolean {
        val screenContext = JarvisAccessibilityService.getCurrentScreenContext()
        val explorer = JarvisAccessibilityService.getNodeExplorer()

        // 1. Check explicit Send / Submit buttons first (ChatGPT, WhatsApp, messaging & AI apps)
        val sendById = screenContext.rawNodes.firstOrNull {
            it.isClickable && (it.viewId?.lowercase()?.contains("send") == true)
        }
        if (sendById != null && actionExecutor.performClick(sendById)) {
            return true
        }

        val submitLabels = listOf("send", "भेजें", "submit", "done", "go", "search", "enter", "find", "proceed")
        for (label in submitLabels) {
            val candidate = explorer.findClickableByText(screenContext.rawNodes, label)
            if (candidate != null) {
                return actionExecutor.performClick(candidate)
            }
        }

        // 2. Fallback: look for search suggestion list items (e.g. YouTube, Play Store)
        val suggestion = screenContext.rawNodes.firstOrNull {
            val id = it.viewId?.lowercase() ?: ""
            id.contains("suggestion") || id.contains("search_type_selector") || id.contains("query")
        }
        if (suggestion != null) {
            val clicked = actionExecutor.performClick(suggestion)
            if (clicked) return true
        }

        // 3. Coordinate fallback for soft keyboard Enter / Search key in bottom right
        return actionExecutor.clickCoordinates(920f, 2170f)
    }
}
