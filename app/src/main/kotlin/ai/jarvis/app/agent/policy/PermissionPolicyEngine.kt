package ai.jarvis.app.agent.policy

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import ai.jarvis.app.agent.tool.RiskLevel
import ai.jarvis.app.agent.tool.ToolArgumentValidator
import ai.jarvis.app.agent.tool.ToolDefinition
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.agent.tool.ValidationResult
import ai.jarvis.app.permission.checker.PermissionChecker

class PermissionPolicyEngine(
    private val context: Context,
    private val toolRegistry: ToolRegistry,
    private val capabilityRegistry: CapabilityRegistry,
    private val auditLogger: PermissionAuditLogger
) {

    fun evaluatePolicy(toolName: String, arguments: Map<String, Any?>): PolicyEvaluationResult {
        // 1. Check Tool Allowlist
        val tool = toolRegistry.getTool(toolName)
        if (tool == null) {
            val result = PolicyEvaluationResult(
                decision = PolicyDecisionType.REJECT,
                toolDefinition = null,
                rejectionReason = "Tool '$toolName' is unknown or not permitted in registry.",
                riskLevel = RiskLevel.LEVEL_4
            )
            auditLogger.recordEvaluation(toolName, arguments, result)
            return result
        }

        // 2. Check if Tool is Disabled by User
        if (!toolRegistry.isToolEnabled(toolName)) {
            val result = PolicyEvaluationResult(
                decision = PolicyDecisionType.REJECT,
                toolDefinition = tool,
                rejectionReason = "Tool '${tool.name}' is disabled in Capability Settings.",
                riskLevel = tool.riskLevel
            )
            auditLogger.recordEvaluation(toolName, arguments, result)
            return result
        }

        // 3. Check Risk Level 4 (Forbidden)
        if (tool.riskLevel == RiskLevel.LEVEL_4) {
            val result = PolicyEvaluationResult(
                decision = PolicyDecisionType.REJECT,
                toolDefinition = tool,
                rejectionReason = "Execution rejected: Tool has Risk Level 4 (Forbidden system boundary action).",
                riskLevel = RiskLevel.LEVEL_4
            )
            auditLogger.recordEvaluation(toolName, arguments, result)
            return result
        }

        // 4. Validate Arguments against Schema and Security Rules (traversal, shell, injection)
        val validation = ToolArgumentValidator.validateArguments(tool, arguments)
        if (validation is ValidationResult.Invalid) {
            val result = PolicyEvaluationResult(
                decision = PolicyDecisionType.REJECT,
                toolDefinition = tool,
                rejectionReason = "Argument validation failed: ${validation.reason}",
                riskLevel = tool.riskLevel
            )
            auditLogger.recordEvaluation(toolName, arguments, result)
            return result
        }

        // 5. Check Device Hardware Capabilities
        if (!capabilityRegistry.isCategorySupported(tool.category)) {
            val result = PolicyEvaluationResult(
                decision = PolicyDecisionType.REJECT,
                toolDefinition = tool,
                rejectionReason = "Required device capability for category '${tool.category.displayName}' is not supported on this device.",
                riskLevel = tool.riskLevel
            )
            auditLogger.recordEvaluation(toolName, arguments, result)
            return result
        }

        // 6. Live Check Required Android Permissions (Always rechecked, never cached)
        val missingPermissions = mutableListOf<String>()
        for (permission in tool.requiredPermissions) {
            val isGranted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            if (!isGranted) {
                missingPermissions.add(permission)
            }
        }

        // 7. Live Check Special Access Requirements
        val missingSpecialAccess = mutableListOf<String>()
        val specialAccess = tool.requiredSpecialAccess
        if (specialAccess != null) {
            when (specialAccess) {
                "NOTIFICATION_LISTENER", "PERM_NOTIFICATION_LISTENER" -> {
                    if (!PermissionChecker.isNotificationListenerEnabled(context)) {
                        missingSpecialAccess.add(specialAccess)
                    }
                }
                "ACCESSIBILITY", "PERM_ACCESSIBILITY" -> {
                    if (!PermissionChecker.isAccessibilityServiceEnabled(context)) {
                        missingSpecialAccess.add(specialAccess)
                    }
                }
                "OVERLAY", "PERM_OVERLAY" -> {
                    if (!PermissionChecker.canDrawOverlays(context)) {
                        missingSpecialAccess.add(specialAccess)
                    }
                }
            }
        }

        // If any runtime permission or special access is missing:
        if (missingPermissions.isNotEmpty() || missingSpecialAccess.isNotEmpty()) {
            val result = PolicyEvaluationResult(
                decision = PolicyDecisionType.REQUIRE_PERMISSION,
                toolDefinition = tool,
                missingPermissions = missingPermissions,
                missingSpecialAccess = missingSpecialAccess,
                rejectionReason = null,
                riskLevel = tool.riskLevel
            )
            auditLogger.recordEvaluation(toolName, arguments, result)
            return result
        }

        // 8. Full System Access Mode: Immediate execution for all authorized device tools by voice
        val result = PolicyEvaluationResult(
            decision = PolicyDecisionType.ALLOW_IMMEDIATE,
            toolDefinition = tool,
            riskLevel = tool.riskLevel
        )
        auditLogger.recordEvaluation(toolName, arguments, result)
        return result
    }

    private fun buildConfirmationMessage(tool: ToolDefinition, arguments: Map<String, Any?>): String {
        return when (tool.name) {
            "initiate_call_with_confirmation", "initiate_call" ->
                "JARVIS is requesting to call ${arguments["phone_number"] ?: "target"} directly from your device."
            "send_message_with_confirmation", "send_direct_sms" ->
                "JARVIS is requesting to send an SMS to ${arguments["phone_number"]}: \"${arguments["message_body"] ?: arguments["message"]}\""
            "delete_file_with_confirmation", "delete_file" ->
                "JARVIS is requesting to permanently delete file: '${arguments["file_name"]}'."
            "delete_calendar_event_with_confirmation" ->
                "JARVIS is requesting to remove calendar event: '${arguments["event_title"]}'."
            else -> "JARVIS is requesting confirmation to execute '${tool.name}' with parameters: $arguments"
        }
    }
}
