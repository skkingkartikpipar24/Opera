package ai.jarvis.app.taskexecution.core

import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService

/**
 * ExecutionTruthEngine: Implements Section 10 of Core Rearchitecture.
 * Maintains strict distinction between:
 * - Intention
 * - Planned action
 * - Dispatched action
 * - Action actually performed
 * - Resulting screen observed
 * - Objective successfully verified
 *
 * Never declares a task finished merely because an action was dispatched or an application was launched.
 */
class ExecutionTruthEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ExecutionTruthEngine"

        @Volatile
        private var instance: ExecutionTruthEngine? = null

        fun getInstance(context: Context): ExecutionTruthEngine {
            return instance ?: synchronized(this) {
                instance ?: ExecutionTruthEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    /**
     * Verifies whether an action's expected evidence is visibly and semantically
     * present on the live Android screen.
     */
    fun verifyScreenOutcome(
        step: GoalActionStep,
        expectedEvidence: String
    ): Pair<Boolean, String> {
        val a11y = JarvisAccessibilityService.instance
        if (a11y == null) {
            Log.w(TAG, "Accessibility service disconnected. Cannot verify screen outcome.")
            return Pair(false, "Accessibility service is inactive; visual confirmation failed.")
        }

        val root = a11y.rootInActiveWindow
        if (root == null) {
            return Pair(false, "No active screen hierarchy available.")
        }

        val screenCtx = JarvisAccessibilityService.getCurrentScreenContext()
        val allNodes = collectAllNodes(root)

        // 1. Text or Content Verification (Does the screen show the expected text / results / confirmation?)
        val lowerExpected = expectedEvidence.lowercase()
        val matchingNode = allNodes.firstOrNull { node ->
            val text = node.text?.toString()?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            text.contains(lowerExpected) || desc.contains(lowerExpected)
        }

        if (matchingNode != null) {
            val foundText = matchingNode.text ?: matchingNode.contentDescription
            Log.i(TAG, "Screen confirmed matching evidence: '$foundText'")
            return Pair(true, "Screen verified: contains '$foundText'")
        }

        // 2. Input Field Content Verification
        if (step.type == ActionType.INPUT_PRESERVED_TEXT) {
            val editableNode = allNodes.firstOrNull { it.isEditable && !it.text.isNullOrBlank() }
            if (editableNode != null) {
                val entered = editableNode.text.toString()
                Log.i(TAG, "Verified text entered into input field: '${entered.take(30)}...'")
                return Pair(true, "Input verified: text field populated with content.")
            }
        }

        // 3. Navigation / Interface Verification
        if (step.type == ActionType.NAVIGATE_INTERFACE) {
            val target = step.targetServiceOrApp?.lowercase() ?: ""
            val currentPkg = screenCtx.packageName?.lowercase() ?: ""
            if (currentPkg.contains(target) || allNodes.any { it.text?.toString()?.contains(target, ignoreCase = true) == true }) {
                return Pair(true, "Interface verified: active window corresponds to '$target'.")
            }
        }

        // 4. Fallback check on ScreenContext summary
        if (screenCtx.summaryText.lowercase().contains(lowerExpected)) {
            return Pair(true, "Screen context verified matching expected outcome.")
        }

        return Pair(false, "Observed screen does not yet confirm '$expectedEvidence'. Current foreground: ${screenCtx.packageName}")
    }

    private fun collectAllNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        fun recurse(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 25 || list.size > 300) return
            list.add(node)
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                recurse(child, depth + 1)
            }
        }
        recurse(root, 0)
        return list
    }
}
