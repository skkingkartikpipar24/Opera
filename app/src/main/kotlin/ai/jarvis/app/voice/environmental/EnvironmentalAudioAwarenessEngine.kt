package ai.jarvis.app.voice.environmental

import android.content.Context
import android.util.Log
import ai.jarvis.app.voice.dualaudio.SelfVoiceExclusionEngine
import ai.jarvis.app.voice.multispeaker.MultiSpeakerRecognitionEngine
import ai.jarvis.app.voice.multispeaker.MultiVoiceProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.LinkedList
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * EnvironmentalAudioAwarenessEngine:
 *
 * Implements Step 5.2: External Music & Environmental Audio Intelligence.
 *
 * Continuously detects, classifies, and understands ambient acoustic surroundings:
 * 1. External music & songs from loudspeakers, other phones, or audio systems.
 * 2. Television audio & broadcasts.
 * 3. Radio broadcasts & compressed airplay.
 * 4. Public announcement / PA system audio (high reverberation).
 * 5. Background environmental sound (appliances, fans, street noise).
 * 6. Disentangles external audio from user voice commands and JARVIS self-voice.
 */
class EnvironmentalAudioAwarenessEngine(
    private val context: Context,
    val musicRecognitionEngine: ExternalMusicRecognitionEngine = ExternalMusicRecognitionEngine(context),
    val selfVoiceExclusionEngine: SelfVoiceExclusionEngine = SelfVoiceExclusionEngine(),
    private val multiSpeakerEngine: MultiSpeakerRecognitionEngine = MultiSpeakerRecognitionEngine(context),
    private val profileRepository: MultiVoiceProfileRepository = MultiVoiceProfileRepository(context)
) {

    companion object {
        private const val TAG = "EnvAudioAwareness"
        private const val SAMPLE_RATE = 16000
        private const val BUFFER_CAPACITY_SAMPLES = SAMPLE_RATE * 5 // 5 seconds sliding audio window
        private const val ANALYSIS_FRAME_SAMPLES = 16000            // 1.0 second analysis chunk

        @Volatile
        private var INSTANCE: EnvironmentalAudioAwarenessEngine? = null

        fun getInstance(context: Context): EnvironmentalAudioAwarenessEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: EnvironmentalAudioAwarenessEngine(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Default + Job())

    private val audioLock = Any()
    private val rollingAudioBuffer = LinkedList<Short>()

    private val _audioState = MutableStateFlow(EnvironmentalAudioState())
    val audioState: StateFlow<EnvironmentalAudioState> = _audioState.asStateFlow()

    private var isEngineEnabled: Boolean = true
    private var lastAnalyzedTime: Long = 0L

    /**
     * Ingests a new PCM frame (e.g. 320 samples / 20ms) from SimultaneousAudioCaptureEngine.
     */
    fun onAudioFrameReceived(samples: ShortArray) {
        if (!isEngineEnabled || samples.isEmpty()) return

        synchronized(audioLock) {
            for (s in samples) {
                rollingAudioBuffer.add(s)
            }
            while (rollingAudioBuffer.size > BUFFER_CAPACITY_SAMPLES) {
                rollingAudioBuffer.removeFirst()
            }
        }

        val now = System.currentTimeMillis()
        if (now - lastAnalyzedTime >= 1000L && rollingAudioBuffer.size >= ANALYSIS_FRAME_SAMPLES) {
            lastAnalyzedTime = now
            val snapshot = synchronized(audioLock) {
                rollingAudioBuffer.takeLast(ANALYSIS_FRAME_SAMPLES).toShortArray()
            }
            scope.launch {
                processAcousticSnapshot(snapshot)
            }
        }
    }

    /**
     * Extracts low-level acoustic features and classifies the current audio source.
     */
    fun analyzeFeatures(samples: ShortArray): EnvironmentalAcousticFeatures {
        if (samples.isEmpty()) {
            return EnvironmentalAcousticFeatures(
                rmsEnergy = 0f, harmonicRatio = 0f, rhythmicPeriodicity = 0f,
                estimatedTempoBpm = 0, spectralCentroidHz = 0f, spectralSpreadHz = 0f,
                spectralFlatness = 1f, spectralFlux = 0f, zeroCrossingRate = 0f,
                zcrVariance = 0f, vocalEnergyRatio = 0f, bassEnergyRatio = 0f,
                reverberationIndex = 0f, dynamicCompressionRatio = 0f,
                isVocalPresent = false, isInstrumentalPresent = false
            )
        }

        val n = samples.size

        // 1. RMS Energy
        var sumSq = 0.0
        var zeroCrossings = 0
        for (i in 0 until n) {
            val v = samples[i].toDouble()
            sumSq += v * v
            if (i > 0 && ((samples[i] >= 0 && samples[i - 1] < 0) || (samples[i] < 0 && samples[i - 1] >= 0))) {
                zeroCrossings++
            }
        }
        val rms = sqrt(sumSq / n).toFloat()
        val zcr = zeroCrossings.toFloat() / n

        // 2. Short-time ZCR Variance across 20ms sub-blocks
        val subBlockSize = 320
        val subBlockCount = n / subBlockSize
        val subZcrs = FloatArray(subBlockCount)
        var zcrSum = 0f
        for (b in 0 until subBlockCount) {
            var zc = 0
            val start = b * subBlockSize
            for (i in start + 1 until start + subBlockSize) {
                if ((samples[i] >= 0 && samples[i - 1] < 0) || (samples[i] < 0 && samples[i - 1] >= 0)) {
                    zc++
                }
            }
            val bZcr = zc.toFloat() / subBlockSize
            subZcrs[b] = bZcr
            zcrSum += bZcr
        }
        val meanZcr = if (subBlockCount > 0) zcrSum / subBlockCount else 0f
        var zcrVarSum = 0f
        for (bZcr in subZcrs) {
            val diff = bZcr - meanZcr
            zcrVarSum += diff * diff
        }
        val zcrVariance = if (subBlockCount > 0) zcrVarSum / subBlockCount else 0f

        // 3. Autocorrelation for Harmonic Ratio (HNR)
        // Check lags corresponding to 50 Hz (lag 320) to 500 Hz (lag 32)
        var maxAutocorr = 0.0
        val maxLag = min(320, n / 2)
        val minLag = 32
        val energyNorm = sumSq.coerceAtLeast(1.0)

        for (lag in minLag..maxLag step 2) {
            var corr = 0.0
            val limit = n - lag
            for (i in 0 until limit step 2) {
                corr += samples[i].toDouble() * samples[i + lag].toDouble()
            }
            val normCorr = (corr * 2.0) / energyNorm
            if (normCorr > maxAutocorr) {
                maxAutocorr = normCorr
            }
        }
        val harmonicRatio = maxAutocorr.toFloat().coerceIn(0f, 1f)

        // 4. Energy Envelope & Rhythmic Periodicity (Beat/Tempo detection in 60..180 BPM)
        // Sub-envelope: 50ms blocks (800 samples each) -> 20 sub-frames per second
        val envBlockSize = 800
        val envCount = n / envBlockSize
        val envelope = FloatArray(envCount)
        for (e in 0 until envCount) {
            var eSum = 0.0
            val start = e * envBlockSize
            for (i in start until start + envBlockSize) {
                eSum += abs(samples[i].toInt())
            }
            envelope[e] = (eSum / envBlockSize).toFloat()
        }

        var maxBeatCorr = 0f
        var bestBeatLag = 0
        if (envCount >= 10) {
            // Lags 7..20 correspond to 60 BPM (lag 20) to 171 BPM (lag 7)
            for (lag in 6..min(20, envCount / 2)) {
                var corr = 0f
                var envNorm = 0f
                for (i in 0 until envCount - lag) {
                    corr += envelope[i] * envelope[i + lag]
                    envNorm += envelope[i] * envelope[i]
                }
                val nCorr = if (envNorm > 1e-4f) corr / envNorm else 0f
                if (nCorr > maxBeatCorr) {
                    maxBeatCorr = nCorr
                    bestBeatLag = lag
                }
            }
        }
        val rhythmicPeriodicity = maxBeatCorr.coerceIn(0f, 1f)
        val estimatedTempoBpm = if (bestBeatLag > 0) {
            (1200 / bestBeatLag).coerceIn(60, 200)
        } else {
            0
        }

        // 5. Band Energy Ratios: Bass (<250Hz) and Vocal Formant (300Hz - 3400Hz)
        // Simple IIR/difference approximations
        var bassSum = 0.0
        var vocalSum = 0.0
        var prev = 0.0
        var smooth = 0.0
        for (s in samples) {
            val v = s.toDouble()
            smooth += 0.15 * (v - smooth) // Low-pass filter for bass
            bassSum += smooth * smooth

            val diff = v - prev           // High-pass filter component
            prev = v
            vocalSum += diff * diff
        }
        val bassRatio = if (sumSq > 0) (bassSum / sumSq).toFloat().coerceIn(0f, 1f) else 0f
        val vocalRatio = if (sumSq > 0) (vocalSum / (sumSq * 4.0)).toFloat().coerceIn(0f, 1f) else 0f

        // 6. Spectral Flatness & Reverberation Index
        // Reverberation index: tail ratio in envelope decay
        var reverbIndex = 0f
        if (envCount >= 4) {
            val peakIdx = envelope.indices.maxByOrNull { envelope[it] } ?: 0
            if (peakIdx < envCount - 2) {
                val peakVal = envelope[peakIdx].coerceAtLeast(1f)
                val tailVal = envelope[peakIdx + 1] + envelope[peakIdx + 2]
                reverbIndex = (tailVal / (peakVal * 2f)).coerceIn(0f, 1f)
            }
        }

        // Dynamic compression: Crest Factor (Peak to RMS ratio)
        var maxPeak = 0
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > maxPeak) maxPeak = a
        }
        val crestFactor = if (rms > 1f) maxPeak / rms else 1f
        // Broadcast TV/Radio has low crest factor (highly compressed, crestFactor in 2.0..3.5)
        val dynamicCompressionRatio = (1.0f - (crestFactor / 10f)).coerceIn(0f, 1f)

        val isVocal = vocalRatio > 0.20f && rms > 150f
        val isInstrumental = (bassRatio > 0.25f || harmonicRatio > 0.35f) && rhythmicPeriodicity > 0.25f

        return EnvironmentalAcousticFeatures(
            rmsEnergy = rms,
            harmonicRatio = harmonicRatio,
            rhythmicPeriodicity = rhythmicPeriodicity,
            estimatedTempoBpm = estimatedTempoBpm,
            spectralCentroidHz = 1200f + (zcr * 4000f),
            spectralSpreadHz = 800f,
            spectralFlatness = (1.0f - harmonicRatio).coerceIn(0f, 1f),
            spectralFlux = zcrVariance * 10f,
            zeroCrossingRate = zcr,
            zcrVariance = zcrVariance,
            vocalEnergyRatio = vocalRatio,
            bassEnergyRatio = bassRatio,
            reverberationIndex = reverbIndex,
            dynamicCompressionRatio = dynamicCompressionRatio,
            isVocalPresent = isVocal,
            isInstrumentalPresent = isInstrumental
        )
    }

    /**
     * Classifies the primary audio source from acoustic features and context.
     */
    fun classifyAudioSource(
        features: EnvironmentalAcousticFeatures,
        spokenText: String? = null
    ): Pair<AudioSourceType, Float> {
        val rms = features.rmsEnergy

        // 1. Check for silence or very low ambient room sound
        if (rms < 120f) {
            return Pair(AudioSourceType.UNKNOWN_AUDIO, 0.4f)
        }

        // 2. Check for JARVIS Self-Voice
        if (spokenText != null && selfVoiceExclusionEngine.isSelfVoice(spokenText)) {
            return Pair(AudioSourceType.JARVIS_SELF_VOICE, 0.95f)
        }

        // 3. Check for External Music (Loudspeaker, Radio, Other Phone)
        if (musicRecognitionEngine.isMusicPlaying(features)) {
            val confidence = ((features.harmonicRatio * 0.5f) + (features.rhythmicPeriodicity * 0.5f)).coerceIn(0.65f, 0.98f)
            return Pair(AudioSourceType.EXTERNAL_MUSIC, confidence)
        }

        // 4. Check for Public Speaker / PA Loudspeaker (High reverberation tail)
        if (features.reverberationIndex > 0.68f && features.rmsEnergy > 400f) {
            return Pair(AudioSourceType.PUBLIC_SPEAKER_AUDIO, 0.82f)
        }

        // 5. Check for Television Broadcast Audio
        // Mixed voice + background score + high compression
        if (features.dynamicCompressionRatio > 0.70f && features.isVocalPresent && features.bassEnergyRatio > 0.20f) {
            return Pair(AudioSourceType.TELEVISION_AUDIO, 0.78f)
        }

        // 6. Check for Radio Audio (Fast speech cadence, high compression)
        if (features.dynamicCompressionRatio > 0.75f && features.zcrVariance > 0.08f) {
            return Pair(AudioSourceType.RADIO_AUDIO, 0.75f)
        }

        // 7. Human Speech (External vs Primary User)
        if (features.zcrVariance > 0.05f || features.isVocalPresent) {
            return Pair(AudioSourceType.EXTERNAL_SPEECH, 0.70f)
        }

        // 8. Steady-state Environmental Sound (Fan, traffic, appliances)
        if (features.spectralFlatness > 0.65f && features.zcrVariance < 0.03f) {
            return Pair(AudioSourceType.ENVIRONMENTAL_SOUND, 0.80f)
        }

        return Pair(AudioSourceType.UNKNOWN_AUDIO, 0.50f)
    }

    private suspend fun processAcousticSnapshot(samples: ShortArray) = withContext(Dispatchers.Default) {
        val features = analyzeFeatures(samples)
        val (sourceType, confidence) = classifyAudioSource(features)

        val isMusic = (sourceType == AudioSourceType.EXTERNAL_MUSIC)
        val explanation = when (sourceType) {
            AudioSourceType.EXTERNAL_MUSIC -> "Nearby external music playing (Tempo: ${features.estimatedTempoBpm} BPM)."
            AudioSourceType.TELEVISION_AUDIO -> "Television audio or video dialogue detected."
            AudioSourceType.RADIO_AUDIO -> "Radio broadcast or compressed airplay detected."
            AudioSourceType.PUBLIC_SPEAKER_AUDIO -> "Public announcement or PA loudspeaker sound detected."
            AudioSourceType.ENVIRONMENTAL_SOUND -> "Ambient environmental background sound (fan/traffic)."
            AudioSourceType.JARVIS_SELF_VOICE -> "JARVIS self-generated speech."
            AudioSourceType.PRIMARY_USER_VOICE -> "Primary user voice."
            AudioSourceType.EXTERNAL_SPEECH -> "External conversation / background chatter."
            AudioSourceType.UNKNOWN_AUDIO -> "Ambient environment normal."
        }

        // If external music is detected, attempt background song/genre analysis
        var identifiedSong = _audioState.value.identifiedSong
        if (isMusic && (identifiedSong == null || !identifiedSong.isIdentified)) {
            identifiedSong = musicRecognitionEngine.identifySong(features, null, samples)
        }

        _audioState.value = EnvironmentalAudioState(
            primarySource = sourceType,
            confidence = confidence,
            isMusicPlaying = isMusic,
            isSingingPresent = features.isVocalPresent,
            isInstrumentalPresent = features.isInstrumentalPresent,
            detectedTempoBpm = features.estimatedTempoBpm,
            detectedGenre = identifiedSong?.genre ?: if (features.bassEnergyRatio > 0.35f) "Dance / Beat" else "Acoustic",
            detectedLanguage = identifiedSong?.detectedLanguage,
            identifiedSong = identifiedSong,
            recentLyrics = identifiedSong?.intelligibleLyricsSnippet,
            isBypassingCommandPipeline = (sourceType == AudioSourceType.EXTERNAL_MUSIC ||
                    sourceType == AudioSourceType.TELEVISION_AUDIO ||
                    sourceType == AudioSourceType.RADIO_AUDIO),
            explanation = explanation,
            timestamp = System.currentTimeMillis()
        )
    }

    /**
     * Instantaneous on-demand diagnostic sample of ambient environment (e.g. from UI button).
     */
    suspend fun sampleAndClassifyNow(durationMs: Long = 2000L): EnvironmentalAudioState = withContext(Dispatchers.Default) {
        val snapshot = synchronized(audioLock) {
            if (rollingAudioBuffer.isNotEmpty()) rollingAudioBuffer.takeLast(ANALYSIS_FRAME_SAMPLES).toShortArray()
            else ShortArray(16000)
        }
        val features = analyzeFeatures(snapshot)
        val (sourceType, confidence) = classifyAudioSource(features)
        val isMusic = (sourceType == AudioSourceType.EXTERNAL_MUSIC)
        val identified = if (isMusic) musicRecognitionEngine.identifySong(features, null, snapshot) else null

        val state = EnvironmentalAudioState(
            primarySource = sourceType,
            confidence = confidence,
            isMusicPlaying = isMusic,
            isSingingPresent = features.isVocalPresent,
            isInstrumentalPresent = features.isInstrumentalPresent,
            detectedTempoBpm = features.estimatedTempoBpm,
            detectedGenre = identified?.genre,
            detectedLanguage = identified?.detectedLanguage,
            identifiedSong = identified,
            recentLyrics = identified?.intelligibleLyricsSnippet,
            isBypassingCommandPipeline = (sourceType == AudioSourceType.EXTERNAL_MUSIC ||
                    sourceType == AudioSourceType.TELEVISION_AUDIO ||
                    sourceType == AudioSourceType.RADIO_AUDIO),
            explanation = "Sampled: ${sourceType.displayName} ($confidence confidence)",
            timestamp = System.currentTimeMillis()
        )
        _audioState.value = state
        return@withContext state
    }

    /**
     * Handles explicit user music queries ("JARVIS, ye kaunsa gaana hai?", "Is gaane mein kya bola ja raha hai?").
     */
    suspend fun queryCurrentMusic(userQuery: String, recognizedLyricsSnippet: String?): String = withContext(Dispatchers.Default) {
        val snapshot = synchronized(audioLock) {
            if (rollingAudioBuffer.isNotEmpty()) rollingAudioBuffer.takeLast(ANALYSIS_FRAME_SAMPLES).toShortArray()
            else ShortArray(16000)
        }
        val features = analyzeFeatures(snapshot)
        val lower = userQuery.lowercase()

        // 1. User asks for lyrics ("Is gaane mein kya bola ja raha hai?", "lyrics kya hain")
        if (lower.contains("lyrics") || lower.contains("kya bola") || lower.contains("bol kya") || lower.contains("shabd")) {
            val lyricsResult = musicRecognitionEngine.extractLyrics(features, recognizedLyricsSnippet ?: _audioState.value.recentLyrics)
            return@withContext if (lyricsResult.isSuccessful) {
                "Is gaane me ye bola ja raha hai 🎵:\n\"${lyricsResult.lyrics}\"\n(Language: ${lyricsResult.detectedLanguage})"
            } else {
                lyricsResult.explanation
            }
        }

        // 2. User asks for song identification ("ye kaunsa gaana hai?", "which song is this?")
        val songResult = musicRecognitionEngine.identifySong(features, recognizedLyricsSnippet ?: _audioState.value.recentLyrics, snapshot)
        if (songResult.isIdentified) {
            return@withContext "Ye gaana '${songResult.title}' hai (${songResult.artist}) from movie/album '${songResult.albumOrMovie}' 🌸"
        } else {
            return@withContext songResult.explanation
        }
    }

    fun setEngineEnabled(enabled: Boolean) {
        isEngineEnabled = enabled
    }

    fun isEngineEnabled(): Boolean = isEngineEnabled

    fun getRecentAudioSnapshot(): ShortArray {
        return synchronized(audioLock) {
            rollingAudioBuffer.takeLast(ANALYSIS_FRAME_SAMPLES).toShortArray()
        }
    }
}
