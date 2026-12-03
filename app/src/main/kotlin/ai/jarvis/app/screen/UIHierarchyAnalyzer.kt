package ai.jarvis.app.screen

import ai.jarvis.app.accessibility.AccessibleNode
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

class UIHierarchyAnalyzer {

    /**
     * Determines whether a node is an avatar / profile picture that should NOT be clicked
     * when the user is trying to open a chat or select a contact.
     */
    fun isProfileAvatar(node: AccessibleNode): Boolean {
        val desc = node.contentDescription?.lowercase() ?: ""
        val id = node.viewId?.lowercase() ?: ""
        val cls = node.className.lowercase()

        // Explicit profile photo indicators
        if (desc.contains("profile photo") || desc.contains("profile picture") ||
            desc.contains("photo of") || desc.contains("avatar") ||
            id.contains("contact_photo") || id.contains("avatar") ||
            id.contains("profile_photo")
        ) {
            return true
        }

        // Small square ImageViews on the left side of contact rows
        if ((cls.contains("imageview") || cls.contains("image")) && node.bounds.width() in 50..220 && node.bounds.height() in 50..220) {
            if (node.bounds.left < 300) {
                // Typical avatar position in contact list
                return true
            }
        }
        return false
    }

    /**
     * Finds the surrounding clickable row container for a contact name or conversation item.
     * Prevents clicking isolated tiny text or avatar sub-elements.
     */
    fun findClickableRowContainer(node: AccessibleNode): AccessibleNode {
        // If the node itself is already a clickable container (not an image view), return it
        val cls = node.className.lowercase()
        if (node.isClickable && !cls.contains("imageview") && node.bounds.width() > 300) {
            return node
        }

        var rawParent = node.nodeRef?.parent
        while (rawParent != null) {
            val bounds = Rect()
            rawParent.getBoundsInScreen(bounds)
            val parentClickable = rawParent.isClickable
            val parentClass = rawParent.className?.toString()?.lowercase() ?: ""

            // Typical chat list row containers: RelativeLayout, LinearLayout, ViewGroup, FrameLayout
            if (parentClickable && bounds.width() > 300 && bounds.height() > 80) {
                return AccessibleNode(
                    text = rawParent.text?.toString(),
                    contentDescription = rawParent.contentDescription?.toString(),
                    className = rawParent.className?.toString() ?: "",
                    viewId = rawParent.viewIdResourceName,
                    bounds = bounds,
                    isClickable = true,
                    isEditable = rawParent.isEditable,
                    isScrollable = rawParent.isScrollable,
                    isFocused = rawParent.isFocused,
                    isPassword = rawParent.isPassword,
                    isVisibleToUser = rawParent.isVisibleToUser,
                    nodeRef = rawParent
                )
            }
            rawParent = rawParent.parent
        }
        return node
    }

    /**
     * Inspects screen hierarchy to produce an overall observation summary.
     */
    fun analyzeScreen(nodes: List<AccessibleNode>, currentPackage: String): ScreenObservation {
        var isDialog = false
        var dialogTitle: String? = null
        var isKeyboard = false
        var hasChatInput = false
        var screenTitle = ""

        for (node in nodes) {
            val desc = node.contentDescription?.lowercase() ?: ""
            val id = node.viewId?.lowercase() ?: ""
            val text = node.text?.toString() ?: ""

            // Dialog / popup detection
            if (desc.contains("dialog") || id.contains("alerttitle") || id.contains("dialog_title") ||
                desc.contains("profile photo") && node.bounds.width() > 500
            ) {
                isDialog = true
                dialogTitle = if (text.isNotBlank()) text else desc
            }

            // Keyboard detection
            if (node.className.contains("InputMethod") || (node.bounds.top > 1200 && id.contains("keyboard"))) {
                isKeyboard = true
            }

            // Chat input detection (WhatsApp 'Type a message' or search box)
            if (node.isEditable && (desc.contains("message") || desc.contains("type a message") || id.contains("entry") || id.contains("input"))) {
                hasChatInput = true
            }

            // Header title
            if (screenTitle.isBlank() && node.bounds.top in 50..300 && node.bounds.left in 100..600 && text.isNotBlank() && !node.isClickable) {
                screenTitle = text
            }
        }

        return ScreenObservation(
            packageName = currentPackage,
            screenTitle = if (screenTitle.isNotBlank()) screenTitle else currentPackage,
            totalNodes = nodes.size,
            isDialogPresent = isDialog,
            dialogTitle = dialogTitle,
            isKeyboardVisible = isKeyboard,
            chatInputPresent = hasChatInput
        )
    }
}
