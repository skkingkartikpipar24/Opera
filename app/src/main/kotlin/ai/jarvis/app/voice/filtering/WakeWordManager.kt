package ai.jarvis.app.voice.filtering

import android.content.Context
import android.util.Log

class WakeWordManager(private val context: Context) {

    companion object {
        private const val TAG = "WakeWordManager"

        private val WAKE_PHRASES = listOf(
            Regex("""^(hey|hi|hello|ok|okay|suno|arrey|arre|oye)?\s*(jarvis|opera)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(jarvis|opera)\b""", RegexOption.IGNORE_CASE)
        )

        private val STOP_PHRASES = listOf(
            Regex("""\b(stop|shant|shant ho jao|bas|ruko|ruk jao|chup|chup raho|shut up|cancel|band karo)\b""", RegexOption.IGNORE_CASE)
        )
    }

    fun hasWakeWord(text: String): Boolean {
        val trimmed = text.trim()
        return WAKE_PHRASES.any { it.containsMatchIn(trimmed) }
    }

    fun isStopCommand(text: String): Boolean {
        val trimmed = text.trim()
        return STOP_PHRASES.any { it.containsMatchIn(trimmed) }
    }

    fun stripWakeWord(text: String): String {
        var clean = text.trim()
        for (pattern in WAKE_PHRASES) {
            clean = clean.replace(pattern, "").trim()
        }
        // Remove leading/trailing commas, colons
        clean = clean.replace(Regex("""^[,:\-\s]+"""), "").trim()
        return if (clean.isNotBlank()) clean else text.trim()
    }
}
