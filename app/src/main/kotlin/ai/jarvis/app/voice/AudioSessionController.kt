package ai.jarvis.app.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log

/**
 * Manages audio focus cooperatively so that YouTube, Spotify, and other media
 * applications can continue playing seamlessly alongside JARVIS.
 *
 * Never requests AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE for voice monitoring.
 * Uses AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK strictly when JARVIS is actively speaking,
 * and releases focus immediately when speech finishes.
 */
class AudioSessionController(private val context: Context) {

    companion object {
        private const val TAG = "AudioSessionCtrl"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var hasFocus = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                Log.d(TAG, "Audio focus lost permanently.")
                hasFocus = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.d(TAG, "Audio focus lost transiently.")
                hasFocus = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(TAG, "Audio focus loss can duck.")
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                Log.d(TAG, "Audio focus gained.")
                hasFocus = true
            }
        }
    }

    fun isMusicActive(): Boolean {
        return try {
            audioManager.isMusicActive
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Request gentle transient focus for assistant TTS playback.
     * With canDuck=true, YouTube and music continue playing softly in background.
     */
    @Synchronized
    fun requestPlaybackFocus(canDuck: Boolean = true): Boolean {
        if (hasFocus) return true

        val focusGain = if (canDuck) {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        } else {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        }

        hasFocus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val playbackAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val req = AudioFocusRequest.Builder(focusGain)
                .setAudioAttributes(playbackAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()

            focusRequest = req
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                focusGain
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }

        Log.d(TAG, "Playback focus requested (canDuck=$canDuck). Granted: $hasFocus")
        return hasFocus
    }

    /**
     * Backward-compatible alias for requestPlaybackFocus.
     * Does NOT request exclusive focus.
     */
    fun requestVoiceFocus(): Boolean {
        return requestPlaybackFocus(canDuck = true)
    }

    @Synchronized
    fun abandonVoiceFocus() {
        if (!hasFocus && focusRequest == null) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusChangeListener)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error abandoning focus: ${e.message}")
        }
        hasFocus = false
        Log.d(TAG, "Voice audio focus abandoned. Background media restored.")
    }
}
