package ai.jarvis.app.selfdev

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * Validated strategy record stored in the Self-Development knowledge base.
 */
data class ValidatedStrategy(
    val strategyId: String,
    val targetDomain: String,         // e.g. "com.opera.browser", "web_search", "whatsapp_chat"
    val failurePattern: String,       // e.g. "search_bar_not_clickable", "transition_timeout"
    val correctiveAction: String,     // e.g. "fallback_to_intent_view", "scroll_and_retry"
    val successRate: Float,
    val verificationCount: Int,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * ExecutionStrategyKnowledgeBase: Stores and persists learned improvements to prevent
 * repeating past automation failures.
 * Fulfills Section 10 of Master Engineering Prompt.
 */
class ExecutionStrategyKnowledgeBase private constructor(context: Context) {

    companion object {
        private const val PREFS_NAME = "jarvis_execution_strategies"
        private const val KEY_STRATEGIES = "stored_strategies"

        @Volatile
        private var instance: ExecutionStrategyKnowledgeBase? = null

        fun getInstance(context: Context): ExecutionStrategyKnowledgeBase {
            return instance ?: synchronized(this) {
                instance ?: ExecutionStrategyKnowledgeBase(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val strategies = mutableMapOf<String, ValidatedStrategy>()

    init {
        loadStrategies()
    }

    private fun loadStrategies() {
        try {
            val jsonStr = prefs.getString(KEY_STRATEGIES, null) ?: return
            val jsonArray = JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val strategy = ValidatedStrategy(
                    strategyId = obj.getString("strategyId"),
                    targetDomain = obj.getString("targetDomain"),
                    failurePattern = obj.getString("failurePattern"),
                    correctiveAction = obj.getString("correctiveAction"),
                    successRate = obj.getDouble("successRate").toFloat(),
                    verificationCount = obj.getInt("verificationCount"),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                )
                strategies["${strategy.targetDomain}_${strategy.failurePattern}"] = strategy
            }
        } catch (e: Exception) {
            Log.w("StrategyKnowledgeBase", "Error loading strategies: ${e.message}")
        }
    }

    fun saveStrategy(strategy: ValidatedStrategy) {
        val key = "${strategy.targetDomain}_${strategy.failurePattern}"
        strategies[key] = strategy
        persist()
        Log.i("StrategyKnowledgeBase", "Persisted learned strategy for '$key': ${strategy.correctiveAction} (success: ${strategy.successRate})")
    }

    fun findAlternativeStrategy(domain: String, failurePattern: String): ValidatedStrategy? {
        val key = "${domain}_${failurePattern}"
        return strategies[key] ?: strategies.values.firstOrNull { it.failurePattern == failurePattern }
    }

    private fun persist() {
        try {
            val jsonArray = JSONArray()
            for (s in strategies.values) {
                val obj = JSONObject().apply {
                    put("strategyId", s.strategyId)
                    put("targetDomain", s.targetDomain)
                    put("failurePattern", s.failurePattern)
                    put("correctiveAction", s.correctiveAction)
                    put("successRate", s.successRate.toDouble())
                    put("verificationCount", s.verificationCount)
                    put("timestamp", s.timestamp)
                }
                jsonArray.put(obj)
            }
            prefs.edit().putString(KEY_STRATEGIES, jsonArray.toString()).apply()
        } catch (e: Exception) {
            Log.e("StrategyKnowledgeBase", "Error persisting strategies", e)
        }
    }

    fun getAllStrategies(): List<ValidatedStrategy> = strategies.values.toList()
}
