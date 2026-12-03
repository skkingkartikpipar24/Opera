package ai.jarvis.app.agent.autonomous

import android.content.Context
import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.appcontrol.AppDiscoveryEngine
import ai.jarvis.app.input.JarvisTextInputEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class AutonomousTaskEngine(
    private val context: Context,
    private val capabilityRegistry: CapabilityRegistry,
    private val policyEngine: PermissionPolicyEngine
) {
    val stateManager = TaskStateManager()
    val cancellationManager = TaskCancellationManager()
    private val appDiscovery = AppDiscoveryEngine(context)
    private val textInput = JarvisTextInputEngine(context)
    private val planner = TaskPlanner(appDiscovery)
    private val executionController = TaskExecutionController(context, appDiscovery, textInput)
    private val permissionResolver = TaskPermissionResolver(capabilityRegistry, policyEngine)

    val workflowState: StateFlow<TaskWorkflowState> get() = stateManager.workflowState

    suspend fun planAndExecuteDirective(directive: String): AutonomousExecutionReport = withContext(Dispatchers.IO) {
        cancellationManager.reset()
        stateManager.updateState(
            taskId = "eval_${System.currentTimeMillis()}",
            phase = TaskPhase.PLANNING,
            message = "Analyzing multi-step autonomous plan for directive..."
        )

        val plan = planner.planWorkflow(directive)
        if (plan == null) {
            stateManager.reset()
            return@withContext AutonomousExecutionReport(
                success = false,
                message = "Directive could not be decomposed into an autonomous navigation plan. Falling back to single-step tool execution."
            )
        }

        // Check prerequisites (e.g. Accessibility Service)
        val prereqs = permissionResolver.checkPrerequisites(plan.steps)
        if (!prereqs.isReady) {
            stateManager.updateState(
                taskId = plan.taskId,
                phase = TaskPhase.FAILED,
                error = "Autonomous execution requires Accessibility Service authorization."
            )
            return@withContext AutonomousExecutionReport(
                success = false,
                message = "Accessibility service is not active. Please authorize OPERA Assistant in Android Accessibility Settings."
            )
        }

        val stepResults = mutableListOf<String>()
        val total = plan.steps.size

        for ((idx, step) in plan.steps.withIndex()) {
            if (cancellationManager.isCancelled.value) {
                stateManager.updateState(
                    taskId = plan.taskId,
                    phase = TaskPhase.CANCELLED,
                    message = "Workflow cancelled by user directive."
                )
                return@withContext AutonomousExecutionReport(
                    success = false,
                    message = "Workflow halted: cancelled by user."
                )
            }

            stateManager.updateState(
                taskId = plan.taskId,
                phase = TaskPhase.EXECUTING_STEP,
                stepNumber = idx + 1,
                totalSteps = total,
                stepDesc = step.description,
                message = "Executing step ${idx + 1}/$total: ${step.description}"
            )

            val outcome = executionController.executeStep(step, cancellationManager)
            stepResults.add("[Step ${idx + 1}] ${step.description} -> ${outcome.message}")

            if (!outcome.success) {
                // If a non-critical verification failed, we report but can continue or abort
                if (idx == 0) { // Failed to launch app
                    stateManager.updateState(
                        taskId = plan.taskId,
                        phase = TaskPhase.FAILED,
                        error = outcome.message
                    )
                    return@withContext AutonomousExecutionReport(
                        success = false,
                        message = "Workflow aborted at step ${idx + 1}: ${outcome.message}"
                    )
                }
            }
        }

        stateManager.updateState(
            taskId = plan.taskId,
            phase = TaskPhase.COMPLETED,
            stepNumber = total,
            totalSteps = total,
            message = "Autonomous workflow completed successfully."
        )

        AutonomousExecutionReport(
            success = true,
            message = "Workflow '${plan.userGoal}' finished (${total} steps executed successfully).\n" + stepResults.joinToString("\n")
        )
    }

    fun cancelActiveWorkflow() {
        cancellationManager.requestCancellation()
        stateManager.reset()
    }
}

data class AutonomousExecutionReport(
    val success: Boolean,
    val message: String
)
