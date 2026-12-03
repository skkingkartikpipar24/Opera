package ai.jarvis.app.gemini

import android.content.Context
import android.util.Log
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.data.local.entity.MessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

sealed class GeminiStreamEvent {
    data class TextChunk(val text: String) : GeminiStreamEvent()
    data class ToolCall(val name: String, val arguments: Map<String, Any?>) : GeminiStreamEvent()
    data class Completed(val fullText: String, val toolCall: ToolCall? = null) : GeminiStreamEvent()
    data class Error(val message: String, val isRateLimit: Boolean = false) : GeminiStreamEvent()
}

class GeminiApiClient(
    private val context: Context,
    val keyManager: GeminiKeyRotationManager = GeminiKeyRotationManager(context),
    private val toolRegistry: ToolRegistry? = null
) {

    companion object {
        private const val TAG = "GeminiApiClient"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val MAX_RETRIES = 3
    }

    /**
     * Streams conversation response from Gemini with automatic key rotation, multimodal media support, and bounded retries.
     */
    fun streamResponse(
        userMessage: String,
        history: List<MessageEntity>,
        systemPrompt: String,
        includeTools: Boolean = true,
        mediaItems: List<GeminiMediaItem>? = null,
        overrideModel: String? = null
    ): Flow<GeminiStreamEvent> = flow {
        var attempts = 0
        var success = false
        val attemptedKeysInThisTurn = mutableSetOf<String>()
        val totalKeys = keyManager.getAllKeys().size
        val maxAttempts = if (totalKeys > 0) maxOf(3, totalKeys) else 3

        while (attempts < maxAttempts && !success) {
            attempts++
            val keyInfo = keyManager.getEligibleKey(excludedKeys = attemptedKeysInThisTurn)
            if (keyInfo == null) {
                // If keys are cooling down, emit cooldown message, else no key
                val cooldownSeconds = keyManager.getSecondsUntilNextKeyAvailable()
                if (cooldownSeconds > 0) {
                    emit(GeminiStreamEvent.Error("Sabhi Gemini API keys ki limit reach ho chuki hai. Agli key $cooldownSeconds seconds mein available hogi ⏳"))
                } else {
                    emit(GeminiStreamEvent.Error("No active Gemini API key configured. Please add an API key in System Settings."))
                }
                return@flow
            }

            val currentKey = keyInfo.key
            attemptedKeysInThisTurn.add(currentKey)
            val currentModel = overrideModel?.takeIf { it.isNotBlank() } ?: keyManager.getSelectedModel()
            Log.i(TAG, "Attempt $attempts using key ${keyInfo.maskedKey} on model $currentModel")

            var connection: HttpURLConnection? = null
            val fullTextBuilder = StringBuilder()
            var detectedToolCall: GeminiStreamEvent.ToolCall? = null

            try {
                val endpoint = "$BASE_URL/$currentModel:streamGenerateContent?alt=sse&key=$currentKey"
                val url = URL(endpoint)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    doInput = true
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }

                // Build Gemini JSON Request Payload
                val requestPayload = JSONObject()

                // 1. System Instruction
                val systemInstructionObj = JSONObject().apply {
                    val parts = JSONArray().apply {
                        put(JSONObject().apply { put("text", systemPrompt) })
                    }
                    put("parts", parts)
                }
                requestPayload.put("system_instruction", systemInstructionObj)

                // 2. Conversation History + Current Input
                val contentsArray = JSONArray()
                val recentMessages = history.filter { it.content.isNotBlank() }.takeLast(30)
                for (msg in recentMessages) {
                    val role = if (msg.isUser) "user" else "model"
                    val contentObj = JSONObject().apply {
                        put("role", role)
                        val parts = JSONArray().apply {
                            put(JSONObject().apply { put("text", msg.content.trim()) })
                        }
                        put("parts", parts)
                    }
                    contentsArray.put(contentObj)
                }

                // Add current user message (with Multimodal inline_data if media is attached)
                val userContentObj = JSONObject().apply {
                    put("role", "user")
                    val parts = JSONArray().apply {
                        mediaItems?.forEach { media ->
                            put(JSONObject().apply {
                                put("inline_data", JSONObject().apply {
                                    put("mime_type", media.mimeType)
                                    put("data", media.base64Data)
                                })
                            })
                        }
                        val textPrompt = userMessage.trim().ifBlank {
                            if (!mediaItems.isNullOrEmpty()) "Please examine and describe this attached media in detail." else ""
                        }
                        if (textPrompt.isNotEmpty()) {
                            put(JSONObject().apply { put("text", textPrompt) })
                        }
                    }
                    put("parts", parts)
                }
                contentsArray.put(userContentObj)
                requestPayload.put("contents", contentsArray)

                // 3. Generation Config
                val genConfig = JSONObject().apply {
                    put("temperature", 0.7)
                    put("topP", 0.95)
                    put("maxOutputTokens", 2048)
                }
                requestPayload.put("generationConfig", genConfig)

                // 4. Tools (Function Calling)
                if (includeTools && toolRegistry != null) {
                    val toolsJson = GeminiToolConverter.buildToolsJson(toolRegistry)
                    if (toolsJson.length() > 0) {
                        requestPayload.put("tools", toolsJson)
                    }
                }

                // Send Payload
                val bodyBytes = requestPayload.toString().toByteArray(Charsets.UTF_8)
                connection.outputStream.use { os ->
                    os.write(bodyBytes)
                    os.flush()
                }

                val responseCode = connection.responseCode
                Log.d(TAG, "Gemini HTTP response code: $responseCode")

                if (responseCode in 200..299) {
                    // Successful streaming connection
                    keyManager.recordSuccess(currentKey)
                    success = true

                    val reader = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val currentLine = line ?: continue
                        if (currentLine.startsWith("data:")) {
                            val jsonData = currentLine.substring(5).trim()
                            if (jsonData.isBlank() || jsonData == "[DONE]") continue

                            try {
                                val json = JSONObject(jsonData)
                                val candidates = json.optJSONArray("candidates") ?: continue
                                if (candidates.length() == 0) continue

                                val firstCandidate = candidates.getJSONObject(0)
                                val content = firstCandidate.optJSONObject("content") ?: continue
                                val parts = content.optJSONArray("parts") ?: continue

                                for (p in 0 until parts.length()) {
                                    val part = parts.getJSONObject(p)

                                    // Check text
                                    if (part.has("text")) {
                                        val text = part.getString("text")
                                        if (text.isNotEmpty()) {
                                            fullTextBuilder.append(text)
                                            emit(GeminiStreamEvent.TextChunk(text))
                                        }
                                    }

                                    // Check function call
                                    if (part.has("functionCall")) {
                                        val fnCall = part.getJSONObject("functionCall")
                                        val name = fnCall.getString("name")
                                        val argsMap = mutableMapOf<String, Any?>()
                                        val argsObj = fnCall.optJSONObject("args")
                                        if (argsObj != null) {
                                            val keys = argsObj.keys()
                                            while (keys.hasNext()) {
                                                val k = keys.next()
                                                argsMap[k] = argsObj.get(k)
                                            }
                                        }
                                        val call = GeminiStreamEvent.ToolCall(name, argsMap)
                                        detectedToolCall = call
                                        emit(call)
                                    }
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Error parsing SSE chunk: ${e.message}")
                            }
                        }
                    }

                    emit(GeminiStreamEvent.Completed(fullTextBuilder.toString(), detectedToolCall))
                    return@flow

                } else if (responseCode == 429) {
                    // Rate limited or quota exhausted -> cooldown key and rotate
                    keyManager.recordRateLimit(currentKey)
                    Log.w(TAG, "Key ${keyInfo.maskedKey} hit 429 Rate Limit. Rotating to next key...")
                } else if (responseCode == 400 || responseCode == 403) {
                    // Check if invalid key or billing issue
                    val errBody = readErrorStream(connection)
                    if (errBody.contains("API_KEY_INVALID", ignoreCase = true) ||
                        errBody.contains("PERMISSION_DENIED", ignoreCase = true) ||
                        errBody.contains("not valid", ignoreCase = true) ||
                        errBody.contains("free tier is not available", ignoreCase = true) ||
                        errBody.contains("billing", ignoreCase = true)
                    ) {
                        keyManager.recordInvalidKey(currentKey, "Key Ineligible/Invalid (HTTP $responseCode)")
                        Log.e(TAG, "Key ${keyInfo.maskedKey} is ineligible. Rotating...")
                    } else {
                        Log.e(TAG, "Gemini client error $responseCode: $errBody")
                    }
                } else if (responseCode == 404) {
                    val errBody = readErrorStream(connection)
                    Log.w(TAG, "Model $currentModel returned 404 for key ${keyInfo.maskedKey}: $errBody")
                    keyManager.recordFailure(currentKey, "Model 404: $errBody")
                    if (currentModel != GeminiKeyRotationManager.DEFAULT_MODEL) {
                        keyManager.setSelectedModel(GeminiKeyRotationManager.DEFAULT_MODEL)
                    }
                } else {
                    val errBody = readErrorStream(connection)
                    keyManager.recordFailure(currentKey, "HTTP $responseCode: $errBody")
                    Log.e(TAG, "Gemini server error $responseCode: $errBody")
                }
            } catch (e: Exception) {
                keyManager.recordFailure(currentKey, e.message ?: "Network error")
                Log.e(TAG, "Exception contacting Gemini API: ${e.message}", e)
            } finally {
                connection?.disconnect()
            }
        }

        if (!success) {
            val cooldownSeconds = keyManager.getSecondsUntilNextKeyAvailable()
            val errorMsg = if (cooldownSeconds > 0) {
                "Sabhi Gemini API keys ki limit reach ho chuki hai. Agli key $cooldownSeconds seconds mein available hogi ⏳"
            } else {
                "Unable to reach Gemini API after $attempts attempts. Check your network or API keys in Settings."
            }
            emit(GeminiStreamEvent.Error(errorMsg))
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Synchronously generates complete response text from Gemini without tool calling.
     */
    suspend fun generateText(
        prompt: String,
        systemPrompt: String = "",
        history: List<MessageEntity> = emptyList()
    ): String {
        val full = StringBuilder()
        try {
            streamResponse(prompt, history, systemPrompt, includeTools = false).collect { event ->
                if (event is GeminiStreamEvent.TextChunk) {
                    full.append(event.text)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in generateText: ${e.message}", e)
        }
        return full.toString().trim()
    }

    private fun readErrorStream(connection: HttpURLConnection): String {
        return try {
            connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "No error body"
        } catch (_: Exception) {
            "Failed to read error stream"
        }
    }
}
