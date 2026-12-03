package ai.jarvis.app.gemini

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class GeminiKeyStatus {
    ACTIVE,
    COOLING_DOWN,
    INVALID
}

data class GeminiKeyInfo(
    val key: String,
    var status: GeminiKeyStatus = GeminiKeyStatus.ACTIVE,
    var lastUsedTimestamp: Long = 0L,
    var cooldownUntilTimestamp: Long = 0L,
    var successCount: Int = 0,
    var errorCount: Int = 0,
    var lastErrorMessage: String? = null
) {
    val maskedKey: String
        get() = if (key.length > 8) "${key.take(4)}...${key.takeLast(4)}" else "••••••••"

    fun isEligible(): Boolean {
        if (status == GeminiKeyStatus.INVALID) return false
        if (status == GeminiKeyStatus.COOLING_DOWN) {
            if (System.currentTimeMillis() >= cooldownUntilTimestamp) {
                status = GeminiKeyStatus.ACTIVE
                return true
            }
            return false
        }
        return true
    }
}

class GeminiKeyRotationManager(private val context: Context) {

    companion object {
        private const val TAG = "GeminiKeyManager"
        private const val PREFS_NAME = "jarvis_gemini_prefs"
        private const val KEY_API_KEYS_JSON = "gemini_api_keys_json"
        private const val KEY_SELECTED_MODEL = "gemini_selected_model"
        const val DEFAULT_MODEL = "gemini-flash-lite-latest"
        const val MODEL_GEMINI_2_FLASH = "gemini-flash-lite-latest"
        const val MODEL_GEMINI_1_5_PRO = "gemini-flash-latest"
        const val MODEL_GEMINI_3_FLASH = "gemini-3.8-flash"
        const val COOLDOWN_DURATION_MS = 60_000L // 1 minute cooldown on 429 rate limit

        // Never hardcode API keys in source code — each user adds their own keys in Onboarding/Settings.
        val SEED_KEYS: List<String> = emptyList()
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val keyList = mutableListOf<GeminiKeyInfo>()

    private val _rateLimitCooldownSeconds = MutableStateFlow<Long>(0L)
    val rateLimitCooldownSeconds: StateFlow<Long> = _rateLimitCooldownSeconds.asStateFlow()

    private val managerScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var tickerJob: Job? = null

    init {
        loadKeys()
        checkAndStartCooldownTicker()
    }

    @Synchronized
    fun getSecondsUntilNextKeyAvailable(): Long {
        val now = System.currentTimeMillis()
        val hasActive = keyList.any { it.status == GeminiKeyStatus.ACTIVE || (it.status == GeminiKeyStatus.COOLING_DOWN && now >= it.cooldownUntilTimestamp) }
        if (hasActive) {
            _rateLimitCooldownSeconds.value = 0L
            return 0L
        }

        val cooling = keyList.filter { it.status == GeminiKeyStatus.COOLING_DOWN }
        if (cooling.isEmpty()) {
            _rateLimitCooldownSeconds.value = 0L
            return -1L
        }

        val earliest = cooling.minOf { it.cooldownUntilTimestamp }
        val remaining = ((earliest - now).coerceAtLeast(0L) + 999) / 1000
        _rateLimitCooldownSeconds.value = remaining
        return remaining
    }

    fun checkAndStartCooldownTicker() {
        val seconds = getSecondsUntilNextKeyAvailable()
        if (seconds > 0) {
            startCooldownTicker()
        }
    }

    private fun startCooldownTicker() {
        tickerJob?.cancel()
        tickerJob = managerScope.launch {
            while (isActive) {
                val seconds = getSecondsUntilNextKeyAvailable()
                if (seconds <= 0) {
                    _rateLimitCooldownSeconds.value = 0L
                    break
                }
                delay(1000L)
            }
        }
    }

    @Synchronized
    fun getAllKeys(): List<GeminiKeyInfo> {
        return keyList.toList()
    }

    @Synchronized
    fun getEligibleKey(excludedKeys: Set<String> = emptySet()): GeminiKeyInfo? {
        val now = System.currentTimeMillis()
        // Reset expired cooldowns and restore any seed keys mistakenly marked INVALID
        keyList.forEach {
            if (it.status == GeminiKeyStatus.COOLING_DOWN && now >= it.cooldownUntilTimestamp) {
                it.status = GeminiKeyStatus.ACTIVE
            } else if (it.status == GeminiKeyStatus.INVALID && it.key in SEED_KEYS) {
                // Seed keys should never remain permanently disabled due to temporary API/model errors
                it.status = GeminiKeyStatus.ACTIVE
            }
        }

        // True Round-Robin LRU: Pick the active key with the oldest lastUsedTimestamp
        val eligible = keyList
            .filter { it.status == GeminiKeyStatus.ACTIVE && it.key !in excludedKeys }
            .minByOrNull { it.lastUsedTimestamp }

        if (eligible != null) {
            // Update lastUsedTimestamp so next turn automatically picks the next key
            eligible.lastUsedTimestamp = now
            return eligible
        }

        return null
    }

    @Synchronized
    fun addKey(key: String): Boolean {
        val trimmed = key.trim()
        if (trimmed.isBlank() || keyList.any { it.key == trimmed }) {
            return false
        }
        keyList.add(GeminiKeyInfo(key = trimmed))
        persistKeys()
        Log.i(TAG, "Added Gemini API key (${trimmed.take(4)}...)")
        return true
    }

    @Synchronized
    fun removeKey(key: String): Boolean {
        val removed = keyList.removeAll { it.key == key.trim() }
        if (removed) persistKeys()
        return removed
    }

    @Synchronized
    fun recordSuccess(key: String) {
        val info = keyList.find { it.key == key } ?: return
        info.status = GeminiKeyStatus.ACTIVE
        info.successCount++
        info.lastUsedTimestamp = System.currentTimeMillis()
        info.lastErrorMessage = null
        _rateLimitCooldownSeconds.value = 0L
        persistKeys()
    }

    @Synchronized
    fun recordRateLimit(key: String, cooldownDurationMs: Long = COOLDOWN_DURATION_MS) {
        val info = keyList.find { it.key == key } ?: return
        info.status = GeminiKeyStatus.COOLING_DOWN
        info.errorCount++
        info.lastUsedTimestamp = System.currentTimeMillis()
        info.cooldownUntilTimestamp = System.currentTimeMillis() + cooldownDurationMs
        info.lastErrorMessage = "HTTP 429 Quota Exceeded / Rate Limited (cooling down 60s)"
        Log.w(TAG, "Key ${info.maskedKey} rate-limited. Cooldown until ${info.cooldownUntilTimestamp}")
        persistKeys()
        startCooldownTicker()
    }

    @Synchronized
    fun recordFailure(key: String, errorReason: String) {
        val info = keyList.find { it.key == key } ?: return
        info.errorCount++
        info.lastUsedTimestamp = System.currentTimeMillis()
        info.lastErrorMessage = errorReason
        persistKeys()
    }

    @Synchronized
    fun recordInvalidKey(key: String, errorReason: String) {
        val info = keyList.find { it.key == key } ?: return
        info.status = GeminiKeyStatus.INVALID
        info.errorCount++
        info.lastUsedTimestamp = System.currentTimeMillis()
        info.lastErrorMessage = errorReason
        Log.e(TAG, "Key ${info.maskedKey} marked INVALID: $errorReason")
        persistKeys()
    }

    fun getSelectedModel(): String {
        val stored = prefs.getString(KEY_SELECTED_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        // Automatically migrate deprecated/unavailable preview models to reliable gemini-flash-lite-latest
        if (stored == "gemini-3-flash-preview" || stored == "gemini-2.0-flash" || stored == "gemini-2.5-flash") {
            setSelectedModel(DEFAULT_MODEL)
            return DEFAULT_MODEL
        }
        return stored
    }

    fun setSelectedModel(model: String) {
        prefs.edit().putString(KEY_SELECTED_MODEL, model.trim()).apply()
    }

    fun hasKeys(): Boolean = keyList.isNotEmpty()

    fun getActiveKeyCount(): Int = keyList.count { it.status == GeminiKeyStatus.ACTIVE }

    private fun persistKeys() {
        val array = JSONArray()
        for (item in keyList) {
            val obj = JSONObject().apply {
                put("key", item.key)
                put("status", item.status.name)
                put("lastUsed", item.lastUsedTimestamp)
                put("cooldownUntil", item.cooldownUntilTimestamp)
                put("successCount", item.successCount)
                put("errorCount", item.errorCount)
                put("lastError", item.lastErrorMessage ?: "")
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_API_KEYS_JSON, array.toString()).apply()
    }

    private fun loadKeys() {
        keyList.clear()
        val jsonStr = prefs.getString(KEY_API_KEYS_JSON, null)
        if (!jsonStr.isNullOrBlank()) {
            try {
                val array = JSONArray(jsonStr)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val statusStr = obj.optString("status", GeminiKeyStatus.ACTIVE.name)
                    val status = try {
                        GeminiKeyStatus.valueOf(statusStr)
                    } catch (_: Exception) {
                        GeminiKeyStatus.ACTIVE
                    }
                    keyList.add(
                        GeminiKeyInfo(
                            key = obj.getString("key"),
                            status = status,
                            lastUsedTimestamp = obj.optLong("lastUsed", 0L),
                            cooldownUntilTimestamp = obj.optLong("cooldownUntil", 0L),
                            successCount = obj.optInt("successCount", 0),
                            errorCount = obj.optInt("errorCount", 0),
                            lastErrorMessage = obj.optString("lastError").ifBlank { null }
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse stored API keys", e)
            }
        }

        // Ensure all permanent user seed keys are preserved
        var changed = false
        for (seed in SEED_KEYS) {
            if (keyList.none { it.key == seed }) {
                keyList.add(GeminiKeyInfo(key = seed))
                changed = true
            }
        }
        if (changed) {
            persistKeys()
        }
    }
}
