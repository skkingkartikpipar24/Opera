package ai.jarvis.app.task

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Task Execution State for continuous autonomous multi-step operations.
 */
enum class TaskState {
    IDLE,
    PLANNING,
    EXECUTING,
    WAITING_FOR_USER,
    ADAPTING,
    PAUSED,
    COMPLETED,
    FAILED
}

/**
 * Single step within an autonomous execution plan.
 */
data class AutonomousTaskStep(
    val stepId: String = UUID.randomUUID().toString().take(6),
    val description: String,
    val targetPackage: String? = null,
    val expectedElement: String? = null,
    val actionType: String,
    var isCompleted: Boolean = false,
    var verificationResult: String? = null
)

/**
 * Comprehensive task model maintaining continuity across app lifecycles and background speech.
 */
data class AutonomousTaskRecord(
    val taskId: String,
    val userObjective: String,
    var state: TaskState = TaskState.PLANNING,
    val targetApp: String? = null,
    val targetPackage: String? = null,
    val steps: MutableList<AutonomousTaskStep> = mutableListOf(),
    var currentStepIndex: Int = 0,
    val completedActions: MutableList<String> = mutableListOf(),
    var lastObservedScreenSummary: String? = null,
    var failureReason: String? = null,
    var recoveryAttempts: Int = 0,
    val startTime: Long = System.currentTimeMillis(),
    var completionTime: Long = 0L
)

/**
 * AutonomousTaskManager: Central task orchestrator that manages task identity, execution states,
 * recovery from errors, and continuity during background chatter.
 * Fulfills Section 8 of Master Engineering Prompt.
 */
class AutonomousTaskManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "AutonomousTaskManager"

        @Volatile
        private var instance: AutonomousTaskManager? = null

        fun getInstance(context: Context): AutonomousTaskManager {
            return instance ?: synchronized(this) {
                instance ?: AutonomousTaskManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val _activeTask = MutableStateFlow<AutonomousTaskRecord?>(null)
    val activeTask: StateFlow<AutonomousTaskRecord?> = _activeTask.asStateFlow()

    private val taskHistory = mutableListOf<AutonomousTaskRecord>()
    private val lock = Any()

    fun createAndStartTask(userObjective: String, targetApp: String? = null, targetPkg: String? = null): AutonomousTaskRecord {
        val taskId = "TASK-${UUID.randomUUID().toString().take(8)}"
        val record = AutonomousTaskRecord(
            taskId = taskId,
            userObjective = userObjective,
            state = TaskState.PLANNING,
            targetApp = targetApp,
            targetPackage = targetPkg
        )
        synchronized(lock) {
            _activeTask.value = record
        }
        ai.jarvis.app.attention.CentralAttentionController.getInstance(context).notifyTaskStarted(userObjective)
        Log.i(TAG, "Initialized new autonomous task: $taskId for objective '$userObjective'")
        return record
    }

    fun updateTaskProgress(stepDescription: String, verifiedResult: String) {
        synchronized(lock) {
            val task = _activeTask.value ?: return
            task.completedActions.add(stepDescription)
            task.currentStepIndex++
            task.state = TaskState.EXECUTING
            Log.i(TAG, "[${task.taskId}] Step progress: '$stepDescription' -> Verified: $verifiedResult")
        }
    }

    fun markTaskCompleted(resultSummary: String) {
        synchronized(lock) {
            val task = _activeTask.value ?: return
            task.state = TaskState.COMPLETED
            task.completionTime = System.currentTimeMillis()
            taskHistory.add(task)
            _activeTask.value = null
            Log.i(TAG, "[${task.taskId}] Task marked COMPLETED: $resultSummary")
        }
        ai.jarvis.app.attention.CentralAttentionController.getInstance(context).notifyTaskFinished()
    }

    fun markTaskFailed(error: String) {
        synchronized(lock) {
            val task = _activeTask.value ?: return
            task.state = TaskState.FAILED
            task.failureReason = error
            task.completionTime = System.currentTimeMillis()
            taskHistory.add(task)
            _activeTask.value = null
            Log.e(TAG, "[${task.taskId}] Task FAILED: $error")
        }
        ai.jarvis.app.attention.CentralAttentionController.getInstance(context).notifyTaskFinished()
    }

    fun pauseActiveTask() {
        synchronized(lock) {
            val task = _activeTask.value ?: return
            task.state = TaskState.PAUSED
            Log.w(TAG, "[${task.taskId}] Task PAUSED by user.")
        }
    }

    fun isTaskActive(): Boolean {
        val task = _activeTask.value
        return task != null && (task.state == TaskState.EXECUTING || task.state == TaskState.PLANNING || task.state == TaskState.ADAPTING)
    }

    fun getActiveTask(): AutonomousTaskRecord? = _activeTask.value
}
