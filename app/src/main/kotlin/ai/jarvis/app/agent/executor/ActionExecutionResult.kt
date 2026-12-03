package ai.jarvis.app.agent.executor

data class ActionExecutionResult(
    val toolName: String,
    val success: Boolean,
    val output: Map<String, Any?> = emptyMap(),
    val summary: String,
    val error: String? = null
) {
    companion object {
        fun success(toolName: String, summary: String, output: Map<String, Any?> = emptyMap()): ActionExecutionResult {
            return ActionExecutionResult(
                toolName = toolName,
                success = true,
                output = output,
                summary = summary
            )
        }

        fun failure(toolName: String, error: String, summary: String? = null): ActionExecutionResult {
            return ActionExecutionResult(
                toolName = toolName,
                success = false,
                summary = summary ?: "Failed to execute $toolName: $error",
                error = error
            )
        }
    }
}
