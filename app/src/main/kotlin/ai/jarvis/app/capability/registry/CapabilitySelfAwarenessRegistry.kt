package ai.jarvis.app.capability.registry

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import ai.jarvis.app.capability.model.CapabilityPrimitiveStep
import ai.jarvis.app.capability.model.CapabilityPrimitiveType
import ai.jarvis.app.capability.model.CapabilityStatus
import ai.jarvis.app.capability.model.DynamicCapabilityDefinition
import ai.jarvis.app.capability.model.RecoveryAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * CapabilitySelfAwarenessRegistry: Implements Section 1 & 5 of Self-Expanding AI Architecture.
 * Maintains persistent awareness of what JARVIS can do, what is partially implemented,
 * what is missing, reliability metrics, and version history.
 */
class CapabilitySelfAwarenessRegistry private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CapabilityRegistry"
        private const val PREFS_NAME = "jarvis_dynamic_capabilities_v1"
        private const val KEY_CAPABILITIES_JSON = "all_registered_capabilities"

        @Volatile
        private var instance: CapabilitySelfAwarenessRegistry? = null

        fun getInstance(context: Context): CapabilitySelfAwarenessRegistry {
            return instance ?: synchronized(this) {
                instance ?: CapabilitySelfAwarenessRegistry(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val capabilitiesMap = ConcurrentHashMap<String, DynamicCapabilityDefinition>()

    private val _capabilitiesFlow = MutableStateFlow<List<DynamicCapabilityDefinition>>(emptyList())
    val capabilitiesFlow: StateFlow<List<DynamicCapabilityDefinition>> = _capabilitiesFlow.asStateFlow()

    init {
        loadPersistedCapabilities()
        if (capabilitiesMap.isEmpty()) {
            seedBuiltInCapabilities()
        }
        refreshFlow()
    }

    /**
     * Returns only VALIDATED and PROMOTED capabilities suitable for normal user execution.
     * Enforces Section 7 (Development and Execution Separation).
     */
    fun getPromotedCapabilities(): List<DynamicCapabilityDefinition> {
        return capabilitiesMap.values.filter { it.status == CapabilityStatus.PROMOTED && it.reliabilityScore >= 0.5f }
    }

    /**
     * Returns all capabilities including DRAFT, TESTING, and BLOCKED for the Development Engine.
     */
    fun getAllCapabilities(): List<DynamicCapabilityDefinition> {
        return capabilitiesMap.values.toList()
    }

    fun getCapability(id: String): DynamicCapabilityDefinition? {
        return capabilitiesMap[id]
    }

    /**
     * Discovers if a matching validated capability exists for a user task.
     */
    fun findMatchingCapability(taskPrompt: String): DynamicCapabilityDefinition? {
        val lower = taskPrompt.lowercase().trim()
        val promoted = getPromotedCapabilities()

        // 1. Direct tag / keyword match in purpose or description
        for (cap in promoted) {
            val words = cap.purpose.lowercase().split(" ") + cap.name.lowercase().split(" ")
            val matches = words.count { it.length > 3 && lower.contains(it) }
            if (matches >= 2 || lower.contains(cap.id.lowercase())) {
                Log.i(TAG, "Found matching capability: ${cap.name} (${cap.id}) with reliability ${cap.reliabilityScore}")
                return cap
            }
        }

        // 2. Target package match if app is explicitly specified
        for (cap in promoted) {
            for (pkg in cap.targetPackages) {
                if (lower.contains(pkg.lowercase()) || lower.contains(cap.category.lowercase())) {
                    return cap
                }
            }
        }

        return null
    }

    /**
     * Registers a new or updated capability definition into the persistent registry.
     */
    fun registerCapability(capability: DynamicCapabilityDefinition) {
        capabilitiesMap[capability.id] = capability
        persistCapabilities()
        refreshFlow()
        Log.i(TAG, "Registered capability '${capability.name}' [${capability.id}] (Status: ${capability.status}, Version: ${capability.version})")
    }

    /**
     * Promotes a capability to PROMOTED status after passing testing and validation.
     */
    fun promoteCapability(id: String, validationLog: String = "All 6 validation gates passed successfully.") {
        val existing = capabilitiesMap[id] ?: return
        existing.status = CapabilityStatus.PROMOTED
        existing.lastValidatedAt = System.currentTimeMillis()
        existing.validationLog = validationLog
        registerCapability(existing)
        Log.i(TAG, "Successfully PROMOTED capability '$id' to runtime execution engine!")
    }

    /**
     * Records execution outcome and dynamically updates the reliability score.
     */
    fun recordExecutionOutcome(id: String, isSuccess: Boolean, errorMessage: String? = null) {
        val cap = capabilitiesMap[id] ?: return
        if (isSuccess) {
            cap.successCount++
        } else {
            cap.failureCount++
            Log.w(TAG, "Recorded execution failure for capability '$id': $errorMessage")
        }
        val total = cap.successCount + cap.failureCount
        cap.reliabilityScore = if (total > 0) cap.successCount.toFloat() / total.toFloat() else 1.0f
        cap.lastUsedAt = System.currentTimeMillis()

        // If reliability drops severely below threshold, downgrade to TESTING for re-development
        if (total >= 4 && cap.reliabilityScore < 0.4f && cap.status == CapabilityStatus.PROMOTED) {
            cap.status = CapabilityStatus.TESTING
            Log.w(TAG, "Capability '$id' reliability dropped to ${cap.reliabilityScore}. Downgraded to TESTING for improvement.")
        }

        registerCapability(cap)
    }

    private fun refreshFlow() {
        _capabilitiesFlow.value = capabilitiesMap.values.toList()
    }

    private fun persistCapabilities() {
        val rootJson = JSONObject()
        for ((id, cap) in capabilitiesMap) {
            rootJson.put(id, cap.toJson())
        }
        prefs.edit().putString(KEY_CAPABILITIES_JSON, rootJson.toString()).apply()
    }

    private fun loadPersistedCapabilities() {
        val raw = prefs.getString(KEY_CAPABILITIES_JSON, null) ?: return
        try {
            val rootJson = JSONObject(raw)
            val keys = rootJson.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val capJson = rootJson.getJSONObject(id)
                val cap = DynamicCapabilityDefinition.fromJson(capJson)
                capabilitiesMap[id] = cap
            }
            Log.i(TAG, "Loaded ${capabilitiesMap.size} persisted capabilities from storage.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed loading capabilities from storage", e)
        }
    }

    private fun seedBuiltInCapabilities() {
        Log.i(TAG, "Seeding built-in foundation capabilities into registry...")

        // 1. YouTube Search & Play
        registerCapability(
            DynamicCapabilityDefinition(
                id = "cap_youtube_search_play",
                name = "YouTube Search & Play",
                purpose = "Search and stream video or music on YouTube",
                description = "Launches YouTube with an explicit search query and automatically plays requested media.",
                category = "MEDIA",
                version = "1.0.0",
                status = CapabilityStatus.PROMOTED,
                reliabilityScore = 1.0f,
                targetPackages = listOf("com.google.android.youtube"),
                steps = listOf(
                    CapabilityPrimitiveStep("s1", CapabilityPrimitiveType.LAUNCH_INTENT, "com.google.android.youtube", null, "YouTube foregrounded"),
                    CapabilityPrimitiveStep("s2", CapabilityPrimitiveType.WAIT_FOR_NODE, "Search", null, "Search bar present"),
                    CapabilityPrimitiveStep("s3", CapabilityPrimitiveType.CLICK_NODE, "Search", null, "Search opened")
                ),
                recoveryStrategy = RecoveryAction("RETRY")
            )
        )

        // 2. Camera Flashlight SOS / Strobe
        registerCapability(
            DynamicCapabilityDefinition(
                id = "cap_flashlight_strobe",
                name = "Camera Flashlight Control",
                purpose = "Toggle device LED flashlight or torch for illumination",
                description = "Controls hardware camera flash directly via native device action engine.",
                category = "HARDWARE",
                version = "1.0.0",
                status = CapabilityStatus.PROMOTED,
                reliabilityScore = 1.0f,
                requiredPermissions = listOf("android.permission.CAMERA"),
                steps = listOf(
                    CapabilityPrimitiveStep("s1", CapabilityPrimitiveType.LAUNCH_INTENT, "ai.jarvis.app.FLASHLIGHT_TOGGLE", "true", "Flashlight activated")
                )
            )
        )

        // 3. Web Research & Summary
        registerCapability(
            DynamicCapabilityDefinition(
                id = "cap_web_search_research",
                name = "Web Research & Browser Workflow",
                purpose = "Perform research or browse websites using Chrome or Opera",
                description = "Navigates to search engines or websites, captures summary data, and displays results.",
                category = "BROWSER",
                version = "1.0.0",
                status = CapabilityStatus.PROMOTED,
                reliabilityScore = 0.95f,
                targetPackages = listOf("com.android.chrome", "com.opera.browser"),
                steps = listOf(
                    CapabilityPrimitiveStep("s1", CapabilityPrimitiveType.WEB_WORKFLOW, "https://www.google.com", null, "Webpage rendered")
                )
            )
        )
    }
}
