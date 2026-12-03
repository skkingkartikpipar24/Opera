package ai.jarvis.app.runtime

import android.content.Context
import android.content.SharedPreferences

class RuntimeRecoveryManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("jarvis_runtime_recovery", Context.MODE_PRIVATE)

    fun savePendingTask(taskId: String, taskJson: String) {
        prefs.edit().putString("pending_task_$taskId", taskJson).apply()
    }

    fun clearPendingTask(taskId: String) {
        prefs.edit().remove("pending_task_$taskId").apply()
    }

    fun getPendingTasks(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for ((key, value) in prefs.all) {
            if (key.startsWith("pending_task_") && value is String) {
                result[key.removePrefix("pending_task_")] = value
            }
        }
        return result
    }
}
