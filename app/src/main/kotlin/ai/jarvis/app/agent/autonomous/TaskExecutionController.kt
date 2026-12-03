package ai.jarvis.app.agent.autonomous

import android.content.Context
import ai.jarvis.app.accessibility.AccessibilityActionExecutor
import ai.jarvis.app.accessibility.AccessibleNode
import ai.jarvis.app.accessibility.AccessibilityStateRepository
import ai.jarvis.app.appcontrol.AppDiscoveryEngine
import ai.jarvis.app.input.JarvisTextInputEngine
import ai.jarvis.app.navigation.NavigationStep
import ai.jarvis.app.navigation.UIElementMatcher
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.delay

class TaskExecutionController(
    private val context: Context,
    private val appDiscovery: AppDiscoveryEngine,
    private val textInputEngine: JarvisTextInputEngine,
    private val matcher: UIElementMatcher = UIElementMatcher(),
    private val verifier: TaskResultVerifier = TaskResultVerifier()
) {

    private suspend fun pollForElement(
        targetRole: String,
        targetKeyword: String?,
        timeoutMs: Long = 4000L
    ): AccessibleNode? {
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            val ctx = JarvisAccessibilityService.getCurrentScreenContext()
            val el = matcher.matchElement(ctx.rawNodes, targetRole, targetKeyword)
            if (el != null) return el
            delay(250)
        }
        return null
    }

    suspend fun executeStep(
        step: NavigationStep,
        cancellationManager: TaskCancellationManager
    ): StepExecutionOutcome {
        if (cancellationManager.isCancelled.value) {
            return StepExecutionOutcome(false, "Step cancelled by user.")
        }
        if (AccessibilityStateRepository.isAutomationPaused.value) {
            return StepExecutionOutcome(false, "Automation paused by user.")
        }

        val beforeContext = JarvisAccessibilityService.getCurrentScreenContext()

        when (step.actionType) {
            NavigationStep.ActionType.LAUNCH_APPLICATION -> {
                val app = step.targetParameter ?: return StepExecutionOutcome(false, "Missing app parameter")
                val launched = appDiscovery.launchApp(app)
                if (!launched) return StepExecutionOutcome(false, "Failed to launch app '$app'.")
                delay(1500) // Allow UI transition
            }
            NavigationStep.ActionType.CLICK_ELEMENT -> {
                val element = pollForElement(step.targetRole, step.targetParameter, timeoutMs = 4000L)
                if (element != null) {
                    val clicked = JarvisAccessibilityService.getActionExecutor().performClick(element)
                    if (!clicked) return StepExecutionOutcome(false, "Failed to click matched element '${step.targetRole}'.")
                    delay(800)
                } else {
                    delay(500)
                }
            }
            NavigationStep.ActionType.ENTER_TEXT -> {
                val text = step.targetParameter ?: return StepExecutionOutcome(false, "Missing text to enter")
                val targetField = pollForElement("search_input", null, timeoutMs = 3000L)
                    ?: pollForElement("editable", null, timeoutMs = 1500L)

                val entered = if (targetField != null) {
                    textInputEngine.entryExecutor.enterText(targetField, text)
                } else {
                    textInputEngine.enterTextIntoActiveField(text)
                }
                delay(800)
            }
            NavigationStep.ActionType.SUBMIT_INPUT -> {
                textInputEngine.submitSearchOrForm()
                delay(1500)
            }
            NavigationStep.ActionType.VERIFY_STATE -> {
                delay(500)
            }
            NavigationStep.ActionType.GLOBAL_ACTION -> {
                val action = step.targetParameter ?: "BACK"
                JarvisAccessibilityService.performAction(action)
                delay(600)
            }
            else -> delay(400)
        }

        val afterContext = JarvisAccessibilityService.getCurrentScreenContext()
        val verification = verifier.verifyStep(step, beforeContext, afterContext)

        return StepExecutionOutcome(
            success = verification.isVerified,
            message = verification.details
        )
    }

    data class StepExecutionOutcome(val success: Boolean, val message: String)
}
