package ai.jarvis.app.agent.autonomous

import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.navigation.NavigationStep

class TaskPermissionResolver(
    private val capabilityRegistry: CapabilityRegistry,
    private val policyEngine: PermissionPolicyEngine
) {

    data class PlanPermissionCheck(
        val isReady: Boolean,
        val missingPermissions: List<String>,
        val requiresAccessibility: Boolean
    )

    fun checkPrerequisites(steps: List<NavigationStep>): PlanPermissionCheck {
        val requiresA11y = steps.any {
            it.actionType != NavigationStep.ActionType.LAUNCH_APPLICATION &&
                    it.actionType != NavigationStep.ActionType.GLOBAL_ACTION
        }

        val a11yReady = if (requiresA11y) {
            capabilityRegistry.isAccessibilityServiceRunning()
        } else true

        return PlanPermissionCheck(
            isReady = a11yReady,
            missingPermissions = if (!a11yReady) listOf("ACCESSIBILITY_SERVICE") else emptyList(),
            requiresAccessibility = requiresA11y
        )
    }
}
