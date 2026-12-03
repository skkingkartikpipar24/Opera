package ai.jarvis.app.agent.autonomous

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TaskPhase {
    IDLE,
    PLANNING,
    EXECUTING_STEP,
    AWAITING_UI,
    CONFIRMING_SENSITIVE,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class TaskWorkflowState(
    val taskId: String,
    val phase: TaskPhase,
    val currentStepNumber: Int,
    val totalSteps: Int,
    val currentStepDescription: String,
    val progressMessage: String,
    val error: String? = null
)

class TaskStateManager {

    private val _workflowState = MutableStateFlow(
        TaskWorkflowState(
            taskId = "",
            phase = TaskPhase.IDLE,
            currentStepNumber = 0,
            totalSteps = 0,
            currentStepDescription = "Standby",
            progressMessage = "No active workflow."
        )
    )
    val workflowState: StateFlow<TaskWorkflowState> = _workflowState.asStateFlow()

    fun updateState(
        taskId: String,
        phase: TaskPhase,
        stepNumber: Int = 0,
        totalSteps: Int = 0,
        stepDesc: String = "",
        message: String = "",
        error: String? = null
    ) {
        _workflowState.value = TaskWorkflowState(
            taskId = taskId,
            phase = phase,
            currentStepNumber = stepNumber,
            totalSteps = totalSteps,
            currentStepDescription = stepDesc,
            progressMessage = message,
            error = error
        )
    }

    fun reset() {
        _workflowState.value = TaskWorkflowState(
            taskId = "",
            phase = TaskPhase.IDLE,
            currentStepNumber = 0,
            totalSteps = 0,
            currentStepDescription = "Standby",
            progressMessage = "Workflow finished."
        )
    }
}
