package ai.jarvis.app.voice.filtering

import android.content.Context
import android.media.AudioManager
import android.util.Log

class AudioContextAnalyzer(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /**
     * Checks if media (YouTube, Spotify, etc.) is currently playing on device.
     */
    fun isMediaPlaying(): Boolean {
        return try {
            audioManager.isMusicActive
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Inspects whether spoken text looks like background speech or television/video dialogue
     * rather than an addressed user command.
     */
    fun isLikelyMediaAudio(spokenText: String, hasExplicitWakeWord: Boolean): Boolean {
        if (hasExplicitWakeWord) return false
        if (!isMediaPlaying()) return false

        val lower = spokenText.lowercase().trim()
        val wordCount = lower.split(Regex("""\s+""")).size

        // Long rambling sentences during active media playback without a wake word are almost certainly YouTube/TV audio
        if (wordCount > 10) return true

        // Dialogue/narrative markers commonly found in video/TV audio
        val narrativeMarkers = listOf(
            "subscribe", "channel", "like this video", "today we are", "welcome back",
            "in the next scene", "chapter", "episode", "season", "dosto swagat hai",
            "aaj ke video me", "comment karke batao"
        )
        return narrativeMarkers.any { lower.contains(it) }
    }
}
