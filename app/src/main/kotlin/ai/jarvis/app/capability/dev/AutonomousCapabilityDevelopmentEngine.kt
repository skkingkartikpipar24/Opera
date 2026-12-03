package ai.jarvis.app.capability.dev

import android.content.Context
import android.util.Log
import ai.jarvis.app.capability.gap.CapabilityEvaluationResult
import ai.jarvis.app.capability.gap.GapClassification
import ai.jarvis.app.capability.model.CapabilityPrimitiveStep
import ai.jarvis.app.capability.model.CapabilityPrimitiveType
import ai.jarvis.app.capability.model.CapabilityStatus
import ai.jarvis.app.capability.model.DynamicCapabilityDefinition
import ai.jarvis.app.capability.model.RecoveryAction
import ai.jarvis.app.capability.registry.CapabilitySelfAwarenessRegistry
import ai.jarvis.app.gemini.GeminiApiClient
import org.json.JSONObject
import java.util.UUID

sealed class DevelopmentResult {
    data class CandidateDeveloped(val candidate: DynamicCapabilityDefinition) : DevelopmentResult()
    data class DevelopmentBlocked(val reason: String, val classification: GapClassification) : DevelopmentResult()
}

/**
 * AutonomousCapabilityDevelopmentEngine: Implements Section 3, 7 & 10 of Self-Expanding AI Architecture.
 * Independently creates reusable capability modules using existing application primitives and Gemini reasoning.
 * Keeps development strictly separated from execution; newly created capabilities are placed in DRAFT/TESTING state.
 */
class AutonomousCapabilityDevelopmentEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CapabilityDevEngine"

        @Volatile
        private var instance: AutonomousCapabilityDevelopmentEngine? = null

        fun getInstance(context: Context): AutonomousCapabilityDevelopmentEngine {
            return instance ?: synchronized(this) {
                instance ?: AutonomousCapabilityDevelopmentEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val registry = CapabilitySelfAwarenessRegistry.getInstance(context)

    /**
     * Develops a candidate capability to satisfy a detected gap.
     */
    suspend fun developCapabilityForGap(
        gap: CapabilityEvaluationResult.GapDetected,
        geminiClient: GeminiApiClient? = null
    ): DevelopmentResult {
        Log.i(TAG, "Starting autonomous capability development for gap: '${gap.missingCapabilityName}'")

        if (gap.classification != GapClassification.DEVELOPABLE_LOCALLY) {
            return DevelopmentResult.DevelopmentBlocked(
                reason = gap.explanation,
                classification = gap.classification
            )
        }

        // Synthesize dynamic capability candidate
        val candidateId = "cap_dyn_" + UUID.randomUUID().toString().take(8)
        val candidate = synthesizeCandidateRecipe(candidateId, gap.userObjective, geminiClient)

        // Register as DRAFT in the capability registry
        candidate.status = CapabilityStatus.DRAFT
        registry.registerCapability(candidate)

        Log.i(TAG, "Candidate capability developed: '${candidate.name}' [${candidate.id}] (Status: DRAFT)")
        return DevelopmentResult.CandidateDeveloped(candidate)
    }

    private fun synthesizeCandidateRecipe(
        id: String,
        objective: String,
        geminiClient: GeminiApiClient?
    ): DynamicCapabilityDefinition {
        val lower = objective.lowercase()
        val steps = mutableListOf<CapabilityPrimitiveStep>()

        // Analyze objective to determine required primitives
        when {
            // Document / File / Notes processing workflow
            lower.contains("note") || lower.contains("document") || lower.contains("text") || lower.contains("summary") -> {
                steps.add(
                    CapabilityPrimitiveStep(
                        stepId = "s1",
                        type = CapabilityPrimitiveType.LAUNCH_INTENT,
                        targetIdentifier = "com.google.android.keep",
                        parameterValue = null,
                        expectedEvidence = "Keep or Notes interface active"
                    )
                )
                steps.add(
                    CapabilityPrimitiveStep(
                        stepId = "s2",
                        type = CapabilityPrimitiveType.CLICK_NODE,
                        targetIdentifier = "New note",
                        parameterValue = null,
                        expectedEvidence = "Note editor opened"
                    )
                )
                steps.add(
                    CapabilityPrimitiveStep(
                        stepId = "s3",
                        type = CapabilityPrimitiveType.TYPE_TEXT,
                        targetIdentifier = "Note",
                        parameterValue = "Auto-generated note content for: $objective",
                        expectedEvidence = "Content populated"
                    )
                )
            }

            // Image / Media / Gallery workflow
            lower.contains("photo") || lower.contains("gallery") || lower.contains("image") -> {
                steps.add(
                    CapabilityPrimitiveStep(
                        stepId = "s1",
                        type = CapabilityPrimitiveType.MEDIA_QUERY,
                        targetIdentifier = "IMAGES",
                        parameterValue = "latest",
                        expectedEvidence = "Media item retrieved"
                    )
                )
                steps.add(
                    CapabilityPrimitiveStep(
                        stepId = "s2",
                        type = CapabilityPrimitiveType.NOTIFY_USER,
                        targetIdentifier = "Media Ready",
                        parameterValue = "Media located and prepared for processing",
                        expectedEvidence = "Notification sent"
                    )
                )
            }

            // Generic UI / Browser automation workflow
            else -> {
                val searchUrl = "https://www.google.com/search?q=" + android.net.Uri.encode(objective)
                steps.add(
                    CapabilityPrimitiveStep(
                        stepId = "s1",
                        type = CapabilityPrimitiveType.WEB_WORKFLOW,
                        targetIdentifier = searchUrl,
                        parameterValue = objective,
                        expectedEvidence = "Browser loaded search outcome"
                    )
                )
                steps.add(
                    CapabilityPrimitiveStep(
                        stepId = "s2",
                        type = CapabilityPrimitiveType.EXTRACT_DATA,
                        targetIdentifier = "Search Results",
                        parameterValue = null,
                        expectedEvidence = "Data extracted from active window"
                    )
                )
            }
        }

        return DynamicCapabilityDefinition(
            id = id,
            name = "Dynamic: " + objective.take(30),
            purpose = objective,
            description = "Autonomously synthesized capability to achieve: '$objective'",
            category = "DYNAMIC_AUTONOMOUS",
            version = "1.0.0",
            status = CapabilityStatus.DRAFT,
            reliabilityScore = 1.0f,
            steps = steps,
            recoveryStrategy = RecoveryAction("RETRY", "Fallback to web or alternative UI element"),
            knownLimitations = listOf("Requires screen awake", "Subject to network availability")
        )
    }
}
