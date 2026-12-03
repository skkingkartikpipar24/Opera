package ai.jarvis.app.agent.tool

import org.json.JSONObject

data class ParsedToolCall(
    val isToolCall: Boolean,
    val toolName: String? = null,
    val arguments: Map<String, Any?> = emptyMap(),
    val rawCall: String? = null,
    val thoughtOrMessage: String? = null
)

object ToolCallParser {

    private val jsonBlockRegex = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```", RegexOption.MULTILINE)
    private val rawJsonRegex = Regex("(\\{[\\s\\S]*\"tool\"\\s*:[\\s\\S]*?\\})", RegexOption.MULTILINE)

    fun parse(response: String): ParsedToolCall {
        val trimmed = response.trim()

        // 1. Check for markdown code blocks first
        val blockMatch = jsonBlockRegex.find(trimmed)
        if (blockMatch != null) {
            val jsonCandidate = blockMatch.groupValues[1]
            val parsed = tryParseJsonTool(jsonCandidate)
            if (parsed != null) {
                val thought = trimmed.replace(blockMatch.value, "").trim()
                return ParsedToolCall(
                    isToolCall = true,
                    toolName = parsed.first,
                    arguments = parsed.second,
                    rawCall = jsonCandidate,
                    thoughtOrMessage = thought.ifBlank { null }
                )
            }
        }

        // 2. Check for raw JSON object with "tool" key
        val rawMatch = rawJsonRegex.find(trimmed)
        if (rawMatch != null) {
            val jsonCandidate = rawMatch.groupValues[1]
            val parsed = tryParseJsonTool(jsonCandidate)
            if (parsed != null) {
                val thought = trimmed.replace(rawMatch.value, "").trim()
                return ParsedToolCall(
                    isToolCall = true,
                    toolName = parsed.first,
                    arguments = parsed.second,
                    rawCall = jsonCandidate,
                    thoughtOrMessage = thought.ifBlank { null }
                )
            }
        }

        // 3. Try parsing entire response as JSON
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            val parsed = tryParseJsonTool(trimmed)
            if (parsed != null) {
                return ParsedToolCall(
                    isToolCall = true,
                    toolName = parsed.first,
                    arguments = parsed.second,
                    rawCall = trimmed,
                    thoughtOrMessage = null
                )
            }
        }

        // No tool call detected, standard conversational response
        return ParsedToolCall(
            isToolCall = false,
            thoughtOrMessage = trimmed
        )
    }

    private fun tryParseJsonTool(jsonStr: String): Pair<String, Map<String, Any?>>? {
        return try {
            val obj = JSONObject(jsonStr)
            if (!obj.has("tool")) return null
            val toolName = obj.getString("tool").trim()
            val argumentsMap = mutableMapOf<String, Any?>()

            if (obj.has("arguments")) {
                val argsObj = obj.optJSONObject("arguments")
                if (argsObj != null) {
                    val keys = argsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        argumentsMap[key] = argsObj.get(key)
                    }
                }
            }

            Pair(toolName, argumentsMap)
        } catch (_: Exception) {
            null
        }
    }
}
