package ai.jarvis.app.autonomy

import android.content.Context
import android.util.Log
import ai.jarvis.app.agent.autonomous.AutonomousExecutionReport
import ai.jarvis.app.agent.autonomous.AutonomousTaskEngine
import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.navigation.ActionVerificationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed class AutonomousExecutionOutcome {
    data class Success(val message: String, val stepsCompleted: Int) : AutonomousExecutionOutcome()
    data class RequiresConfirmation(val actionTitle: String, val prompt: String, val onConfirmDirective: String) : AutonomousExecutionOutcome()
    data class RequiresSystemAuth(val reason: String) : AutonomousExecutionOutcome()
    data class Failed(val error: String) : AutonomousExecutionOutcome()
}

class AutonomousAssistanceEngine(
    private val context: Context,
    private val taskEngine: AutonomousTaskEngine,
    private val verificationEngine: ActionVerificationEngine = ActionVerificationEngine(),
    private val profileManager: UserProfileManager = UserProfileManager(context),
    private val continuityManager: ContextContinuityManager = ContextContinuityManager.instance
) {

    companion object {
        private const val TAG = "AutonomousAssistant"
    }

    suspend fun executeAutonomousDirective(directive: String): AutonomousExecutionOutcome = withContext(Dispatchers.IO) {
        val profile = profileManager.getProfile()
        continuityManager.setOngoingGoal(directive)
        Log.i(TAG, "Initiating High Autonomy execution for: '$directive'")

        // 1. Check Risk Level of the directive
        val risk = RiskLevelClassifier.classifyAction(directive, emptyMap())
        when (risk) {
            ExecutionRiskLevel.LEVEL_3_SYSTEM_AUTH_REQUIRED -> {
                return@withContext AutonomousExecutionOutcome.RequiresSystemAuth(
                    "Ye operation sensitive/financial security category mein aata hai. System authentication ki zaroorat hai."
                )
            }
            ExecutionRiskLevel.LEVEL_2_CONFIRMATION_REQUIRED -> {
                return@withContext AutonomousExecutionOutcome.RequiresConfirmation(
                    actionTitle = "Action Confirmation Required",
                    prompt = "Boss, kya aap sach mein chahte hain ki main ye action execute karoon?",
                    onConfirmDirective = directive
                )
            }
            ExecutionRiskLevel.LEVEL_1_AUTO -> {
                // Proceed autonomously
            }
        }

        // 2. Execute via AutonomousTaskEngine
        val report: AutonomousExecutionReport = taskEngine.planAndExecuteDirective(directive)

        if (report.success) {
            Log.i(TAG, "Autonomous execution succeeded: ${report.message}")
            AutonomousExecutionOutcome.Success(
                message = report.message,
                stepsCompleted = 1
            )
        } else {
            Log.w(TAG, "Autonomous execution halted: ${report.message}")
            AutonomousExecutionOutcome.Failed(report.message)
        }
    }
}
