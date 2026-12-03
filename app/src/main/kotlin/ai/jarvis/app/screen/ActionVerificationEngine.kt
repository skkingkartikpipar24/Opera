package ai.jarvis.app.screen

import ai.jarvis.app.accessibility.AccessibleNode
import android.util.Log

class ActionVerificationEngine(
    private val hierarchyAnalyzer: UIHierarchyAnalyzer = UIHierarchyAnalyzer()
) {

    companion object {
        private const val TAG = "ActionVerificationEngine"
    }

    /**
     * Verifies whether the clicked action resulted in the expected screen transition.
     * Detects incorrect clicks (e.g. profile picture popup dialog instead of opening chat).
     */
    fun verifyTransition(
        preObservation: ScreenObservation,
        postNodes: List<AccessibleNode>,
        postPackage: String,
        expectedOutcome: String
    ): TransitionVerificationResult {
        val postObservation = hierarchyAnalyzer.analyzeScreen(postNodes, postPackage)

        // 1. INCORRECT-CLICK DETECTION: Profile Photo Popup Dialog
        // When clicking a contact row, if a profile photo preview dialog opens, it was an incorrect avatar tap!
        if (expectedOutcome.contains("chat", ignoreCase = true) || expectedOutcome.contains("contact", ignoreCase = true)) {
            val isProfilePopup = postNodes.any {
                val desc = it.contentDescription?.lowercase() ?: ""
                desc.contains("profile photo") && it.bounds.width() > 500 && it.bounds.height() > 500
            }
            if (isProfilePopup || (postObservation.isDialogPresent && postObservation.dialogTitle?.contains("profile", ignoreCase = true) == true)) {
                Log.w(TAG, "INCORRECT-CLICK DETECTED: Profile photo dialog opened instead of chat! Initiating recovery.")
                return TransitionVerificationResult(
                    isSuccess = false,
                    expectedMet = false,
                    isWrongScreenDetected = true,
                    recoveryActionSuggested = "PRESS_BACK",
                    observationSummary = "Wrong screen: Profile photo preview dialog opened instead of conversation."
                )
            }

            // Verify if chat conversation screen opened (has message input field)
            if (postObservation.chatInputPresent) {
                return TransitionVerificationResult(
                    isSuccess = true,
                    expectedMet = true,
                    isWrongScreenDetected = false,
                    recoveryActionSuggested = null,
                    observationSummary = "Verified: Chat conversation screen successfully opened (message entry field active)."
                )
            }
        }

        // 2. SEARCH TRANSITION
        if (expectedOutcome.contains("search", ignoreCase = true)) {
            val hasSearchInput = postNodes.any { it.isEditable && it.isFocused }
            return TransitionVerificationResult(
                isSuccess = hasSearchInput,
                expectedMet = hasSearchInput,
                isWrongScreenDetected = false,
                recoveryActionSuggested = if (!hasSearchInput) "CLICK_SEARCH" else null,
                observationSummary = if (hasSearchInput) "Search field active and focused." else "Search field not focused."
            )
        }

        // 3. GENERAL TRANSITION
        val screenChanged = preObservation.screenTitle != postObservation.screenTitle ||
                preObservation.packageName != postObservation.packageName ||
                preObservation.totalNodes != postObservation.totalNodes

        return TransitionVerificationResult(
            isSuccess = screenChanged,
            expectedMet = screenChanged,
            isWrongScreenDetected = false,
            recoveryActionSuggested = null,
            observationSummary = "Screen transitioned from '${preObservation.screenTitle}' to '${postObservation.screenTitle}'."
        )
    }
}
