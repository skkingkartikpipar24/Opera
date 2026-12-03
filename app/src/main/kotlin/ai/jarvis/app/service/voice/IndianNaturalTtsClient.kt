package ai.jarvis.app.service.voice

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * High-Quality Natural Indian Text-to-Speech Client.
 * 100% Free, zero-API-key, completely natural Indian Hindi / Hinglish pronunciation.
 * Replaces foreign/angrej voices with authentic Indian voices.
 */
class IndianNaturalTtsClient(private val context: Context) {

    companion object {
        private const val TAG = "IndianNaturalTTS"
        private const val BASE_URL = "https://translate.google.com/translate_tts"
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile; rv:128.0) Gecko/128.0 Firefox/128.0"
        private const val MAX_CHUNK_LENGTH = 160
    }

    /**
     * Synthesizes Indian Hindi/Hinglish speech to an MP3 file.
     * Long sentences are gracefully chunked and seamlessly combined into one audio stream.
     */
    suspend fun synthesizeSpeech(text: String, languageCode: String = "hi"): File? = withContext(Dispatchers.IO) {
        val clean = cleanTextForSpeech(text)
        if (clean.isBlank()) return@withContext null

        try {
            cleanupOldCacheFiles()
            val chunks = splitIntoChunks(clean)
            if (chunks.isEmpty()) return@withContext null

            val combinedFile = File(context.cacheDir, "indian_tts_${System.currentTimeMillis()}.mp3")
            FileOutputStream(combinedFile).use { combinedOut ->
                for (chunk in chunks) {
                    val chunkBytes = fetchAudioChunk(chunk, languageCode)
                    if (chunkBytes != null && chunkBytes.isNotEmpty()) {
                        combinedOut.write(chunkBytes)
                    }
                }
            }

            if (combinedFile.exists() && combinedFile.length() > 0) {
                Log.i(TAG, "Synthesized natural Indian voice audio: ${combinedFile.length()} bytes")
                return@withContext combinedFile
            } else {
                combinedFile.delete()
                return@withContext null
            }
        } catch (e: Exception) {
            Log.w(TAG, "IndianNaturalTTS synthesis error: ${e.message}")
            return@withContext null
        }
    }

    private fun fetchAudioChunk(chunk: String, languageCode: String): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            val encodedText = URLEncoder.encode(chunk, "UTF-8")
            val targetUrl = "$BASE_URL?ie=UTF-8&q=$encodedText&tl=$languageCode&client=tw-ob"
            val url = URL(targetUrl)

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 12000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "audio/mpeg, audio/*;q=0.9")
            }

            if (connection.responseCode in 200..299) {
                connection.inputStream.use { it.readBytes() }
            } else {
                Log.w(TAG, "Chunk fetch HTTP ${connection.responseCode}")
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed chunk fetch: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun splitIntoChunks(text: String): List<String> {
        if (text.length <= MAX_CHUNK_LENGTH) {
            return listOf(text)
        }

        val result = mutableListOf<String>()
        // Split on Hindi danda, periods, exclamation, question marks, commas or newlines
        val sentences = text.split(Regex("(?<=[।\\.\\?!,\\n])\\s+"))
        val currentChunk = StringBuilder()

        for (sentence in sentences) {
            if (sentence.isBlank()) continue
            if (currentChunk.length + sentence.length <= MAX_CHUNK_LENGTH) {
                if (currentChunk.isNotEmpty()) currentChunk.append(" ")
                currentChunk.append(sentence)
            } else {
                if (currentChunk.isNotEmpty()) {
                    result.add(currentChunk.toString().trim())
                    currentChunk.clear()
                }
                if (sentence.length > MAX_CHUNK_LENGTH) {
                    // Split long sentence by spaces
                    val words = sentence.split(" ")
                    for (word in words) {
                        if (currentChunk.length + word.length + 1 <= MAX_CHUNK_LENGTH) {
                            if (currentChunk.isNotEmpty()) currentChunk.append(" ")
                            currentChunk.append(word)
                        } else {
                            if (currentChunk.isNotEmpty()) {
                                result.add(currentChunk.toString().trim())
                                currentChunk.clear()
                            }
                            currentChunk.append(word)
                        }
                    }
                } else {
                    currentChunk.append(sentence)
                }
            }
        }

        if (currentChunk.isNotEmpty()) {
            result.add(currentChunk.toString().trim())
        }

        return result
    }

    private fun cleanTextForSpeech(text: String): String {
        return text
            .replace(Regex("""[*_`#>\-\[\]()]"""), " ")
            .replace(Regex("""\{.*?\}"""), " ")
            .replace(Regex("""[\uD83C-\uDBFF\uDC00-\uDFFF]+"""), "") // Remove emojis
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanupOldCacheFiles() {
        try {
            val cacheDir = context.cacheDir ?: return
            val oldFiles = cacheDir.listFiles { _, name ->
                name.startsWith("indian_tts_") && name.endsWith(".mp3")
            } ?: return

            val now = System.currentTimeMillis()
            for (file in oldFiles) {
                if (now - file.lastModified() > 300_000) { // older than 5 minutes
                    file.delete()
                }
            }
        } catch (_: Exception) {}
    }
}
