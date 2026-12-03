package ai.jarvis.app.voice.environmental

/**
 * AudioSourceType: Standard audio classifications required by Section 3 of Step 5.2.
 */
enum class AudioSourceType(val displayName: String, val description: String) {
    EXTERNAL_MUSIC("External Music", "Nearby music or songs from loudspeakers, other phones, or audio systems"),
    EXTERNAL_SPEECH("External Speech", "Human conversation or background chatter from unenrolled speakers"),
    TELEVISION_AUDIO("Television Audio", "Dialogue, news, or soundtrack from a television broadcast"),
    RADIO_AUDIO("Radio Audio", "Radio station broadcast, commercials, or compressed airplay"),
    PUBLIC_SPEAKER_AUDIO("Public Speaker Audio", "High-reverberation public announcement or PA loudspeaker audio"),
    ENVIRONMENTAL_SOUND("Environmental Sound", "Ambient non-speech background sound (fans, traffic, appliances)"),
    JARVIS_SELF_VOICE("JARVIS Self Voice", "Self-generated assistant speech from device speakers"),
    PRIMARY_USER_VOICE("Primary User Voice", "Enrolled primary user speaking directly to JARVIS"),
    UNKNOWN_AUDIO("Unknown Audio", "Indeterminate low-signal or mixed acoustic audio")
}

/**
 * Low-level acoustic features extracted from 16kHz PCM audio stream.
 */
data class EnvironmentalAcousticFeatures(
    val rmsEnergy: Float,
    val harmonicRatio: Float,            // Periodic tonal energy vs aperiodic noise (0..1)
    val rhythmicPeriodicity: Float,      // Beat & tempo modulation in 60-180 BPM range (0..1)
    val estimatedTempoBpm: Int,          // Estimated tempo in beats per minute
    val spectralCentroidHz: Float,       // Frequency center of gravity
    val spectralSpreadHz: Float,         // Spectral energy dispersion around centroid
    val spectralFlatness: Float,         // Wiener entropy (0 = pure tone/music, 1 = white noise)
    val spectralFlux: Float,             // Rate of spectral change between frames
    val zeroCrossingRate: Float,         // Rate of sign-changes in signal
    val zcrVariance: Float,              // Variance of ZCR (high in human speech, low in music/noise)
    val vocalEnergyRatio: Float,         // Energy in human vocal formant band (300Hz - 3400Hz)
    val bassEnergyRatio: Float,          // Energy in low sub-bass / bass band (<250Hz)
    val reverberationIndex: Float,       // High in PA systems and large public spaces (0..1)
    val dynamicCompressionRatio: Float, // Broadcast audio compression profile (0..1)
    val isVocalPresent: Boolean,         // Singing or spoken vocals detected
    val isInstrumentalPresent: Boolean   // Musical accompaniment detected
)

/**
 * Result of music identification query.
 */
data class SongIdentificationResult(
    val isIdentified: Boolean,
    val title: String?,
    val artist: String?,
    val albumOrMovie: String?,
    val genre: String?,
    val releaseYear: String?,
    val confidence: Float,
    val detectedLanguage: String?,
    val intelligibleLyricsSnippet: String?,
    val explanation: String
)

/**
 * Result of lyrics extraction and transcription.
 */
data class LyricsExtractionResult(
    val isSuccessful: Boolean,
    val lyrics: String,
    val detectedLanguage: String,
    val confidence: Float,
    val isSingingVoice: Boolean,
    val explanation: String
)

/**
 * Real-time environmental audio state maintained by EnvironmentalAudioAwarenessEngine.
 */
data class EnvironmentalAudioState(
    val primarySource: AudioSourceType = AudioSourceType.UNKNOWN_AUDIO,
    val confidence: Float = 0f,
    val isMusicPlaying: Boolean = false,
    val isSingingPresent: Boolean = false,
    val isInstrumentalPresent: Boolean = false,
    val detectedTempoBpm: Int = 0,
    val detectedGenre: String? = null,
    val detectedLanguage: String? = null,
    val identifiedSong: SongIdentificationResult? = null,
    val recentLyrics: String? = null,
    val isBypassingCommandPipeline: Boolean = false,
    val explanation: String = "Monitoring ambient environment...",
    val timestamp: Long = System.currentTimeMillis()
)
