package ai.jarvis.app.service.voice

import android.content.Context
import android.util.Base64
import android.util.Log
import ai.jarvis.app.gemini.GeminiKeyRotationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Hyper-Realistic, Highly Expressive Neural Voice Client powered by Gemini TTS.
 * Generates natural human emotion, laughter, conversational pacing, and warmth in Hindi/Hinglish.
 * Uses rotating Gemini API keys with zero paid subscriptions.
 */
class GeminiExpressiveTtsClient(
    private val context: Context,
    private val keyManager: GeminiKeyRotationManager
) {

    companion object {
        private const val TAG = "GeminiExpressiveTTS"
        // Verified high-performance Gemini TTS models in order of capability & availability
        private val TTS_MODELS = listOf(
            "gemini-3.8-flash-tts",
            "gemini-3.1-flash-tts-preview",
            "gemini-3.8-flash-lite-tts",
            "gemini-2.5-flash-preview-tts"
        )
        private const val SAMPLE_RATE = 24000
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        const val DEFAULT_EXPRESSIVE_VOICE = "Aoede" // Sweet, emotional, lively Indian female voice
    }

    /**
     * Synthesizes expressive speech with natural human cadence into a standard WAV audio file.
     * Uses rotating Gemini API keys with multi-model fallback.
     */
    suspend fun synthesizeSpeech(
        text: String,
        voiceName: String = DEFAULT_EXPRESSIVE_VOICE
    ): File? = withContext(Dispatchers.IO) {
        val clean = cleanTextForSpeech(text)
        if (clean.isBlank()) return@withContext null

        cleanupOldCacheFiles()

        val attemptedKeys = mutableSetOf<String>()
        val totalKeys = keyManager.getAllKeys().size
        val maxAttempts = if (totalKeys > 0) maxOf(3, totalKeys) else 3
        var attempts = 0

        while (attempts < maxAttempts) {
            attempts++
            val keyInfo = keyManager.getEligibleKey(excludedKeys = attemptedKeys) ?: break
            val apiKey = keyInfo.key
            attemptedKeys.add(apiKey)

            var keyEncounteredRateLimit = false

            for (currentModel in TTS_MODELS) {
                var connection: HttpURLConnection? = null
                try {
                    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$currentModel:generateContent?key=${apiKey.trim()}"
                    val url = URL(endpoint)
                    connection = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        doInput = true
                        connectTimeout = 8000
                        readTimeout = 15000
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }

                    val jsonPayload = JSONObject().apply {
                        val partsArray = JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", clean)
                            })
                        }
                        val contentsArray = JSONArray().apply {
                            put(JSONObject().apply {
                                put("parts", partsArray)
                            })
                        }
                        put("contents", contentsArray)

                        val prebuiltVoiceConfig = JSONObject().apply {
                            put("voiceName", voiceName)
                        }
                        val voiceConfig = JSONObject().apply {
                            put("prebuiltVoiceConfig", prebuiltVoiceConfig)
                        }
                        val speechConfig = JSONObject().apply {
                            put("voiceConfig", voiceConfig)
                        }
                        val generationConfig = JSONObject().apply {
                            put("responseModalities", JSONArray().apply { put("AUDIO") })
                            put("speechConfig", speechConfig)
                        }
                        put("generationConfig", generationConfig)
                    }

                    connection.outputStream.use { os ->
                        val bytes = jsonPayload.toString().toByteArray(Charsets.UTF_8)
                        os.write(bytes, 0, bytes.size)
                        os.flush()
                    }

                    val responseCode = connection.responseCode
                    if (responseCode in 200..299) {
                        val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
                        val rootJson = JSONObject(responseBody)
                        val candidates = rootJson.optJSONArray("candidates") ?: continue
                        if (candidates.length() == 0) continue

                        val content = candidates.getJSONObject(0).optJSONObject("content") ?: continue
                        val parts = content.optJSONArray("parts") ?: continue
                        if (parts.length() == 0) continue

                        for (i in 0 until parts.length()) {
                            val part = parts.getJSONObject(i)
                            val inlineData = part.optJSONObject("inlineData")
                            if (inlineData != null) {
                                val base64Data = inlineData.optString("data", "")
                                if (base64Data.isNotBlank()) {
                                    val rawAudioBytes = Base64.decode(base64Data, Base64.DEFAULT)
                                    // Check if audio is already wrapped in a RIFF/WAVE header
                                    val wavBytes = if (isWavHeaderPresent(rawAudioBytes)) {
                                        rawAudioBytes
                                    } else {
                                        createWavHeaderAndWrap(rawAudioBytes, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE)
                                    }

                                    val wavFile = File(context.cacheDir, "gemini_tts_${System.currentTimeMillis()}.wav")
                                    FileOutputStream(wavFile).use { fos ->
                                        fos.write(wavBytes)
                                    }
                                    Log.i(TAG, "Generated Gemini expressive speech (${wavFile.length()} bytes) with voice $voiceName on $currentModel")
                                    keyManager.recordSuccess(apiKey)
                                    return@withContext wavFile
                                }
                            }
                        }
                    } else if (responseCode == 429) {
                        keyEncounteredRateLimit = true
                        Log.w(TAG, "Key ${keyInfo.maskedKey} hit 429 on TTS model $currentModel. Trying next TTS model...")
                        // Continue loop to try other model on same key before failing key
                        continue
                    } else if (responseCode == 403) {
                        val errorMsg = connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP 403"
                        if (errorMsg.contains("API_KEY_INVALID", ignoreCase = true)) {
                            keyManager.recordInvalidKey(apiKey, errorMsg)
                            Log.w(TAG, "Key ${keyInfo.maskedKey} invalid on TTS: $errorMsg")
                            break // Switch to next key
                        } else {
                            Log.w(TAG, "Key ${keyInfo.maskedKey} 403 on model $currentModel: $errorMsg")
                        }
                    } else {
                        val errorMsg = connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $responseCode"
                        Log.w(TAG, "Gemini Expressive TTS failed ($responseCode) on $currentModel: $errorMsg")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Exception during expressive speech synthesis on $currentModel: ${e.message}", e)
                } finally {
                    connection?.disconnect()
                }
            }

            if (keyEncounteredRateLimit) {
                keyManager.recordRateLimit(apiKey)
            }
        }
        return@withContext null
    }

    private fun isWavHeaderPresent(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        return bytes[0] == 'R'.code.toByte() &&
               bytes[1] == 'I'.code.toByte() &&
               bytes[2] == 'F'.code.toByte() &&
               bytes[3] == 'F'.code.toByte() &&
               bytes[8] == 'W'.code.toByte() &&
               bytes[9] == 'A'.code.toByte() &&
               bytes[10] == 'V'.code.toByte() &&
               bytes[11] == 'E'.code.toByte()
    }

    private fun createWavHeaderAndWrap(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val dataSize = pcmData.size
        val totalSize = 36 + dataSize
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)

        val header = ByteBuffer.allocate(44).apply {
            order(ByteOrder.LITTLE_ENDIAN)
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // Subchunk1Size for PCM
            putShort(1.toShort()) // AudioFormat 1 = PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val output = ByteArrayOutputStream(44 + dataSize)
        output.write(header)
        output.write(pcmData)
        return output.toByteArray()
    }

    private fun cleanTextForSpeech(text: String): String {
        return text
            .replace(Regex("""[*_`#>\-\[\]()]"""), " ")
            .replace(Regex("""\{.*?\}"""), " ")
            .replace(Regex("""[\uD83C-\uDBFF\uDC00-\uDFFF]+"""), "") // strip emojis
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanupOldCacheFiles() {
        try {
            val cacheDir = context.cacheDir ?: return
            val oldFiles = cacheDir.listFiles { _, name ->
                name.startsWith("gemini_tts_") && name.endsWith(".wav")
            } ?: return

            val now = System.currentTimeMillis()
            for (file in oldFiles) {
                if (now - file.lastModified() > 300_000) {
                    file.delete()
                }
            }
        } catch (_: Exception) {}
    }
}
