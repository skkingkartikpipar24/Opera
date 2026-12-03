package ai.jarvis.app.navigation

data class UIActionSequence(
    val sequenceId: String,
    val title: String,
    val steps: List<NavigationStep>,
    var currentStepIndex: Int = 0,
    var isCancelled: Boolean = false
) {
    fun getCurrentStep(): NavigationStep? = steps.getOrNull(currentStepIndex)

    fun advance(): Boolean {
        if (currentStepIndex < steps.size - 1) {
            currentStepIndex++
            return true
        }
        return false
    }

    fun isCompleted(): Boolean = currentStepIndex >= steps.size
}
