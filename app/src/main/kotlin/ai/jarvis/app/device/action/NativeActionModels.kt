package ai.jarvis.app.device.action

/**
 * Standard action verification states required by Prompt Section 11.
 */
enum class NativeActionStatus {
    ACTION_RESOLVED,
    ACTION_STARTED,
    ACTION_SUCCESS_VERIFIED,
    ACTION_FAILED,
    ACTION_BLOCKED,
    ACTION_PERMISSION_REQUIRED,
    ACTION_AMBIGUOUS,
    ACTION_UNVERIFIED
}

/**
 * Represents a concrete native Android action definition.
 */
data class NativeActionDefinition(
    val actionId: String,
    val displayName: String,
    val description: String,
    val requiredInputs: List<String>,
    val requiredPermissions: List<String>,
    val executionApi: String,
    val riskClassification: String,
    val expectedOutput: String,
    val verificationMethod: String,
    val failureHandling: String
)

/**
 * Result of executing a native Android action.
 */
data class NativeActionResult(
    val actionId: String,
    val status: NativeActionStatus,
    val targetPackage: String? = null,
    val targetComponent: String? = null,
    val executionApi: String,
    val message: String,
    val data: Map<String, Any?> = emptyMap(),
    val error: String? = null,
    val verificationDurationMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
) {
    val isSuccessful: Boolean get() = (status == NativeActionStatus.ACTION_SUCCESS_VERIFIED)
}
