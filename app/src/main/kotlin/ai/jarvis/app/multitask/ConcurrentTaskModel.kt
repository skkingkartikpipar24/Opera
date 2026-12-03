package ai.jarvis.app.multitask

import java.util.UUID

enum class TaskStatus {
    QUEUED,
    RUNNING,
    WAITING_FOR_USER,
    WAITING_FOR_PERMISSION,
    COMPLETED,
    FAILED,
    PAUSED,
    CANCELLED
}

enum class TaskPriority {
    EMERGENCY,
    USER_INTERRUPT,
    HIGH,
    NORMAL,
    BACKGROUND
}

enum class TaskRiskLevel {
    SAFE,
    MODERATE,
    REQUIRES_CONFIRMATION,
    SYSTEM_CRITICAL
}

data class ConcurrentTask(
    val id: String = UUID.randomUUID().toString(),
    val objective: String,
    val category: String = "general",
    val priority: TaskPriority = TaskPriority.NORMAL,
    val riskLevel: TaskRiskLevel = TaskRiskLevel.SAFE,
    val dependencies: Set<String> = emptySet(),
    val requiredPermissions: Set<String> = emptySet(),
    var status: TaskStatus = TaskStatus.QUEUED,
    var progress: Float = 0f,
    var progressMessage: String = "Queued",
    var resultSummary: String? = null,
    var resultData: Any? = null,
    var errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    var startedAt: Long = 0L,
    var completedAt: Long = 0L,
    val executionBlock: (suspend (task: ConcurrentTask) -> TaskExecutionOutcome)? = null
)

data class TaskExecutionOutcome(
    val success: Boolean,
    val summary: String,
    val data: Any? = null,
    val error: String? = null
)

data class AggregatedTaskResults(
    val totalTasks: Int,
    val completedTasks: Int,
    val failedTasks: Int,
    val summaries: List<String>,
    val formattedAggregatedResponse: String
)
