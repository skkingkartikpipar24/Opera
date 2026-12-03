package ai.jarvis.app.taskcompletion

import android.content.Context
import android.util.Log

class GoalUnderstandingEngine(private val context: Context) {

    /**
     * Extracts clear user objective and intent from conversational instruction.
     */
    fun analyzeGoal(userInput: String): String {
        val trimmed = userInput.trim()
        return when {
            trimmed.contains("whatsapp", ignoreCase = true) && trimmed.contains("message", ignoreCase = true) ->
                "Send WhatsApp Message to requested contact"
            trimmed.contains("call", ignoreCase = true) ->
                "Initiate telephone call to requested contact or number"
            trimmed.contains("torch", ignoreCase = true) || trimmed.contains("flashlight", ignoreCase = true) ->
                "Toggle flashlight state"
            trimmed.contains("weather", ignoreCase = true) ->
                "Retrieve current weather and forecast"
            trimmed.contains("notification", ignoreCase = true) ->
                "Scan and report phone notifications"
            else -> trimmed
        }
    }
}

class TaskPlanningEngine(private val context: Context) {

    /**
     * Builds a structured execution plan for multi-step goals.
     */
    fun buildPlan(goal: String, rawInput: String): ExecutionPlan {
        val steps = mutableListOf<TaskPlanStep>()
        val planId = "plan_${System.currentTimeMillis()}"

        // Special workflow: WhatsApp conversation
        if (rawInput.contains("whatsapp", ignoreCase = true)) {
            val contactName = extractTargetName(rawInput) ?: "Requested Contact"
            steps.add(
                TaskPlanStep(
                    stepId = "step_open_whatsapp",
                    description = "Launch WhatsApp application",
                    toolName = "open_application",
                    arguments = mapOf("package_name" to "com.whatsapp", "app_name" to "WhatsApp"),
                    expectedOutcome = "WhatsApp application visible in foreground"
                )
            )
            steps.add(
                TaskPlanStep(
                    stepId = "step_find_contact",
                    description = "Search and open chat for '$contactName'",
                    toolName = "click_screen_element",
                    arguments = mapOf("role" to "chat_row", "keyword" to contactName, "expected_outcome" to "chat_conversation"),
                    expectedOutcome = "Chat conversation with '$contactName' opened"
                )
            )
        } else {
            // Standard single or multi-intent task
            steps.add(
                TaskPlanStep(
                    stepId = "step_exec_action",
                    description = "Execute action for: $goal",
                    toolName = "generic_action",
                    arguments = mapOf("query" to rawInput),
                    expectedOutcome = "Target outcome verified"
                )
            )
        }

        return ExecutionPlan(
            planId = planId,
            userObjective = goal,
            steps = steps
        )
    }

    private fun extractTargetName(input: String): String? {
        val regex = Regex("""(to|ko|par|with)\s+([A-Za-z0-9_\u0900-\u097F]+)""", RegexOption.IGNORE_CASE)
        val match = regex.find(input)
        val candidate = match?.groupValues?.get(2)?.trim()
        if (candidate != null && !candidate.equals("whatsapp", ignoreCase = true) && !candidate.equals("message", ignoreCase = true)) {
            return candidate
        }
        return null
    }
}
