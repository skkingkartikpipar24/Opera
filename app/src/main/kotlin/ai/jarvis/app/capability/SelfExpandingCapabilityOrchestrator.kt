package ai.jarvis.app.capability

import android.content.Context
import android.util.Log
import ai.jarvis.app.capability.dev.AutonomousCapabilityDevelopmentEngine
import ai.jarvis.app.capability.dev.DevelopmentResult
import ai.jarvis.app.capability.execution.DynamicCapabilityExecutionEngine
import ai.jarvis.app.capability.gap.CapabilityEvaluationResult
import ai.jarvis.app.capability.gap.CapabilityGapDetector
import ai.jarvis.app.capability.gap.GapClassification
import ai.jarvis.app.capability.model.CapabilityStatus
import ai.jarvis.app.capability.registry.CapabilitySelfAwarenessRegistry
import ai.jarvis.app.capability.validation.CapabilityValidationHarness
import ai.jarvis.app.gemini.GeminiApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * SelfExpandingCapabilityOrchestrator: Implements Section 11 & 12 of Self-Expanding AI Architecture.
 * Drives the complete lifecycle:
 * REQUEST
 * -> UNDERSTAND
 * -> CAPABILITY ASSESSMENT
 * -> GAP DETECTION
 * -> CAPABILITY DISCOVERY
 * -> DEVELOPMENT
 * -> TESTING
 * -> VALIDATION
 * -> REGISTRATION
 * -> EXECUTION
 * -> RESULT VERIFICATION
 * -> FUTURE REUSE.
 */
class SelfExpandingCapabilityOrchestrator private constructor(private val context: Context) {

    companion object {
        private const val TAG = "SelfExpandingOrchestrator"

        @Volatile
        private var instance: SelfExpandingCapabilityOrchestrator? = null

        fun getInstance(context: Context): SelfExpandingCapabilityOrchestrator {
            return instance ?: synchronized(this) {
                instance ?: SelfExpandingCapabilityOrchestrator(context.applicationContext).also { instance = it }
            }
        }
    }

    private val registry = CapabilitySelfAwarenessRegistry.getInstance(context)
    private val gapDetector = CapabilityGapDetector.getInstance(context)
    private val devEngine = AutonomousCapabilityDevelopmentEngine.getInstance(context)
    private val validationHarness = CapabilityValidationHarness.getInstance(context)
    private val executionEngine = DynamicCapabilityExecutionEngine.getInstance(context)

    /**
     * Executes the full self-expanding lifecycle for any user task.
     */
    suspend fun handleTaskWithSelfExpansion(
        userPrompt: String,
        geminiClient: GeminiApiClient? = null
    ): String = withContext(Dispatchers.Default) {
        val clean = userPrompt.trim()
        Log.i(TAG, "Initiating self-expanding capability evaluation for: '$clean'")

        // 1. CAPABILITY ASSESSMENT & GAP DETECTION
        val evalResult = gapDetector.evaluateTask(clean)

        when (evalResult) {
            // Case A: Existing Promoted Capability (Future Reuse)
            is CapabilityEvaluationResult.ExistingCapability -> {
                Log.i(TAG, "Using existing validated capability: ${evalResult.capability.name}")
                val execResult = executionEngine.executeCapability(evalResult.capability, clean)
                return@withContext if (execResult.isSuccess) {
                    "Main is capability ko pehle se jaanti hoon! ✨ '${evalResult.capability.name}' successfully execute kar diya hai 🌸"
                } else {
                    "Task execute karne mein dikkat aayi: ${execResult.summary} 🌸"
                }
            }

            // Case B: Composite Capability
            is CapabilityEvaluationResult.CompositeCapability -> {
                Log.i(TAG, "Executing composite sequence of ${evalResult.capabilities.size} capabilities.")
                for (cap in evalResult.capabilities) {
                    val res = executionEngine.executeCapability(cap, clean)
                    if (!res.isSuccess) return@withContext "Composite execution interrupted at '${cap.name}': ${res.summary}"
                }
                return@withContext "Composite workflow successfully complete! ✨ 🌸"
            }

            // Case C: Gap Detected -> Autonomous Development & Validation Lifecycle
            is CapabilityEvaluationResult.GapDetected -> {
                Log.i(TAG, "Gap detected: ${evalResult.missingCapabilityName} (${evalResult.classification})")

                // Handle Platform Limitations (Section 8)
                if (evalResult.classification == GapClassification.UNSUPPORTED_PLATFORM_OPERATION) {
                    return@withContext "⚠️ **Platform Limitation:** ${evalResult.explanation} 🌸"
                }

                // Handle Missing Permissions (Section 8)
                if (evalResult.classification == GapClassification.MISSING_ANDROID_PERMISSION) {
                    val perms = evalResult.requiredPermissions.joinToString(", ")
                    return@withContext "Is action ke liye phone permission ($perms) required hai. Kripya permission grant karein 🌸"
                }

                // Autonomous Development & Testing
                val devResult = devEngine.developCapabilityForGap(evalResult, geminiClient)
                when (devResult) {
                    is DevelopmentResult.DevelopmentBlocked -> {
                        return@withContext "Main ye capability autonomously develop nahi kar saki: ${devResult.reason} 🌸"
                    }
                    is DevelopmentResult.CandidateDeveloped -> {
                        val candidate = devResult.candidate
                        Log.i(TAG, "Candidate developed [${candidate.id}]. Submitting to 6-stage validation harness...")

                        // 6-STAGE VALIDATION HARNESS
                        val validationReport = validationHarness.validateAndPromote(candidate)
                        if (!validationReport.isPromoted) {
                            Log.w(TAG, "Candidate '${candidate.id}' failed validation: ${validationReport.failureSummary}")
                            return@withContext "Maine new capability develop karne ki koshish ki, lekin testing me validation fail ho gaya: ${validationReport.failureSummary} 🌸"
                        }

                        Log.i(TAG, "Candidate '${candidate.id}' passed validation and PROMOTED to registry! Executing now...")

                        // EXECUTION OF NEWLY VALIDATED CAPABILITY
                        val execResult = executionEngine.executeCapability(candidate, clean)
                        return@withContext if (execResult.isSuccess) {
                            "Maine is task ke liye ek nayi reusable capability autonomously develop aur validate kar li hai! ✨ '${candidate.name}' execute ho gayi hai aur mere capability registry mein permanently add ho chuki hai 🌸"
                        } else {
                            "Nayi capability develop ho gayi hai, lekin execution me issue aaya: ${execResult.summary} 🌸"
                        }
                    }
                }
            }
        }
    }
}
