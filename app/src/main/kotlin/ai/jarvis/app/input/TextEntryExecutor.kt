package ai.jarvis.app.input

import ai.jarvis.app.accessibility.AccessibilityActionExecutor
import ai.jarvis.app.accessibility.AccessibleNode
import android.view.accessibility.AccessibilityNodeInfo

class TextEntryExecutor(private val actionExecutor: AccessibilityActionExecutor) {

    fun enterText(node: AccessibleNode, text: String): Boolean {
        if ((!node.isEditable && !node.className.contains("EditText", ignoreCase = true)) || node.isPassword) return false
        // 1. Try setting/pasting text while the AccessibilityNodeInfo reference is still fresh (before keyboard layout shift)
        if (actionExecutor.performSetText(node, text)) return true
        // 2. Click & focus so Compose / third-party fields attach an active input connection, then re-query the fresh focused node
        val clicked = node.nodeRef?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        node.nodeRef?.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (!clicked && node.bounds.width() > 0 && node.bounds.height() > 0) {
            actionExecutor.clickCoordinates(node.bounds.centerX().toFloat(), node.bounds.centerY().toFloat())
        }
        Thread.sleep(280L)
        if (ai.jarvis.app.service.accessibility.JarvisAccessibilityService.typeTextIntoFocused(text)) return true
        // 3. Re-resolve the live EditText node after keyboard animation and set/paste text
        val refreshedContext = ai.jarvis.app.service.accessibility.JarvisAccessibilityService.getCurrentScreenContext()
        val freshField = ai.jarvis.app.service.accessibility.JarvisAccessibilityService.getNodeExplorer()
            .findEditableField(refreshedContext.rawNodes)
        if (freshField != null && actionExecutor.performSetText(freshField, text)) return true
        return false
    }

    fun clearText(node: AccessibleNode): Boolean {
        if (!node.isEditable || node.isPassword) return false
        return actionExecutor.performSetText(node, "")
    }

    fun appendText(node: AccessibleNode, additionalText: String): Boolean {
        if (!node.isEditable || node.isPassword) return false
        val current = node.text ?: ""
        val newText = if (current.isEmpty()) additionalText else "$current $additionalText"
        return actionExecutor.performSetText(node, newText)
    }
}
