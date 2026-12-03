package ai.jarvis.app.runtime

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BackgroundTaskScheduler(private val scope: CoroutineScope) {

    private val scheduledJobs = mutableMapOf<String, Job>()

    fun scheduleTask(taskId: String, delayMs: Long, block: suspend () -> Unit) {
        cancelTask(taskId)
        val job = scope.launch(Dispatchers.Default) {
            delay(delayMs)
            block()
        }
        scheduledJobs[taskId] = job
    }

    fun cancelTask(taskId: String) {
        scheduledJobs.remove(taskId)?.cancel()
    }

    fun cancelAll() {
        scheduledJobs.values.forEach { it.cancel() }
        scheduledJobs.clear()
    }
}
