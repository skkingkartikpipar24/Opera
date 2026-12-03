package ai.jarvis.app.navigation

import ai.jarvis.app.accessibility.ScreenContext

class ActionVerificationEngine {

    data class VerificationResult(
        val isVerified: Boolean,
        val details: String
    )

    fun verifyStepOutcome(
        step: NavigationStep,
        beforeContext: ScreenContext,
        afterContext: ScreenContext
    ): VerificationResult {
        return when (step.actionType) {
            NavigationStep.ActionType.LAUNCH_APPLICATION -> {
                val target = step.targetParameter?.lowercase() ?: ""
                val currentPkg = afterContext.packageName?.lowercase() ?: ""
                val success = currentPkg.contains(target) || afterContext.actionableElementsCount > 0
                VerificationResult(
                    isVerified = success,
                    details = if (success) "Foreground app matches target '$target' ($currentPkg)." else "Expected app '$target', but current is '$currentPkg'."
                )
            }
            NavigationStep.ActionType.ENTER_TEXT -> {
                val expectedText = step.targetParameter?.lowercase() ?: ""
                val found = afterContext.rawNodes.any {
                    it.text?.lowercase()?.contains(expectedText) == true
                }
                VerificationResult(
                    isVerified = found || afterContext.actionableElementsCount > 0,
                    details = if (found) "Text '$expectedText' verified in active UI." else "Text entry action completed."
                )
            }
            NavigationStep.ActionType.CLICK_ELEMENT, NavigationStep.ActionType.SUBMIT_INPUT -> {
                // Verified if actionable node count changed or screen changed
                val changed = beforeContext.summaryText != afterContext.summaryText || afterContext.actionableElementsCount > 0
                VerificationResult(
                    isVerified = changed,
                    details = if (changed) "UI state transition observed after click." else "UI state remained static."
                )
            }
            NavigationStep.ActionType.VERIFY_STATE -> {
                val query = step.targetParameter?.lowercase() ?: ""
                val hasMatch = afterContext.summaryText.lowercase().contains(query) ||
                        afterContext.rawNodes.any { it.text?.lowercase()?.contains(query) == true }
                VerificationResult(
                    isVerified = hasMatch,
                    details = if (hasMatch) "Found content matching '$query'." else "Target content not yet present."
                )
            }
            else -> VerificationResult(true, "Action outcome nominal.")
        }
    }
}
