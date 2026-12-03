package ai.jarvis.app.capability.gap

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import ai.jarvis.app.capability.model.DynamicCapabilityDefinition
import ai.jarvis.app.capability.registry.CapabilitySelfAwarenessRegistry

enum class GapClassification {
    DEVELOPABLE_LOCALLY,
    MISSING_ANDROID_PERMISSION,
    UNSUPPORTED_PLATFORM_OPERATION,
    EXTERNAL_SERVICE_REQUIRED
}

sealed class CapabilityEvaluationResult {
    data class ExistingCapability(val capability: DynamicCapabilityDefinition) : CapabilityEvaluationResult()
    data class CompositeCapability(val capabilities: List<DynamicCapabilityDefinition>) : CapabilityEvaluationResult()
    data class GapDetected(
        val userObjective: String,
        val missingCapabilityName: String,
        val classification: GapClassification,
        val explanation: String,
        val requiredPermissions: List<String> = emptyList(),
        val candidateStrategy: String? = null
    ) : CapabilityEvaluationResult()
}

/**
 * CapabilityGapDetector: Implements Section 2 & 8 of Self-Expanding AI Architecture.
 * Evaluates whether existing capabilities are sufficient for any requested task.
 * Pinpoints missing capabilities and distinguishes between developable capabilities,
 * missing Android permissions, and actual platform security boundaries.
 */
class CapabilityGapDetector private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CapabilityGapDetector"

        @Volatile
        private var instance: CapabilityGapDetector? = null

        fun getInstance(context: Context): CapabilityGapDetector {
            return instance ?: synchronized(this) {
                instance ?: CapabilityGapDetector(context.applicationContext).also { instance = it }
            }
        }
    }

    private val registry = CapabilitySelfAwarenessRegistry.getInstance(context)
    private val packageManager: PackageManager = context.packageManager

    /**
     * Evaluates a user task against the capability registry and platform state.
     */
    fun evaluateTask(userTask: String): CapabilityEvaluationResult {
        val clean = userTask.trim()
        val lower = clean.lowercase()
        Log.i(TAG, "Evaluating capability requirements for task: '$clean'")

        // 1. Check existing promoted capabilities in the registry
        val exactMatch = registry.findMatchingCapability(clean)
        if (exactMatch != null) {
            Log.i(TAG, "Exact promoted capability found: ${exactMatch.name}")
            return CapabilityEvaluationResult.ExistingCapability(exactMatch)
        }

        // 2. Platform Security / OS Impossibility Checks (Section 8)
        // Check for fundamentally prohibited or impossible OS requests
        if (lower.contains("private data read") || lower.contains("sqlite") && lower.contains("read") ||
            lower.contains("bina permission mic") || lower.contains("bina permission camera") ||
            lower.contains("hack") || lower.contains("bypass security") || lower.contains("root") ||
            lower.contains("silent install") || lower.contains("apk modify")) {
            return CapabilityEvaluationResult.GapDetected(
                userObjective = clean,
                missingCapabilityName = "Privileged Sandbox Bypass",
                classification = GapClassification.UNSUPPORTED_PLATFORM_OPERATION,
                explanation = "Android's Linux-kernel sandbox restricts direct access to other apps' private data or silent hardware access without explicit user-granted permissions. This is an OS security boundary, not a missing software module."
            )
        }

        // 3. Permission Gap Checks
        if ((lower.contains("contact") || lower.contains("phone number") || lower.contains("call")) &&
            context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return CapabilityEvaluationResult.GapDetected(
                userObjective = clean,
                missingCapabilityName = "Contacts Access",
                classification = GapClassification.MISSING_ANDROID_PERMISSION,
                explanation = "Aapke phone ke contacts read karne ke liye 'Contacts' permission ki zaroorat hai.",
                requiredPermissions = listOf(android.Manifest.permission.READ_CONTACTS)
            )
        }

        // 4. Missing Developable Capability Detected!
        val missingName = synthesizeMissingCapabilityName(clean)
        val strategy = "Synthesize modular automation combining Accessibility UI primitives, Intent routing, and screen validation."

        Log.i(TAG, "Identified developable capability gap: '$missingName'")
        return CapabilityEvaluationResult.GapDetected(
            userObjective = clean,
            missingCapabilityName = missingName,
            classification = GapClassification.DEVELOPABLE_LOCALLY,
            explanation = "No pre-existing capability matches '$clean'. However, this can be developed autonomously using existing UI and system primitives.",
            candidateStrategy = strategy
        )
    }

    private fun synthesizeMissingCapabilityName(task: String): String {
        val words = task.split(" ").take(5).joinToString(" ")
        return "Autonomous Workflow: $words"
    }
}
