package ai.jarvis.app.agent.autonomous

import ai.jarvis.app.accessibility.ScreenContext
import ai.jarvis.app.navigation.ActionVerificationEngine
import ai.jarvis.app.navigation.NavigationStep

class TaskResultVerifier(
    private val verificationEngine: ActionVerificationEngine = ActionVerificationEngine()
) {

    fun verifyStep(
        step: NavigationStep,
        before: ScreenContext,
        after: ScreenContext
    ): ActionVerificationEngine.VerificationResult {
        return verificationEngine.verifyStepOutcome(step, before, after)
    }
}
