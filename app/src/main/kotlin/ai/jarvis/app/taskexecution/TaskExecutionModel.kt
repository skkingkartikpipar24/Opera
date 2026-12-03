package ai.jarvis.app.taskexecution

enum class TaskExecutionMode {
    USER_ACTIVITY,
    JARVIS_EXECUTION,
    SHARED_ACTIVITY,
    WAITING_FOR_USER,
    PAUSED,
    COMPLETED,
    FAILED
}

enum class TaskVerificationStatus {
    SUCCESS_VERIFIED,
    PARTIALLY_COMPLETED,
    FAILED,
    BLOCKED_BY_PERMISSION,
    WAITING_FOR_CONFIRMATION,
    UNVERIFIED
}

data class TaskStep(
    val stepIndex: Int,
    val description: String,
    val targetAppPackage: String?,
    val expectedOutcome: String,
    var status: TaskVerificationStatus = TaskVerificationStatus.UNVERIFIED,
    var verifiedEvidence: String? = null,
    var failureReason: String? = null
)

data class UniversalTaskGoal(
    val taskId: String,
    val userObjective: String,
    val targetApp: String,
    val targetPackage: String?,
    val requiredPermissions: List<String> = emptyList(),
    val riskLevel: Int = 1,
    val steps: MutableList<TaskStep> = mutableListOf(),
    var currentStepIndex: Int = 0,
    var currentMode: TaskExecutionMode = TaskExecutionMode.JARVIS_EXECUTION,
    var finalStatus: TaskVerificationStatus = TaskVerificationStatus.UNVERIFIED,
    var finalSummary: String? = null
)
