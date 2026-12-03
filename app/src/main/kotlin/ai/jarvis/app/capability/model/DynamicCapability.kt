package ai.jarvis.app.capability.model

import org.json.JSONArray
import org.json.JSONObject

enum class CapabilityStatus {
    DRAFT,
    TESTING,
    VALIDATED,
    PROMOTED,
    DEPRECATED,
    BLOCKED
}

enum class CapabilityPrimitiveType {
    CLICK_NODE,
    TYPE_TEXT,
    SCROLL_WINDOW,
    WAIT_FOR_NODE,
    COORDINATE_TAP,
    SWIPE_GESTURE,
    LAUNCH_INTENT,
    MEDIA_QUERY,
    EXTRACT_DATA,
    WEB_WORKFLOW,
    NOTIFY_USER
}

data class RecoveryAction(
    val actionType: String, // "RETRY", "BACK_NAVIGATE", "CLOSE_DIALOG", "FALLBACK_STEP"
    val targetParam: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("actionType", actionType)
        put("targetParam", targetParam ?: "")
    }

    companion object {
        fun fromJson(json: JSONObject): RecoveryAction {
            return RecoveryAction(
                actionType = json.optString("actionType", "RETRY"),
                targetParam = json.optString("targetParam", "").takeIf { it.isNotBlank() }
            )
        }
    }
}

data class CapabilityPrimitiveStep(
    val stepId: String,
    val type: CapabilityPrimitiveType,
    val targetIdentifier: String,
    val parameterValue: String? = null,
    val expectedEvidence: String,
    val timeoutMs: Long = 5000L,
    val isOptional: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("stepId", stepId)
        put("type", type.name)
        put("targetIdentifier", targetIdentifier)
        put("parameterValue", parameterValue ?: "")
        put("expectedEvidence", expectedEvidence)
        put("timeoutMs", timeoutMs)
        put("isOptional", isOptional)
    }

    companion object {
        fun fromJson(json: JSONObject): CapabilityPrimitiveStep {
            return CapabilityPrimitiveStep(
                stepId = json.optString("stepId", "step_0"),
                type = runCatching { CapabilityPrimitiveType.valueOf(json.optString("type")) }.getOrDefault(CapabilityPrimitiveType.CLICK_NODE),
                targetIdentifier = json.optString("targetIdentifier", ""),
                parameterValue = json.optString("parameterValue", "").takeIf { it.isNotBlank() },
                expectedEvidence = json.optString("expectedEvidence", ""),
                timeoutMs = json.optLong("timeoutMs", 5000L),
                isOptional = json.optBoolean("isOptional", false)
            )
        }
    }
}

data class DynamicCapabilityDefinition(
    val id: String,
    val name: String,
    val purpose: String,
    val description: String,
    val category: String,
    var version: String = "1.0.0",
    var status: CapabilityStatus = CapabilityStatus.DRAFT,
    var reliabilityScore: Float = 1.0f,
    var successCount: Int = 0,
    var failureCount: Int = 0,
    val requiredPermissions: List<String> = emptyList(),
    val targetPackages: List<String> = emptyList(),
    val steps: List<CapabilityPrimitiveStep> = emptyList(),
    val recoveryStrategy: RecoveryAction? = null,
    val knownLimitations: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    var lastValidatedAt: Long = 0L,
    var lastUsedAt: Long = 0L,
    var validationLog: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("purpose", purpose)
        put("description", description)
        put("category", category)
        put("version", version)
        put("status", status.name)
        put("reliabilityScore", reliabilityScore.toDouble())
        put("successCount", successCount)
        put("failureCount", failureCount)
        put("requiredPermissions", JSONArray(requiredPermissions))
        put("targetPackages", JSONArray(targetPackages))
        val stepsArray = JSONArray()
        steps.forEach { stepsArray.put(it.toJson()) }
        put("steps", stepsArray)
        if (recoveryStrategy != null) {
            put("recoveryStrategy", recoveryStrategy.toJson())
        }
        put("knownLimitations", JSONArray(knownLimitations))
        put("createdAt", createdAt)
        put("lastValidatedAt", lastValidatedAt)
        put("lastUsedAt", lastUsedAt)
        put("validationLog", validationLog ?: "")
    }

    companion object {
        fun fromJson(json: JSONObject): DynamicCapabilityDefinition {
            val perms = mutableListOf<String>()
            val permsArr = json.optJSONArray("requiredPermissions")
            if (permsArr != null) {
                for (i in 0 until permsArr.length()) perms.add(permsArr.getString(i))
            }
            val pkgs = mutableListOf<String>()
            val pkgsArr = json.optJSONArray("targetPackages")
            if (pkgsArr != null) {
                for (i in 0 until pkgsArr.length()) pkgs.add(pkgsArr.getString(i))
            }
            val stepsList = mutableListOf<CapabilityPrimitiveStep>()
            val stepsArr = json.optJSONArray("steps")
            if (stepsArr != null) {
                for (i in 0 until stepsArr.length()) {
                    stepsList.add(CapabilityPrimitiveStep.fromJson(stepsArr.getJSONObject(i)))
                }
            }
            val limits = mutableListOf<String>()
            val limitsArr = json.optJSONArray("knownLimitations")
            if (limitsArr != null) {
                for (i in 0 until limitsArr.length()) limits.add(limitsArr.getString(i))
            }
            val recovery = if (json.has("recoveryStrategy")) {
                RecoveryAction.fromJson(json.getJSONObject("recoveryStrategy"))
            } else null

            return DynamicCapabilityDefinition(
                id = json.getString("id"),
                name = json.optString("name", "Unnamed Capability"),
                purpose = json.optString("purpose", ""),
                description = json.optString("description", ""),
                category = json.optString("category", "GENERAL"),
                version = json.optString("version", "1.0.0"),
                status = runCatching { CapabilityStatus.valueOf(json.optString("status")) }.getOrDefault(CapabilityStatus.DRAFT),
                reliabilityScore = json.optDouble("reliabilityScore", 1.0).toFloat(),
                successCount = json.optInt("successCount", 0),
                failureCount = json.optInt("failureCount", 0),
                requiredPermissions = perms,
                targetPackages = pkgs,
                steps = stepsList,
                recoveryStrategy = recovery,
                knownLimitations = limits,
                createdAt = json.optLong("createdAt", System.currentTimeMillis()),
                lastValidatedAt = json.optLong("lastValidatedAt", 0L),
                lastUsedAt = json.optLong("lastUsedAt", 0L),
                validationLog = json.optString("validationLog", "").takeIf { it.isNotBlank() }
            )
        }
    }
}
