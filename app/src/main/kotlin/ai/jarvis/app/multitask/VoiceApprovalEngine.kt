package ai.jarvis.app.multitask

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class ApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED,
    EXPIRED,
    AMBIGUOUS
}

data class PendingActionApproval(
    val id: String = UUID.randomUUID().toString(),
    val actionType: String,
    val description: String,
    val targetEntity: String,
    val parameters: Map<String, Any?> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val expirationDurationMs: Long = 120_000L, // 2 minutes expiration
    var status: ApprovalStatus = ApprovalStatus.PENDING,
    val onExecute: (suspend () -> TaskExecutionOutcome)? = null
) {
    val isExpired: Boolean
        get() = (System.currentTimeMillis() - createdAt) > expirationDurationMs
}

data class ApprovalEvaluationResult(
    val status: ApprovalStatus,
    val matchedApproval: PendingActionApproval? = null,
    val userSpokenIntent: String = "",
    val feedbackMessage: String = ""
)

/**
 * JARVIS Step 13 Natural Voice Approval Engine.
 *
 * Understands natural spoken confirmations without forcing exact robotic keywords:
 * - "Haan", "Kar de", "Kar do", "Theek hai", "Allow kar do", "Chalao", "Continue karo", "Yes", "Go ahead", "Proceed", "Haan, kar lo", "Bhej do", "Bilkul"
 * - Rejections: "Nahi", "Mat karo", "Cancel kar do", "Rehne do", "Abhi nahi"
 * - Handles ambiguous approvals and prevents executing unintended actions.
 */
class VoiceApprovalEngine(private val context: Context) {

    companion object {
        private const val TAG = "VoiceApprovalEngine"

        private val CONFIRMATION_PATTERNS = listOf(
            Regex("""\b(haan|haa|ha|yes|yep|yeah|kar de|kar do|kar lo|karo|bhej do|send kar do|theek hai|thik hai|ok|okay|allow kar do|allow karo|chalao|continue karo|continue|go ahead|proceed|sure|bilkul|kar dijiye|done karo)\b""", RegexOption.IGNORE_CASE)
        )

        private val REJECTION_PATTERNS = listOf(
            Regex("""\b(nahi|nahin|na|no|nope|mat karo|mat kar|cancel|cancel kar do|rehne do|rahne do|abhi nahi|stop|dont|don't)\b""", RegexOption.IGNORE_CASE)
        )
    }

    private val pendingApprovals = mutableListOf<PendingActionApproval>()

    private val _pendingApprovalsFlow = MutableStateFlow<List<PendingActionApproval>>(emptyList())
    val pendingApprovalsFlow: StateFlow<List<PendingActionApproval>> = _pendingApprovalsFlow.asStateFlow()

    @Synchronized
    private fun updateStateFlow() {
        // Clean expired
        val now = System.currentTimeMillis()
        pendingApprovals.removeAll { it.isExpired }
        _pendingApprovalsFlow.value = pendingApprovals.toList()
    }

    @Synchronized
    fun registerPendingApproval(approval: PendingActionApproval): String {
        // Clear older approvals of same action type to avoid ambiguity
        pendingApprovals.removeAll { it.actionType == approval.actionType }
        pendingApprovals.add(approval)
        updateStateFlow()
        Log.i(TAG, "Registered pending approval for '${approval.description}' (${approval.id})")
        return approval.id
    }

    @Synchronized
    fun evaluateSpokenInput(spokenInput: String): ApprovalEvaluationResult {
        updateStateFlow()
        if (pendingApprovals.isEmpty()) {
            return ApprovalEvaluationResult(
                status = ApprovalStatus.PENDING,
                userSpokenIntent = spokenInput,
                feedbackMessage = "No action is currently waiting for approval."
            )
        }

        val clean = spokenInput.trim().lowercase()
        val isConversationalFiller = clean.contains("kuch nahi") || clean.contains("kuch khas nahi") || clean.contains("bas aise hi")

        // 1. Check Rejection Patterns
        val isRejection = !isConversationalFiller && REJECTION_PATTERNS.any { it.containsMatchIn(clean) }
        if (isRejection) {
            val mostRecent = pendingApprovals.removeAt(pendingApprovals.lastIndex)
            mostRecent.status = ApprovalStatus.REJECTED
            updateStateFlow()
            Log.i(TAG, "User naturally rejected action '${mostRecent.description}' via: '$spokenInput'")
            return ApprovalEvaluationResult(
                status = ApprovalStatus.REJECTED,
                matchedApproval = mostRecent,
                userSpokenIntent = spokenInput,
                feedbackMessage = "Action '${mostRecent.description}' has been cancelled as requested."
            )
        }

        // 2. Check Confirmation Patterns
        val isConfirmation = CONFIRMATION_PATTERNS.any { it.containsMatchIn(clean) }
        if (isConfirmation) {
            if (pendingApprovals.size > 1) {
                // Ambiguity: Multiple actions are waiting for approval!
                Log.w(TAG, "Ambiguous approval detected (${pendingApprovals.size} actions pending). Clarification required.")
                return ApprovalEvaluationResult(
                    status = ApprovalStatus.AMBIGUOUS,
                    userSpokenIntent = spokenInput,
                    feedbackMessage = "Multiple actions are waiting for approval. Please specify which one to proceed with."
                )
            }

            val approvedAction = pendingApprovals.removeAt(0)
            approvedAction.status = ApprovalStatus.APPROVED
            updateStateFlow()
            Log.i(TAG, "User naturally approved action '${approvedAction.description}' via: '$spokenInput'")
            return ApprovalEvaluationResult(
                status = ApprovalStatus.APPROVED,
                matchedApproval = approvedAction,
                userSpokenIntent = spokenInput,
                feedbackMessage = "Action '${approvedAction.description}' approved."
            )
        }

        return ApprovalEvaluationResult(
            status = ApprovalStatus.PENDING,
            userSpokenIntent = spokenInput,
            feedbackMessage = "Spoken input did not match an approval or rejection intent."
        )
    }

    fun hasPendingApprovals(): Boolean {
        updateStateFlow()
        return pendingApprovals.isNotEmpty()
    }

    fun getMostRecentPending(): PendingActionApproval? {
        updateStateFlow()
        return pendingApprovals.lastOrNull()
    }

    fun clearAll() {
        pendingApprovals.clear()
        updateStateFlow()
    }
}
