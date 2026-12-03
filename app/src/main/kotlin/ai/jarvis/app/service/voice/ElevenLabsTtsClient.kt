package ai.jarvis.app.service.voice

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * ElevenLabs Cloud Text-to-Speech Client
 * Integrates Voice ID: IDtcuDsxYTOIGN7AjCvp
 * URL: https://elevenlabs.io/voices/IDtcuDsxYTOIGN7AjCvp
 * Model: eleven_multilingual_v2 (ideal for Hindi / Hinglish / English)
 */
class ElevenLabsTtsClient(private val context: Context) {

    companion object {
        private const val TAG = "ElevenLabsTTS"
        const val DEFAULT_VOICE_ID = "IDtcuDsxYTOIGN7AjCvp"
        const val DEFAULT_MODEL_ID = "eleven_multilingual_v2"
        const val DEFAULT_API_KEY = "sk_642d12bc9f3695aaf89071929bf07b26b10cd29b4f4c47bd"
        const val VOICE_URL = "https://elevenlabs.io/voices/IDtcuDsxYTOIGN7AjCvp"
        private const val BASE_URL = "https://api.elevenlabs.io/v1/text-to-speech"
    }

    suspend fun synthesizeSpeech(
        text: String,
        apiKey: String,
        voiceId: String = DEFAULT_VOICE_ID,
        modelId: String = DEFAULT_MODEL_ID
    ): File? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || text.isBlank()) {
            return@withContext null
        }

        var connection: HttpURLConnection? = null
        try {
            cleanupOldCacheFiles()

            val endpoint = "$BASE_URL/$voiceId?output_format=mp3_44100_128"
            val url = URL(endpoint)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                doInput = true
                connectTimeout = 12000
                readTimeout = 25000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "audio/mpeg")
                setRequestProperty("xi-api-key", apiKey.trim())
            }

            // Build request payload
            val jsonPayload = JSONObject().apply {
                put("text", text)
                put("model_id", modelId)
                val voiceSettings = JSONObject().apply {
                    put("stability", 0.50)
                    put("similarity_boost", 0.80)
                    put("style", 0.0)
                    put("use_speaker_boost", true)
                }
                put("voice_settings", voiceSettings)
            }

            // Write payload
            connection.outputStream.use { os ->
                val input = jsonPayload.toString().toByteArray(Charsets.UTF_8)
                os.write(input, 0, input.size)
                os.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode in 200..299) {
                val tempFile = File(context.cacheDir, "elevenlabs_${System.currentTimeMillis()}.mp3")
                connection.inputStream.use { inputStream ->
                    FileOutputStream(tempFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                Log.i(TAG, "Speech synthesized successfully (${tempFile.length()} bytes) with voice $voiceId")
                return@withContext tempFile
            } else {
                val errorBody = try {
                    connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "No error body"
                } catch (e: Exception) {
                    "Failed to read error stream: ${e.message}"
                }
                Log.w(TAG, "ElevenLabs TTS request failed: HTTP $responseCode - $errorBody")
                return@withContext null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network exception during ElevenLabs TTS synthesis: ${e.message}", e)
            return@withContext null
        } finally {
            connection?.disconnect()
        }
    }

    private fun cleanupOldCacheFiles() {
        try {
            val cacheDir = context.cacheDir
            val files = cacheDir.listFiles { file ->
                file.name.startsWith("elevenlabs_") && file.name.endsWith(".mp3")
            }
            // Keep at most 2 most recent audio files, delete older ones
            if (files != null && files.size > 2) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - 2)
                    .forEach { it.delete() }
            }
        } catch (_: Exception) {}
    }
}
