package ai.jarvis.app.diagnostics

enum class InteractionPriority(val level: Int) {
    EMERGENCY_STOP(1),
    DIRECT_USER_COMMAND(2),
    ACTIVE_CONVERSATION_RESPONSE(3),
    PENDING_TASK_CLARIFICATION(4),
    WAKE_WORD_MONITORING(5),
    BACKGROUND_AUDIO_OBSERVATION(6)
}

data class PriorityTask(
    val id: String,
    val priority: InteractionPriority,
    val description: String,
    val timestamp: Long = System.currentTimeMillis()
)

class PriorityAwareInteractionEngine {

    private val activeTasks = mutableListOf<PriorityTask>()

    @Synchronized
    fun canExecute(priority: InteractionPriority): Boolean {
        // If a higher priority task is active, lower priority tasks must yield or wait
        val highestActive = activeTasks.minByOrNull { it.priority.level }
        if (highestActive != null && highestActive.priority.level < priority.level) {
            // Cannot preempt higher priority
            return false
        }
        return true
    }

    @Synchronized
    fun registerTask(task: PriorityTask) {
        activeTasks.add(task)
    }

    @Synchronized
    fun completeTask(taskId: String) {
        activeTasks.removeAll { it.id == taskId }
    }
}
