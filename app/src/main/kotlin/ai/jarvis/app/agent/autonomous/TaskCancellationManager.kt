package ai.jarvis.app.agent.autonomous

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TaskCancellationManager {

    private val _isCancelled = MutableStateFlow(false)
    val isCancelled: StateFlow<Boolean> = _isCancelled.asStateFlow()

    fun requestCancellation() {
        _isCancelled.value = true
    }

    fun reset() {
        _isCancelled.value = false
    }
}
