package ai.jarvis.app.screen

import ai.jarvis.app.accessibility.AccessibleNode
import ai.jarvis.app.accessibility.AccessibilityActionExecutor
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import android.accessibilityservice.AccessibilityService
import android.util.Log

class ScreenUnderstandingEngine(
    val hierarchyAnalyzer: UIHierarchyAnalyzer = UIHierarchyAnalyzer(),
    val semanticResolver: SemanticElementResolver = SemanticElementResolver(hierarchyAnalyzer),
    val verificationEngine: ActionVerificationEngine = ActionVerificationEngine(hierarchyAnalyzer)
) {

    companion object {
        private const val TAG = "ScreenUnderstandingEng"
    }

    /**
     * Executes a verified semantic screen action with automatic error detection and recovery.
     * Enforces the Confidence Policy:
     * - HIGH: Proceed
     * - MEDIUM: Proceed with post-action verification
     * - LOW: Abort and report
     * - AMBIGUOUS: Abort and request clarification
     */
    suspend fun executeVerifiedClick(
        targetRole: String,
        targetKeyword: String?,
        expectedOutcome: String
    ): Pair<Boolean, String> {
        if (!JarvisAccessibilityService.isRunning.value) {
            return Pair(false, "Accessibility Service is not running.")
        }

        val actionExecutor = JarvisAccessibilityService.getActionExecutor()
        val screenContext = JarvisAccessibilityService.getCurrentScreenContext()
        val preNodes = screenContext.rawNodes
        val preObservation = hierarchyAnalyzer.analyzeScreen(preNodes, screenContext.packageName ?: "unknown")

        // 1. Resolve Target Element
        val target = semanticResolver.resolveElement(preNodes, targetRole, targetKeyword)
        if (target == null) {
            val failure = "Could not find element for '$targetKeyword' (Role: $targetRole)."
            ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logScreenEvent(
                "Element Resolution Failed",
                "Keyword: '$targetKeyword', Role: '$targetRole', PreNodes: ${preNodes.size}"
            )
            return Pair(false, failure)
        }

        ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logScreenEvent(
            "Element Resolved",
            "Label: '${target.label}', Role: ${target.role}, Conf: ${target.confidence}, Score: ${target.score}"
        )
        Log.i(TAG, "Resolved target: ${target.label} (Role: ${target.role}, Conf: ${target.confidence}, Score: ${target.score})")

        // 2. Evaluate Confidence Policy
        when (target.confidence) {
            ActionConfidence.AMBIGUOUS -> {
                val msg = "Ambiguous element: ${target.rationale}"
                ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logScreenEvent("Ambiguous Action Aborted", msg)
                return Pair(false, msg)
            }
            ActionConfidence.LOW -> {
                val msg = "Low confidence match: ${target.rationale}"
                ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logScreenEvent("Low Confidence Aborted", msg)
                return Pair(false, msg)
            }
            ActionConfidence.MEDIUM, ActionConfidence.HIGH -> {
                // Proceed with execution
            }
        }

        // 3. Act: Click the resolved node
        val clicked = actionExecutor.performClick(target.resolvedClickableNode)
        if (!clicked) {
            val msg = "Failed to dispatch click action to element '${target.label}'."
            ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logScreenEvent("Click Dispatch Failed", msg)
            return Pair(false, msg)
        }

        // Wait for UI to update
        kotlinx.coroutines.delay(800L)

        // 4. Observe resulting screen
        val postContext = JarvisAccessibilityService.getCurrentScreenContext()
        val postNodes = postContext.rawNodes

        // 5. Verify Transition
        val verification = verificationEngine.verifyTransition(
            preObservation = preObservation,
            postNodes = postNodes,
            postPackage = postContext.packageName ?: "unknown",
            expectedOutcome = expectedOutcome
        )

        ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logScreenEvent(
            "Transition Verified",
            "Success: ${verification.isSuccess}, ExpectedMet: ${verification.expectedMet}, Summary: ${verification.observationSummary}"
        )

        // 6. Handle Incorrect-Click Recovery
        if (verification.isWrongScreenDetected && verification.recoveryActionSuggested == "PRESS_BACK") {
            Log.w(TAG, "Wrong screen opened (${verification.observationSummary}). Recovering via GLOBAL_ACTION_BACK...")
            ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logScreenEvent(
                "Incorrect-Click Recovery Triggered",
                "Executing GLOBAL_ACTION_BACK to dismiss unexpected screen (${verification.observationSummary})"
            )
            actionExecutor.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            kotlinx.coroutines.delay(600L)

            // Re-observe and stop to avoid blind looping
            return Pair(false, "Wrong element was tapped. Safely recovered back to previous screen.")
        }

        return Pair(verification.isSuccess, verification.observationSummary)
    }
}
