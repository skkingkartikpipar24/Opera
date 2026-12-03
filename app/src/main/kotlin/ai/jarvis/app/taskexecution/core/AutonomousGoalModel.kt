package ai.jarvis.app.taskexecution.core

/**
 * ExecutionTruthState: Strict progression tracking (Section 10).
 * INTENTION -> PLANNED -> DISPATCHED -> PERFORMED -> OBSERVED -> VERIFIED.
 */
enum class ExecutionTruthState {
    INTENTION,
    PLANNED,
    DISPATCHED,
    PERFORMED,
    OBSERVED,
    VERIFIED,
    FAILED,
    REPLANNING
}

enum class ActionType {
    GENERATE_TEXT_CONTENT,
    VERIFY_CONTENT_QUALITY,
    SELECT_MEDIA_RESOURCE,
    DISCOVER_CAPABILITY,
    NAVIGATE_INTERFACE,
    INPUT_PRESERVED_TEXT,
    ATTACH_PRESERVED_MEDIA,
    CLICK_CONTROL,
    SCROLL_INTERFACE,
    INSPECT_SCREEN_OUTCOME,
    REQUEST_USER_CLARIFICATION
}

data class GoalActionStep(
    val stepId: String,
    val type: ActionType,
    val description: String,
    val targetServiceOrApp: String?,
    val expectedEvidence: String,
    val prerequisiteStepIds: List<String> = emptyList(),
    var state: ExecutionTruthState = ExecutionTruthState.INTENTION,
    var observedResult: String? = null,
    var failureReason: String? = null
)

data class GoalAnalysisResult(
    val userObjective: String,
    val finalDesiredOutcome: String,
    val isPureAppLaunchOnly: Boolean,
    val primaryAppOrService: String?,
    val secondaryAppOrService: String?,
    val requiredResources: List<String>,
    val plannedSteps: List<GoalActionStep>,
    val needsClarification: Boolean = false,
    val clarificationPrompt: String? = null,
    val clarificationFallbackUrl: String? = null
)
