package ai.jarvis.app.voice.dualaudio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log

enum class MediaProtectionMode {
    DUCK_MEDIA,           // Transient focus with ducking permitted (YouTube/music continues playing at lower volume)
    NON_INTRUSIVE_SPEECH, // Plays speech without requesting focus if hardware permits
    RESPECT_EXTERNAL_MEDIA// Checks if media is playing; minimizes focus interference
}

/**
 * MediaPlaybackProtectionEngine: Protects background and foreground media playback
 * (YouTube, Spotify, Games) from being muted, paused, or disrupted by JARVIS voice capture.
 *
 * Core rule: Microphone listening NEVER requests audio focus. Focus is strictly requested
 * transiently when JARVIS outputs TTS, and released the instant speech concludes.
 */
class MediaPlaybackProtectionEngine(private val context: Context) {

    companion object {
        private const val TAG = "MediaProtectionEngine"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var activeFocusRequest: AudioFocusRequest? = null
    private var isHoldingPlaybackFocus: Boolean = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                Log.d(TAG, "Audio focus lost permanently.")
                isHoldingPlaybackFocus = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.d(TAG, "Audio focus lost transiently.")
                isHoldingPlaybackFocus = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(TAG, "Audio focus can duck.")
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                Log.d(TAG, "Audio focus gained.")
                isHoldingPlaybackFocus = true
            }
        }
    }

    /**
     * Checks whether an external application (YouTube, Spotify, Soundcloud, Game) is actively outputting music/audio.
     */
    fun isExternalMediaPlaying(): Boolean {
        return try {
            audioManager.isMusicActive
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Enforces MODE_NORMAL so Android does not switch device routing to earpiece or VoIP call mode.
     */
    fun ensureNormalAudioMode() {
        try {
            if (audioManager.mode != AudioManager.MODE_NORMAL && audioManager.mode != AudioManager.MODE_IN_CALL) {
                audioManager.mode = AudioManager.MODE_NORMAL
                Log.d(TAG, "Audio mode verified as MODE_NORMAL (media friendly).")
            }
        } catch (e: Exception) {
            Log.w(TAG, "ensureNormalAudioMode: ${e.message}")
        }
    }

    var isSimultaneousCoexistenceForced: Boolean = true

    /**
     * Called ONLY when JARVIS needs to speak TTS.
     * Uses AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK so external media softly ducks rather than pausing.
     * When external media is actively playing, bypasses audio focus request to avoid pausing video.
     */
    @Synchronized
    fun requestTransientTtsFocus(canDuck: Boolean = true): Boolean {
        if (isSimultaneousCoexistenceForced && isExternalMediaPlaying()) {
            Log.i(TAG, "External media active. Bypassing audio focus request to preserve YouTube/media playback coexistence.")
            return true
        }

        if (isHoldingPlaybackFocus) return true

        val focusGain = if (canDuck) {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        } else {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        }

        isHoldingPlaybackFocus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val playbackAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val req = AudioFocusRequest.Builder(focusGain)
                .setAudioAttributes(playbackAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()

            activeFocusRequest = req
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                focusGain
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }

        Log.d(TAG, "Requested transient TTS focus (canDuck=$canDuck). Granted: $isHoldingPlaybackFocus")
        return isHoldingPlaybackFocus
    }

    /**
     * Releases audio focus immediately when TTS finishes or is canceled by user barge-in.
     */
    @Synchronized
    fun releaseTransientTtsFocus() {
        if (!isHoldingPlaybackFocus) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activeFocusRequest != null) {
                audioManager.abandonAudioFocusRequest(activeFocusRequest!!)
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusChangeListener)
            }
            Log.d(TAG, "Released transient TTS focus. External media restored to full volume.")
        } catch (e: Exception) {
            Log.w(TAG, "releaseTransientTtsFocus error: ${e.message}")
        } finally {
            isHoldingPlaybackFocus = false
            ensureNormalAudioMode()
        }
    }
}
