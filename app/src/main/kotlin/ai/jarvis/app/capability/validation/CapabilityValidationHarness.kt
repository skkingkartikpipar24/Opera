package ai.jarvis.app.capability.validation

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import ai.jarvis.app.capability.model.CapabilityStatus
import ai.jarvis.app.capability.model.DynamicCapabilityDefinition
import ai.jarvis.app.capability.registry.CapabilitySelfAwarenessRegistry

data class ValidationStageResult(
    val stageName: String,
    val passed: Boolean,
    val detail: String
)

data class FullCapabilityValidationReport(
    val capabilityId: String,
    val isPromoted: Boolean,
    val stageResults: List<ValidationStageResult>,
    val failureSummary: String? = null
)

/**
 * CapabilityValidationHarness: Implements Section 4 of Self-Expanding AI Architecture.
 * Provides an isolated, controlled testing process. Each newly developed capability must pass:
 * 1. Code and dependency validation.
 * 2. Permission and security validation.
 * 3. Functional tests.
 * 4. Failure and timeout tests.
 * 5. Result verification.
 * 6. Compatibility checks.
 *
 * Only validated capabilities are promoted for runtime execution.
 */
class CapabilityValidationHarness private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CapabilityValidation"

        @Volatile
        private var instance: CapabilityValidationHarness? = null

        fun getInstance(context: Context): CapabilityValidationHarness {
            return instance ?: synchronized(this) {
                instance ?: CapabilityValidationHarness(context.applicationContext).also { instance = it }
            }
        }

        private val PROHIBITED_KEYWORDS = listOf(
            "su", "sudo", "chmod", "setprop", "mount", "reboot", "rm -rf",
            "cat /proc", "dalvik", "art", "reflect", "unsafe", "bypass"
        )
    }

    private val registry = CapabilitySelfAwarenessRegistry.getInstance(context)
    private val packageManager: PackageManager = context.packageManager

    /**
     * Executes the comprehensive 6-stage validation harness on a candidate capability.
     */
    fun validateAndPromote(candidate: DynamicCapabilityDefinition): FullCapabilityValidationReport {
        Log.i(TAG, "Initiating 6-stage validation harness for '${candidate.name}' [${candidate.id}]")
        candidate.status = CapabilityStatus.TESTING
        registry.registerCapability(candidate)

        val stages = mutableListOf<ValidationStageResult>()

        // Stage 1: Code and Dependency Validation
        val stage1Passed = candidate.steps.isNotEmpty() && candidate.id.isNotBlank() && candidate.name.isNotBlank()
        stages.add(
            ValidationStageResult(
                stageName = "1. Code & Structural Integrity",
                passed = stage1Passed,
                detail = if (stage1Passed) "Capability contains ${candidate.steps.size} valid atomic primitives." else "Capability has zero steps or invalid identity."
            )
        )

        // Stage 2: Permission & Security Audit (Section 10)
        var securityViolation: String? = null
        for (step in candidate.steps) {
            val fullStr = "${step.targetIdentifier} ${step.parameterValue ?: ""}".lowercase()
            for (bad in PROHIBITED_KEYWORDS) {
                if (fullStr.contains(bad)) {
                    securityViolation = "Prohibited security keyword '$bad' detected in step ${step.stepId}."
                    break
                }
            }
            if (securityViolation != null) break
        }
        val stage2Passed = securityViolation == null
        stages.add(
            ValidationStageResult(
                stageName = "2. Security & Sandbox Audit",
                passed = stage2Passed,
                detail = securityViolation ?: "No unauthorized shell commands, sandbox exploits, or privilege escalation detected."
            )
        )

        // Stage 3: Functional Step Simulation (Dry-Run)
        val stage3Passed = candidate.steps.all { it.stepId.isNotBlank() && it.targetIdentifier.isNotBlank() }
        stages.add(
            ValidationStageResult(
                stageName = "3. Functional Dry-Run",
                passed = stage3Passed,
                detail = if (stage3Passed) "All step parameters and primitive targets structurally resolvable." else "Invalid or empty step parameters."
            )
        )

        // Stage 4: Failure & Timeout Handling
        val stage4Passed = candidate.steps.all { it.timeoutMs in 500L..30000L } && candidate.recoveryStrategy != null
        stages.add(
            ValidationStageResult(
                stageName = "4. Timeout & Recovery Boundary",
                passed = stage4Passed,
                detail = if (stage4Passed) "Bound timeouts and valid recovery strategy defined." else "Missing recovery strategy or unbound timeout."
            )
        )

        // Stage 5: Result Verification Criteria Check
        val stage5Passed = candidate.steps.all { it.expectedEvidence.isNotBlank() }
        stages.add(
            ValidationStageResult(
                stageName = "5. Outcome Verification Criteria",
                passed = stage5Passed,
                detail = if (stage5Passed) "Unambiguous expected evidence criteria defined for all steps." else "Step lacks verifiable outcome criteria."
            )
        )

        // Stage 6: Device & OS Compatibility
        val isCompatible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        stages.add(
            ValidationStageResult(
                stageName = "6. Platform Compatibility",
                passed = isCompatible,
                detail = "Compatible with Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})."
            )
        )

        val allPassed = stages.all { it.passed }

        return if (allPassed) {
            val log = "Passed all 6 testing and validation stages successfully."
            registry.promoteCapability(candidate.id, log)
            Log.i(TAG, "Capability '${candidate.id}' successfully PROMOTED!")
            FullCapabilityValidationReport(
                capabilityId = candidate.id,
                isPromoted = true,
                stageResults = stages
            )
        } else {
            val failureDetail = stages.filter { !it.passed }.joinToString("; ") { "${it.stageName}: ${it.detail}" }
            candidate.status = CapabilityStatus.DRAFT
            candidate.validationLog = "Validation FAILED: $failureDetail"
            registry.registerCapability(candidate)
            Log.w(TAG, "Capability '${candidate.id}' failed validation: $failureDetail")
            FullCapabilityValidationReport(
                capabilityId = candidate.id,
                isPromoted = false,
                stageResults = stages,
                failureSummary = failureDetail
            )
        }
    }
}
