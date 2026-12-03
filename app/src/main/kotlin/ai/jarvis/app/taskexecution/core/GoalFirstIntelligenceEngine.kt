package ai.jarvis.app.taskexecution.core

import android.content.Context
import android.util.Log

/**
 * GoalFirstIntelligenceEngine: Implements Section 1 & 2 of Core Rearchitecture.
 * Never launches an application merely because its name appeared in the user's sentence.
 * Understands the user's complete objective, intermediate goals, required resources,
 * dependencies, and current device state.
 */
class GoalFirstIntelligenceEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "GoalFirstIntelligence"

        @Volatile
        private var instance: GoalFirstIntelligenceEngine? = null

        fun getInstance(context: Context): GoalFirstIntelligenceEngine {
            return instance ?: synchronized(this) {
                instance ?: GoalFirstIntelligenceEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val capabilityDiscovery = LiveCapabilityDiscoveryEngine.getInstance(context)
    private val resourceManager = ContextualResourceManager.getInstance(context)

    /**
     * Evaluates whether an input is truly a simple, isolated app launch instruction,
     * or a complex objective that contains an app name merely as contextual information.
     */
    fun analyzeGoal(userInput: String): GoalAnalysisResult {
        val clean = userInput.trim()
        val lower = clean.lowercase()

        Log.i(TAG, "Analyzing user goal: '$clean'")

        // 1. Identify pure app launch ONLY if there are no other verbs, nouns, or downstream goals
        val isPureAppLaunch = evaluateIsPureAppLaunchOnly(lower)
        if (isPureAppLaunch) {
            val appName = extractTargetAppNameFromSimpleLaunch(clean)
            return GoalAnalysisResult(
                userObjective = clean,
                finalDesiredOutcome = "Open $appName",
                isPureAppLaunchOnly = true,
                primaryAppOrService = appName,
                secondaryAppOrService = null,
                requiredResources = emptyList(),
                plannedSteps = listOf(
                    GoalActionStep(
                        stepId = "STEP-1",
                        type = ActionType.NAVIGATE_INTERFACE,
                        description = "Launch $appName",
                        targetServiceOrApp = appName,
                        expectedEvidence = "$appName in foreground"
                    )
                )
            )
        }

        // 2. Goal with Contextual Mention or Multi-App Execution
        // e.g.: "ChatGPT se script likho aur CapCut me export karo"
        // e.g.: "Google Flow par video generate karo"
        // e.g.: "Gallery se photo select karo aur WhatsApp par bhejo"
        val (primaryApp, secondaryApp) = detectContextualServices(clean)

        // Check capabilities for target apps/services
        var clarificationNeeded = false
        var clarificationPrompt: String? = null
        var fallbackUrl: String? = null

        if (primaryApp != null) {
            val cap = capabilityDiscovery.resolveCapability(primaryApp)
            if (cap is ServiceCapability.ClarificationRequired) {
                clarificationNeeded = true
                clarificationPrompt = cap.naturalQuestion
                fallbackUrl = cap.fallbackWebUrl
            }
        }
        if (!clarificationNeeded && secondaryApp != null) {
            val cap = capabilityDiscovery.resolveCapability(secondaryApp)
            if (cap is ServiceCapability.ClarificationRequired) {
                clarificationNeeded = true
                clarificationPrompt = cap.naturalQuestion
                fallbackUrl = cap.fallbackWebUrl
            }
        }

        // Decompose goal dynamically
        val steps = decomposeGoalIntoDependencySteps(clean, primaryApp, secondaryApp)

        return GoalAnalysisResult(
            userObjective = clean,
            finalDesiredOutcome = clean,
            isPureAppLaunchOnly = false,
            primaryAppOrService = primaryApp,
            secondaryAppOrService = secondaryApp,
            requiredResources = extractRequiredResources(clean),
            plannedSteps = steps,
            needsClarification = clarificationNeeded,
            clarificationPrompt = clarificationPrompt,
            clarificationFallbackUrl = fallbackUrl
        )
    }

    private fun evaluateIsPureAppLaunchOnly(lower: String): Boolean {
        // Must NOT have connectors or downstream actions
        if (lower.contains(" aur ") || lower.contains(" and ") || lower.contains(" then ") ||
            lower.contains(" fir ") || lower.contains(" par ") || lower.contains(" pe ") ||
            lower.contains(" se ") || lower.contains(" me ") || lower.contains(" mein ") ||
            lower.contains(" ke sath ") || lower.contains(" generate ") || lower.contains(" likho ") ||
            lower.contains(" banao ") || lower.contains(" search ") || lower.contains(" send ") ||
            lower.contains(" bhejo ") || lower.contains(" export ") || lower.contains(" video ") ||
            lower.contains(" photo ") || lower.contains(" post ") || lower.contains(" edit ")) {
            return false
        }

        val pureLaunchPatterns = listOf(
            Regex("^open [a-z0-9 ]+$"),
            Regex("^launch [a-z0-9 ]+$"),
            Regex("^[a-z0-9 ]+ kholo$"),
            Regex("^[a-z0-9 ]+ open karo$"),
            Regex("^[a-z0-9 ]+ chalao$")
        )
        return pureLaunchPatterns.any { it.matches(lower) }
    }

    private fun extractTargetAppNameFromSimpleLaunch(raw: String): String {
        return raw.replace(Regex("(?i)^(open|launch|kholo)\\s*"), "")
            .replace(Regex("(?i)\\s+(kholo|open karo|chalao)$"), "")
            .trim()
    }

    private fun detectContextualServices(input: String): Pair<String?, String?> {
        val lower = input.lowercase()
        val services = listOf(
            "chatgpt", "google flow", "flow", "capcut", "whatsapp", "youtube",
            "canva", "instagram", "gallery", "chrome", "opera", "gemini"
        )
        val found = mutableListOf<String>()
        for (s in services) {
            if (lower.contains(s)) {
                found.add(s)
            }
        }
        val first = found.getOrNull(0)
        val second = found.getOrNull(1)
        return Pair(first, second)
    }

    private fun extractRequiredResources(input: String): List<String> {
        val res = mutableListOf<String>()
        val lower = input.lowercase()
        if (lower.contains("script") || lower.contains("text") || lower.contains("likho") || lower.contains("prompt")) {
            res.add("TEXT_PROMPT")
        }
        if (lower.contains("photo") || lower.contains("image") || lower.contains("gallery")) {
            res.add("REFERENCE_IMAGE")
        }
        if (lower.contains("video") || lower.contains("clip")) {
            res.add("VIDEO_MEDIA")
        }
        return res
    }

    private fun decomposeGoalIntoDependencySteps(
        objective: String,
        primaryService: String?,
        secondaryService: String?
    ): List<GoalActionStep> {
        val steps = mutableListOf<GoalActionStep>()
        val lower = objective.lowercase()

        // Cross-Application Text Generation -> Secondary Destination Workflow
        // e.g. "ChatGPT se script likho aur CapCut / Google Flow me video banao"
        if ((lower.contains("script") || lower.contains("prompt") || lower.contains("likh")) &&
            (secondaryService != null || lower.contains("me ") || lower.contains("mein ") || lower.contains("par "))) {

            val genSource = primaryService ?: "AI Assistant"
            val destService = secondaryService ?: "Destination Interface"

            // Step 1: Content Generation
            steps.add(
                GoalActionStep(
                    stepId = "STEP-1",
                    type = ActionType.GENERATE_TEXT_CONTENT,
                    description = "Generate verified script/prompt for: '$objective'",
                    targetServiceOrApp = genSource,
                    expectedEvidence = "Valid non-empty text content generated"
                )
            )

            // Step 2: Quality Inspection (Prerequisite: Step 1)
            steps.add(
                GoalActionStep(
                    stepId = "STEP-2",
                    type = ActionType.VERIFY_CONTENT_QUALITY,
                    description = "Evaluate quality of generated content against user objective",
                    targetServiceOrApp = null,
                    expectedEvidence = "Content approved by quality evaluator",
                    prerequisiteStepIds = listOf("STEP-1")
                )
            )

            // Step 3: Discover & Navigate Destination Interface (Prerequisite: Step 2)
            steps.add(
                GoalActionStep(
                    stepId = "STEP-3",
                    type = ActionType.NAVIGATE_INTERFACE,
                    description = "Discover and navigate to $destService",
                    targetServiceOrApp = destService,
                    expectedEvidence = "$destService interface active on screen",
                    prerequisiteStepIds = listOf("STEP-2")
                )
            )

            // Step 4: Transfer Preserved Data into Destination Interface (Prerequisite: Step 3)
            steps.add(
                GoalActionStep(
                    stepId = "STEP-4",
                    type = ActionType.INPUT_PRESERVED_TEXT,
                    description = "Input preserved verified content into $destService prompt field",
                    targetServiceOrApp = destService,
                    expectedEvidence = "Input field contains preserved content",
                    prerequisiteStepIds = listOf("STEP-3")
                )
            )

            // Step 5: Screen Verification of Execution Outcome (Prerequisite: Step 4)
            steps.add(
                GoalActionStep(
                    stepId = "STEP-5",
                    type = ActionType.INSPECT_SCREEN_OUTCOME,
                    description = "Verify submission and resultant state in $destService",
                    targetServiceOrApp = destService,
                    expectedEvidence = "Action initiated or completed successfully on screen",
                    prerequisiteStepIds = listOf("STEP-4")
                )
            )

            return steps
        }

        // Generic Goal Decomposition for Unfamiliar Directives
        steps.add(
            GoalActionStep(
                stepId = "STEP-1",
                type = ActionType.DISCOVER_CAPABILITY,
                description = "Discover appropriate application or service for '$objective'",
                targetServiceOrApp = primaryService,
                expectedEvidence = "Interface capability resolved"
            )
        )
        steps.add(
            GoalActionStep(
                stepId = "STEP-2",
                type = ActionType.NAVIGATE_INTERFACE,
                description = "Navigate to resolved interface",
                targetServiceOrApp = primaryService,
                expectedEvidence = "Interface visible on screen",
                prerequisiteStepIds = listOf("STEP-1")
            )
        )
        steps.add(
            GoalActionStep(
                stepId = "STEP-3",
                type = ActionType.INSPECT_SCREEN_OUTCOME,
                description = "Inspect screen controls and verify completion of '$objective'",
                targetServiceOrApp = primaryService,
                expectedEvidence = "Screen state confirms objective fulfilled",
                prerequisiteStepIds = listOf("STEP-2")
            )
        )

        return steps
    }
}
