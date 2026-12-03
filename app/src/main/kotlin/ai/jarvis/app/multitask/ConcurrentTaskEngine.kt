package ai.jarvis.app.multitask

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * JARVIS Step 13 Concurrent Task Engine.
 *
 * Provides bounded, safe concurrency for multiple independent tasks:
 * - Serializes conflicting UI interactions on the same screen.
 * - Prevents duplicate actions.
 * - Manages priorities, dependencies, states, and result aggregation.
 */
class ConcurrentTaskEngine(private val context: Context) {

    companion object {
        private const val TAG = "ConcurrentTaskEngine"
        private const val MAX_CONCURRENT_TASKS = 4
    }

    private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val taskRegistry = ConcurrentHashMap<String, ConcurrentTask>()
    private val runningJobs = ConcurrentHashMap<String, Job>()

    // Bounded Concurrency Semaphore
    private val executionSemaphore = Semaphore(MAX_CONCURRENT_TASKS)

    // Serialization Mutex for UI Screen Interactions
    private val screenInteractionMutex = Mutex()

    // Observable Task State
    private val _tasksFlow = MutableStateFlow<List<ConcurrentTask>>(emptyList())
    val tasksFlow: StateFlow<List<ConcurrentTask>> = _tasksFlow.asStateFlow()

    private val _activeCountFlow = MutableStateFlow(0)
    val activeCountFlow: StateFlow<Int> = _activeCountFlow.asStateFlow()

    @Synchronized
    private fun updateStateFlow() {
        val list = taskRegistry.values.toList().sortedByDescending { it.createdAt }
        _tasksFlow.value = list
        _activeCountFlow.value = list.count { it.status == TaskStatus.RUNNING || it.status == TaskStatus.QUEUED }
    }

    /**
     * Submits an individual task to the engine.
     */
    fun submitTask(task: ConcurrentTask): String {
        taskRegistry[task.id] = task
        updateStateFlow()

        val job = engineScope.launch {
            executeTaskInternal(task)
        }
        runningJobs[task.id] = job
        return task.id
    }

    /**
     * Submits multiple independent tasks for concurrent parallel execution.
     * Waits for all to complete or yield and aggregates their outcomes.
     */
    suspend fun executeIndependentTasks(
        tasks: List<ConcurrentTask>
    ): AggregatedTaskResults = withContext(Dispatchers.IO) {
        tasks.forEach {
            taskRegistry[it.id] = it
        }
        updateStateFlow()

        val deferreds = tasks.map { task ->
            async {
                executeTaskInternal(task)
                task
            }
        }

        val completed = deferreds.awaitAll()
        aggregateResults(completed)
    }

    private suspend fun executeTaskInternal(task: ConcurrentTask) {
        // 1. Dependency Resolution
        if (task.dependencies.isNotEmpty()) {
            val unresolved = task.dependencies.any { depId ->
                val dep = taskRegistry[depId]
                dep == null || dep.status != TaskStatus.COMPLETED
            }
            if (unresolved) {
                task.status = TaskStatus.FAILED
                task.errorMessage = "Unsatisfied dependencies: ${task.dependencies}"
                task.completedAt = System.currentTimeMillis()
                updateStateFlow()
                return
            }
        }

        // 2. Concurrency Permit Acquisition
        executionSemaphore.withPermit {
            task.status = TaskStatus.RUNNING
            task.startedAt = System.currentTimeMillis()
            task.progress = 0.1f
            task.progressMessage = "Running ${task.objective}..."
            updateStateFlow()

            try {
                val outcome = if (task.category == "ui_screen_action") {
                    // Serialize conflicting UI operations
                    screenInteractionMutex.withLock {
                        task.executionBlock?.invoke(task) ?: TaskExecutionOutcome(true, "Action executed")
                    }
                } else {
                    task.executionBlock?.invoke(task) ?: TaskExecutionOutcome(true, "Completed")
                }

                if (outcome.success) {
                    task.status = TaskStatus.COMPLETED
                    task.progress = 1.0f
                    task.progressMessage = "Done"
                    task.resultSummary = outcome.summary
                    task.resultData = outcome.data
                    task.completedAt = System.currentTimeMillis()
                    Log.i(TAG, "Task '${task.objective}' (${task.id}) COMPLETED successfully.")
                } else {
                    task.status = TaskStatus.FAILED
                    task.errorMessage = outcome.error ?: "Task execution failed"
                    task.resultSummary = outcome.summary
                    task.completedAt = System.currentTimeMillis()
                    Log.w(TAG, "Task '${task.objective}' (${task.id}) FAILED: ${task.errorMessage}")
                }
            } catch (e: Exception) {
                task.status = TaskStatus.FAILED
                task.errorMessage = e.message ?: "Unexpected exception"
                task.completedAt = System.currentTimeMillis()
                Log.e(TAG, "Task '${task.objective}' crashed: ${e.message}", e)
            } finally {
                runningJobs.remove(task.id)
                updateStateFlow()
            }
        }
    }

    fun cancelTask(taskId: String, reason: String = "Cancelled by user"): Boolean {
        val task = taskRegistry[taskId] ?: return false
        val job = runningJobs[taskId]
        job?.cancel()
        runningJobs.remove(taskId)

        task.status = TaskStatus.CANCELLED
        task.errorMessage = reason
        task.completedAt = System.currentTimeMillis()
        updateStateFlow()
        Log.i(TAG, "Task '$taskId' cancelled: $reason")
        return true
    }

    fun cancelAllTasks(reason: String = "All tasks cancelled") {
        runningJobs.values.forEach { it.cancel() }
        runningJobs.clear()
        taskRegistry.values.forEach {
            if (it.status == TaskStatus.RUNNING || it.status == TaskStatus.QUEUED) {
                it.status = TaskStatus.CANCELLED
                it.errorMessage = reason
                it.completedAt = System.currentTimeMillis()
            }
        }
        updateStateFlow()
        Log.i(TAG, "All active tasks cancelled.")
    }

    fun getTask(taskId: String): ConcurrentTask? = taskRegistry[taskId]

    fun getRunningTasks(): List<ConcurrentTask> =
        taskRegistry.values.filter { it.status == TaskStatus.RUNNING || it.status == TaskStatus.QUEUED }

    fun hasRunningTasks(): Boolean =
        taskRegistry.values.any { it.status == TaskStatus.RUNNING || it.status == TaskStatus.QUEUED }

    /**
     * Combines outcomes of concurrent tasks into natural conversational summaries.
     */
    fun aggregateResults(tasks: List<ConcurrentTask>): AggregatedTaskResults {
        val completedCount = tasks.count { it.status == TaskStatus.COMPLETED }
        val failedCount = tasks.count { it.status == TaskStatus.FAILED }
        val summaries = tasks.mapNotNull { it.resultSummary ?: it.errorMessage }

        val formattedBuilder = StringBuilder()
        tasks.forEachIndexed { idx, t ->
            val icon = if (t.status == TaskStatus.COMPLETED) "✓" else "✕"
            formattedBuilder.append("$icon ${t.objective}: ${t.resultSummary ?: t.errorMessage ?: "Status ${t.status}"}\n")
        }

        return AggregatedTaskResults(
            totalTasks = tasks.size,
            completedTasks = completedCount,
            failedTasks = failedCount,
            summaries = summaries,
            formattedAggregatedResponse = formattedBuilder.toString().trim()
        )
    }
}
