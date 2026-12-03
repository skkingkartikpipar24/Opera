package ai.jarvis.app.autonomy

enum class ExecutionRiskLevel {
    LEVEL_1_AUTO,
    LEVEL_2_CONFIRMATION_REQUIRED,
    LEVEL_3_SYSTEM_AUTH_REQUIRED
}

object RiskLevelClassifier {

    fun classifyAction(toolName: String, parameters: Map<String, Any?>): ExecutionRiskLevel {
        val lower = toolName.lowercase()
        return when {
            // Level 3: Financial, Account Security, Credentials
            lower.contains("pay") || lower.contains("bank") || lower.contains("money") ||
                    lower.contains("password") || lower.contains("lock") || lower.contains("auth") -> {
                ExecutionRiskLevel.LEVEL_3_SYSTEM_AUTH_REQUIRED
            }

            // Level 2: Sending messages, calls, deleting, sharing
            lower.contains("send_sms") || lower.contains("call_phone") || lower.contains("send_message") ||
                    lower.contains("delete") || lower.contains("overwrite") || lower.contains("share") -> {
                ExecutionRiskLevel.LEVEL_2_CONFIRMATION_REQUIRED
            }

            // Level 1: Automatic execution
            else -> ExecutionRiskLevel.LEVEL_1_AUTO
        }
    }
}
