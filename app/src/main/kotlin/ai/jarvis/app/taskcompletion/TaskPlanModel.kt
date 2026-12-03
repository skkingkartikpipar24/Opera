package ai.jarvis.app.taskcompletion

enum class StepExecutionStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    SKIPPED
}

data class TaskPlanStep(
    val stepId: String,
    val description: String,
    val toolName: String,
    val arguments: Map<String, Any?>,
    val expectedOutcome: String,
    var status: StepExecutionStatus = StepExecutionStatus.PENDING,
    var verifiedResult: String? = null,
    var failureReason: String? = null
)

data class ExecutionPlan(
    val planId: String,
    val userObjective: String,
    val steps: MutableList<TaskPlanStep>,
    var currentStepIndex: Int = 0,
    var isCompleted: Boolean = false,
    var isCancelled: Boolean = false,
    var verifiedSummary: String? = null
) {
    val completedSteps: List<TaskPlanStep> get() = steps.filter { it.status == StepExecutionStatus.COMPLETED }
    val failedSteps: List<TaskPlanStep> get() = steps.filter { it.status == StepExecutionStatus.FAILED }
    val pendingSteps: List<TaskPlanStep> get() = steps.filter { it.status == StepExecutionStatus.PENDING }
}
