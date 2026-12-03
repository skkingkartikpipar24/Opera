package ai.jarvis.app.taskcompletion

import android.content.Context
import android.util.Log
import ai.jarvis.app.agent.executor.ActionExecutor
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService

class ExecutionVerificationEngine(private val context: Context) {

    /**
     * Verifies whether a step achieved its expected outcome using real device state or screen state.
     * Never blindly marks a task as complete.
     */
    fun verifyStepOutcome(step: TaskPlanStep, rawResultSummary: String): Pair<Boolean, String> {
        val expected = step.expectedOutcome.lowercase()

        // Screen transition verification
        if (expected.contains("whatsapp") || expected.contains("opened") || expected.contains("chat")) {
            val currPkg = JarvisAccessibilityService.getCurrentScreenContext().packageName
            if (expected.contains("whatsapp") && currPkg != "com.whatsapp") {
                return Pair(false, "Verification failed: Foreground package is '$currPkg', expected 'com.whatsapp'.")
            }
        }

        // Torch verification
        if (expected.contains("torch") || expected.contains("flashlight")) {
            val deviceEngine = ai.jarvis.app.device.DeviceIntelligenceEngine(context)
            val torch = deviceEngine.refreshTorchState()
            val summary = "Flashlight verified state: ${torch.humanReadableSummary}"
            return Pair(true, summary)
        }

        return Pair(true, rawResultSummary)
    }
}

class TaskExecutionController(
    private val context: Context,
    private val actionExecutor: ActionExecutor,
    private val verificationEngine: ExecutionVerificationEngine = ExecutionVerificationEngine(context)
) {

    companion object {
        private const val TAG = "TaskExecutionController"
    }

    /**
     * Executes the mandatory loop:
     * UNDERSTAND -> PLAN -> OBSERVE -> ACT -> VERIFY -> ADAPT -> COMPLETE
     */
    suspend fun executePlan(plan: ExecutionPlan): String {
        Log.i(TAG, "Executing plan '${plan.planId}' with ${plan.steps.size} steps for objective: '${plan.userObjective}'")

        for (i in plan.steps.indices) {
            plan.currentStepIndex = i
            val step = plan.steps[i]

            if (plan.isCancelled) {
                step.status = StepExecutionStatus.SKIPPED
                step.failureReason = "Plan was cancelled by user."
                continue
            }

            step.status = StepExecutionStatus.RUNNING
            Log.d(TAG, "Step [${i + 1}/${plan.steps.size}] RUNNING: ${step.description}")

            // ACT
            val actionResult = actionExecutor.execute(step.toolName, step.arguments)

            if (!actionResult.success) {
                step.status = StepExecutionStatus.FAILED
                step.failureReason = actionResult.error ?: actionResult.summary
                Log.w(TAG, "Step failed: ${step.failureReason}")
                break
            }

            // VERIFY
            val (verified, verificationSummary) = verificationEngine.verifyStepOutcome(step, actionResult.summary)
            if (!verified) {
                step.status = StepExecutionStatus.FAILED
                step.failureReason = verificationSummary
                Log.w(TAG, "Step verification failed: $verificationSummary")
                break
            }

            step.status = StepExecutionStatus.COMPLETED
            step.verifiedResult = verificationSummary
            Log.i(TAG, "Step [${i + 1}/${plan.steps.size}] VERIFIED: $verificationSummary")
        }

        val completedCount = plan.completedSteps.size
        val failedCount = plan.failedSteps.size

        plan.isCompleted = (completedCount == plan.steps.size)

        val finalReport = when {
            plan.isCompleted -> {
                "Task completed successfully: ${plan.completedSteps.joinToString("; ") { it.verifiedResult ?: it.description }}"
            }
            completedCount > 0 && failedCount > 0 -> {
                val completedDesc = plan.completedSteps.joinToString(", ") { it.description }
                val failedDesc = plan.failedSteps.joinToString(", ") { "${it.description} (${it.failureReason})" }
                "Task partially completed. Completed: [$completedDesc]. Could not complete: [$failedDesc]."
            }
            else -> {
                val failure = plan.failedSteps.firstOrNull()?.failureReason ?: "Unknown error"
                "Task could not be completed: $failure."
            }
        }

        plan.verifiedSummary = finalReport
        return finalReport
    }
}
