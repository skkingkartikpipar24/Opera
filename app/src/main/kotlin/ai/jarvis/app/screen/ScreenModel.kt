package ai.jarvis.app.screen

import ai.jarvis.app.accessibility.AccessibleNode
import android.graphics.Rect

enum class ActionConfidence {
    HIGH,
    MEDIUM,
    LOW,
    AMBIGUOUS
}

enum class SemanticRole {
    CHAT_ROW,
    CONTACT_NAME,
    PROFILE_AVATAR,
    SEARCH_BAR,
    SEARCH_BUTTON,
    SEND_BUTTON,
    CALL_BUTTON,
    INPUT_FIELD,
    BACK_BUTTON,
    GENERAL_BUTTON,
    DIALOG_CONFIRM,
    DIALOG_CANCEL,
    UNKNOWN
}

data class SemanticTargetElement(
    val node: AccessibleNode,
    val resolvedClickableNode: AccessibleNode,
    val role: SemanticRole,
    val label: String,
    val confidence: ActionConfidence,
    val score: Float,
    val rationale: String
)

data class ScreenObservation(
    val packageName: String,
    val screenTitle: String,
    val totalNodes: Int,
    val isDialogPresent: Boolean,
    val dialogTitle: String? = null,
    val isKeyboardVisible: Boolean,
    val chatInputPresent: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class TransitionVerificationResult(
    val isSuccess: Boolean,
    val expectedMet: Boolean,
    val isWrongScreenDetected: Boolean,
    val recoveryActionSuggested: String? = null,
    val observationSummary: String
)
