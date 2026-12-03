package ai.jarvis.app.agent.policy

import ai.jarvis.app.agent.tool.RiskLevel
import ai.jarvis.app.agent.tool.ToolDefinition

enum class PolicyDecisionType {
    ALLOW_IMMEDIATE,
    REQUIRE_PERMISSION,
    REQUIRE_CONFIRMATION,
    REJECT
}

data class PolicyEvaluationResult(
    val decision: PolicyDecisionType,
    val toolDefinition: ToolDefinition?,
    val missingPermissions: List<String> = emptyList(),
    val missingSpecialAccess: List<String> = emptyList(),
    val rejectionReason: String? = null,
    val confirmationTitle: String? = null,
    val confirmationMessage: String? = null,
    val riskLevel: RiskLevel = RiskLevel.LEVEL_1
) {
    val isExecutableImmediately: Boolean
        get() = decision == PolicyDecisionType.ALLOW_IMMEDIATE
}

data class ToolPermissionRequirement(
    val toolName: String,
    val runtimePermissions: List<String> = emptyList(),
    val specialAccessIds: List<String> = emptyList(),
    val description: String
)
