package ai.jarvis.app.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

data class AccessibleNode(
    val text: String?,
    val contentDescription: String?,
    val className: String,
    val viewId: String?,
    val bounds: Rect,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isFocused: Boolean,
    val isPassword: Boolean,
    val isVisibleToUser: Boolean,
    val nodeRef: AccessibilityNodeInfo? = null
)

class AccessibilityNodeExplorer {

    companion object {
        private const val MAX_DEPTH = 100
        private const val MAX_ELEMENTS = 800

        // Security & Privacy Blacklist for sensitive fields
        private val SENSITIVE_KEYWORDS = listOf(
            "password", "passcode", "pin", "otp", "cvv", "security code",
            "credit card", "bank", "token", "auth"
        )
    }

    /**
     * Traverses the node hierarchy recursively and extracts a safe semantic representation.
     * Passwords and sensitive inputs are masked or excluded from data capture.
     */
    fun exploreHierarchy(root: AccessibilityNodeInfo?): List<AccessibleNode> {
        if (root == null) return emptyList()
        val results = mutableListOf<AccessibleNode>()
        traverseInternal(root, 0, results)
        return results
    }

    private fun traverseInternal(
        node: AccessibilityNodeInfo?,
        depth: Int,
        results: MutableList<AccessibleNode>
    ) {
        if (node == null || depth > MAX_DEPTH || results.size >= MAX_ELEMENTS) return

        val isPassword = node.isPassword || isNodeSensitive(node)
        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        // Capture strictly visible on-screen elements (ignore invisible stale/cached nodes)
        val isVisible = node.isVisibleToUser && bounds.width() > 0 && bounds.height() > 0
        val text = if (isPassword) "••••••" else node.text?.toString()
        val desc = if (isPassword) null else node.contentDescription?.toString()
        val viewId = node.viewIdResourceName
        val className = node.className?.toString() ?: ""

        val isClickable = node.isClickable
        val isEditable = node.isEditable
        val isScrollable = node.isScrollable
        val isFocused = node.isFocused
        val isLongClickable = node.isLongClickable

        val resolvedText = if (text.isNullOrBlank() && desc.isNullOrBlank() && (isClickable || isLongClickable)) {
            collectDescendantLabels(node, maxDepth = 3)
        } else {
            text
        }

        // Keep node reference if it possesses actionable interaction
        val isActionable = isClickable || isLongClickable || isEditable || isScrollable || !resolvedText.isNullOrBlank() || !desc.isNullOrBlank()

        if (isVisible && isActionable) {
            results.add(
                AccessibleNode(
                    text = resolvedText,
                    contentDescription = desc,
                    className = className,
                    viewId = viewId,
                    bounds = bounds,
                    isClickable = isClickable,
                    isEditable = isEditable,
                    isScrollable = isScrollable,
                    isFocused = isFocused,
                    isPassword = isPassword,
                    isVisibleToUser = isVisible,
                    nodeRef = node
                )
            )
        }

        for (i in 0 until node.childCount) {
            val child = try {
                node.getChild(i)
            } catch (_: Exception) {
                null
            }
            if (child != null) {
                traverseInternal(child, depth + 1, results)
            }
        }
    }

    private fun collectDescendantLabels(root: AccessibilityNodeInfo, maxDepth: Int): String? {
        val parts = mutableListOf<String>()
        fun walk(n: AccessibilityNodeInfo, d: Int) {
            if (d > maxDepth || parts.size >= 2) return
            if (!n.isPassword) {
                val t = n.text?.toString()?.trim()?.takeIf { it.isNotBlank() }
                    ?: n.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }
                if (t != null && !parts.contains(t)) {
                    parts.add(t.take(40))
                }
            }
            for (i in 0 until n.childCount) {
                val child = try { n.getChild(i) } catch (_: Exception) { null }
                if (child != null) walk(child, d + 1)
            }
        }
        walk(root, 0)
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun isNodeSensitive(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return true
        val textLower = (node.text?.toString() ?: "").lowercase()
        val descLower = (node.contentDescription?.toString() ?: "").lowercase()
        val idLower = (node.viewIdResourceName ?: "").lowercase()

        return SENSITIVE_KEYWORDS.any { kw ->
            textLower.contains(kw) || descLower.contains(kw) || idLower.contains(kw)
        }
    }

    /**
     * Finds nodes matching target text or description.
     */
    fun findByText(nodes: List<AccessibleNode>, query: String): List<AccessibleNode> {
        val q = query.lowercase().trim()
        return nodes.filter { node ->
            (node.text?.lowercase()?.contains(q) == true) ||
                    (node.contentDescription?.lowercase()?.contains(q) == true)
        }
    }

    /**
     * Finds clickable elements matching target label.
     */
    fun findClickableByText(nodes: List<AccessibleNode>, query: String): AccessibleNode? {
        val q = query.lowercase().trim()
        return nodes.firstOrNull { node ->
            node.isClickable && (
                    (node.text?.lowercase()?.contains(q) == true) ||
                            (node.contentDescription?.lowercase()?.contains(q) == true)
                    )
        } ?: nodes.firstOrNull { node ->
            (node.text?.lowercase()?.contains(q) == true) ||
                    (node.contentDescription?.lowercase()?.contains(q) == true)
        }
    }

    /**
     * Finds the primary editable text field on screen.
     */
    fun findEditableField(nodes: List<AccessibleNode>, query: String? = null): AccessibleNode? {
        val editables = nodes.filter { it.isEditable || it.className.contains("EditText", ignoreCase = true) }
        if (query.isNullOrBlank()) {
            return editables.firstOrNull { it.isFocused } ?: editables.firstOrNull()
        }
        val q = query.lowercase().trim()
        return editables.firstOrNull {
            (it.text?.lowercase()?.contains(q) == true) ||
                    (it.contentDescription?.lowercase()?.contains(q) == true) ||
                    (it.viewId?.lowercase()?.contains(q) == true)
        } ?: editables.firstOrNull()
    }
}
