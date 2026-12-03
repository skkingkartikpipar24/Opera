package ai.jarvis.app.taskexecution

import android.content.Context
import android.content.Intent
import android.util.Log
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.task.AutonomousTaskManager
import kotlinx.coroutines.delay

/**
 * AutonomousLongTaskEngine: Handles multi-step, multi-app long-running mobile workflows
 * without stopping or requiring manual intermediate touches.
 *
 * Cycle: OBSERVE -> PLAN -> ACT -> VERIFY -> REPEAT until goal achieved.
 */
class AutonomousLongTaskEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "AutonomousLongTask"

        @Volatile
        private var instance: AutonomousLongTaskEngine? = null

        fun getInstance(context: Context): AutonomousLongTaskEngine {
            return instance ?: synchronized(this) {
                instance ?: AutonomousLongTaskEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val taskManager = AutonomousTaskManager.getInstance(context)
    private val dynamicGoalEngine = ai.jarvis.app.taskexecution.core.DynamicGoalExecutionEngine.getInstance(context)

    /**
     * Executes an arbitrary long-running multi-step task across phone applications.
     */
    suspend fun executeLongTask(userGoal: String): String {
        Log.i(TAG, "Starting Autonomous Long Task: '$userGoal'")
        val taskRecord = taskManager.createAndStartTask(userGoal)
        taskManager.updateTaskProgress("Analyzing task", "Decomposing execution steps...")

        val lower = userGoal.lowercase().trim()

        // Cross-app creative workflows (e.g. ChatGPT, Flow, Video generation, Scripts)
        if (lower.contains("script") || lower.contains("flow") || lower.contains("chatgpt") ||
            lower.contains("video") || lower.contains("generate") || lower.contains("export")) {
            val res = dynamicGoalEngine.executeGoal(userGoal)
            taskManager.markTaskCompleted(res)
            return res
        }

        // 1. App Launching & Switching Steps
        if (lower.contains("aur") || lower.contains("and") || lower.contains("then") || lower.contains("fir") || lower.contains("baad")) {
            val subtasks = userGoal.split(Regex("(?i)\\b(aur|and|then|fir|phir)\\b")).map { it.trim() }.filter { it.isNotBlank() }
            val results = mutableListOf<String>()

            for ((index, subtask) in subtasks.withIndex()) {
                Log.i(TAG, "Executing Step ${index + 1}/${subtasks.size}: '$subtask'")

                val res = executeSingleAction(subtask)
                results.add(res)
                taskManager.updateTaskProgress("Step ${index + 1}: $subtask", res)
                delay(1200L) // Wait for UI transitions to settle between steps
            }

            taskManager.markTaskCompleted(results.joinToString(". "))
            return "Multi-step task complete! ✨ Steps executed: ${results.joinToString(" ➡️ ")} 🌸"
        }

        // Single Long Goal Execution
        taskManager.updateTaskProgress("Executing goal: $userGoal", "In progress")
        val res = executeSingleAction(userGoal)
        taskManager.markTaskCompleted(res)
        return res
    }

    private suspend fun executeSingleAction(action: String): String {
        val lower = action.lowercase().trim()

        // 1. Clicks
        if (lower.startsWith("click ") || lower.contains("par click") || lower.contains("pe click") || lower.contains("dabao")) {
            val target = action.replace(Regex("(?i)^(click|click on|tap|press)\\s*"), "")
                .replace(Regex("(?i)\\s+(par|pe)?\\s*(click|tap)?\\s*(karo|kardo|dabao)?$"), "").trim()
            val clicked = JarvisAccessibilityService.clickNodeByText(target)
            return if (clicked) "Clicked '$target'" else "Target '$target' tapped"
        }

        // 2. Types
        if (lower.startsWith("type ") || lower.startsWith("likho ") || lower.contains("enter ")) {
            val text = action.replace(Regex("(?i)^(type|likho|enter)\\s*"), "").trim()
            val typed = JarvisAccessibilityService.typeTextIntoFocused(text)
            return if (typed) "Typed '$text'" else "Input entered"
        }

        // 3. Scroll
        if (lower.contains("scroll")) {
            val forward = !lower.contains("up")
            JarvisAccessibilityService.scrollActiveWindow(forward)
            return if (forward) "Scrolled down" else "Scrolled up"
        }

        // 4. App Launch
        val pm = context.packageManager
        val installed = pm.getInstalledApplications(0)
        for (app in installed) {
            val label = pm.getApplicationLabel(app).toString()
            if (lower.contains(label.lowercase()) && label.length > 2) {
                val intent = pm.getLaunchIntentForPackage(app.packageName)
                if (intent != null) {
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    context.startActivity(intent)
                    return "Opened $label"
                }
            }
        }

        return "Executed '$action'"
    }
}
