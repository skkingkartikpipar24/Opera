package ai.jarvis.app.agent.policy

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class AuditLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val toolName: String,
    val argumentsJson: String,
    val decision: PolicyDecisionType,
    val riskLevel: String,
    val reason: String?,
    val executedSuccessfully: Boolean? = null,
    val executionResultSummary: String? = null
) {
    val formattedTime: String
        get() = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}

class PermissionAuditLogger(private val context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_audit_log", Context.MODE_PRIVATE)
    private val _auditLogs = MutableStateFlow<List<AuditLogEntry>>(emptyList())
    val auditLogs: StateFlow<List<AuditLogEntry>> = _auditLogs.asStateFlow()

    init {
        loadPersistedLogs()
    }

    private fun loadPersistedLogs() {
        val rawJson = prefs.getString("audit_entries", null) ?: return
        try {
            val jsonArray = JSONArray(rawJson)
            val list = mutableListOf<AuditLogEntry>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    AuditLogEntry(
                        id = obj.getString("id"),
                        timestamp = obj.getLong("timestamp"),
                        toolName = obj.getString("toolName"),
                        argumentsJson = obj.getString("argumentsJson"),
                        decision = PolicyDecisionType.valueOf(obj.getString("decision")),
                        riskLevel = obj.getString("riskLevel"),
                        reason = obj.optString("reason", null),
                        executedSuccessfully = if (obj.has("executedSuccessfully")) obj.getBoolean("executedSuccessfully") else null,
                        executionResultSummary = obj.optString("executionResultSummary", null)
                    )
                )
            }
            _auditLogs.value = list
        } catch (_: Exception) {
            _auditLogs.value = emptyList()
        }
    }

    private fun persistLogs(logs: List<AuditLogEntry>) {
        try {
            val jsonArray = JSONArray()
            // Keep max last 100 entries
            val trimmed = logs.takeLast(100)
            for (entry in trimmed) {
                val obj = JSONObject().apply {
                    put("id", entry.id)
                    put("timestamp", entry.timestamp)
                    put("toolName", entry.toolName)
                    put("argumentsJson", entry.argumentsJson)
                    put("decision", entry.decision.name)
                    put("riskLevel", entry.riskLevel)
                    if (entry.reason != null) put("reason", entry.reason)
                    if (entry.executedSuccessfully != null) put("executedSuccessfully", entry.executedSuccessfully)
                    if (entry.executionResultSummary != null) put("executionResultSummary", entry.executionResultSummary)
                }
                jsonArray.put(obj)
            }
            prefs.edit().putString("audit_entries", jsonArray.toString()).apply()
        } catch (_: Exception) {}
    }

    fun recordEvaluation(
        toolName: String,
        arguments: Map<String, Any?>,
        evaluation: PolicyEvaluationResult
    ): AuditLogEntry {
        val entry = AuditLogEntry(
            toolName = toolName,
            argumentsJson = JSONObject(arguments).toString(),
            decision = evaluation.decision,
            riskLevel = evaluation.riskLevel.name,
            reason = evaluation.rejectionReason ?: evaluation.confirmationMessage
        )
        val updated = _auditLogs.value + entry
        _auditLogs.value = updated
        persistLogs(updated)
        return entry
    }

    fun updateExecutionResult(
        entryId: String,
        success: Boolean,
        summary: String
    ) {
        val updated = _auditLogs.value.map { entry ->
            if (entry.id == entryId) {
                entry.copy(
                    executedSuccessfully = success,
                    executionResultSummary = summary
                )
            } else {
                entry
            }
        }
        _auditLogs.value = updated
        persistLogs(updated)
    }

    fun clearAuditLogs() {
        _auditLogs.value = emptyList()
        prefs.edit().remove("audit_entries").apply()
    }
}
