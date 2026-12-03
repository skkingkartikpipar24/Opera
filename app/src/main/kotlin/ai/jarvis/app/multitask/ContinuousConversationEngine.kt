package ai.jarvis.app.multitask

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveWorkflowContext(
    val workflowId: String,
    val initialUserDirective: String,
    val tasks: List<ConcurrentTask>,
    var intermediateBanterTopic: String? = null,
    var userIntermediateResponse: String? = null,
    var areTasksCompleted: Boolean = false,
    var resultsAggregated: AggregatedTaskResults? = null,
    var resultsOfferedToUser: Boolean = false,
    var resultsDelivered: Boolean = false,
    val startedTimestamp: Long = System.currentTimeMillis()
)

/**
 * JARVIS Step 13 Continuous Conversation Engine & Task Conversation Bridge.
 *
 * Bridges active concurrent task execution with ongoing natural conversation:
 * - Allows natural banter while tasks are running in background.
 * - Does not block execution on conversation, and does not block conversation on execution.
 * - Manages intermediate questions, progress updates, and results delivery.
 */
class ContinuousConversationEngine(
    private val context: Context,
    val taskEngine: ConcurrentTaskEngine,
    val voiceApprovalEngine: VoiceApprovalEngine
) {

    companion object {
        private const val TAG = "ContinuousConvEngine"
    }

    private val _activeWorkflowFlow = MutableStateFlow<ActiveWorkflowContext?>(null)
    val activeWorkflowFlow: StateFlow<ActiveWorkflowContext?> = _activeWorkflowFlow.asStateFlow()

    fun startWorkflow(
        workflowId: String,
        directive: String,
        tasks: List<ConcurrentTask>,
        banterPrompt: String? = null
    ): ActiveWorkflowContext {
        val workflow = ActiveWorkflowContext(
            workflowId = workflowId,
            initialUserDirective = directive,
            tasks = tasks,
            intermediateBanterTopic = banterPrompt
        )
        _activeWorkflowFlow.value = workflow
        Log.i(TAG, "Started continuous workflow '${directive}' with ${tasks.size} concurrent tasks.")
        return workflow
    }

    fun onTasksFinished(results: AggregatedTaskResults) {
        val current = _activeWorkflowFlow.value ?: return
        current.areTasksCompleted = true
        current.resultsAggregated = results
        _activeWorkflowFlow.value = current
        Log.i(TAG, "Continuous workflow tasks completed. Aggregated ${results.completedTasks}/${results.totalTasks} tasks.")
    }

    fun markResultsOffered() {
        val current = _activeWorkflowFlow.value ?: return
        current.resultsOfferedToUser = true
        _activeWorkflowFlow.value = current
    }

    fun markResultsDelivered() {
        val current = _activeWorkflowFlow.value ?: return
        current.resultsDelivered = true
        _activeWorkflowFlow.value = null // Workflow successfully concluded
        Log.i(TAG, "Continuous workflow successfully concluded and cleared.")
    }

    fun getActiveWorkflow(): ActiveWorkflowContext? = _activeWorkflowFlow.value

    fun hasActiveWorkflow(): Boolean = _activeWorkflowFlow.value != null

    fun clearWorkflow() {
        _activeWorkflowFlow.value = null
    }
}
