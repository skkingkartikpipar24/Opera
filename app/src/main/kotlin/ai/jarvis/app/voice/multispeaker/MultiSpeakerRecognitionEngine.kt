package ai.jarvis.app.voice.multispeaker

import android.content.Context
import android.util.Log
import ai.jarvis.app.voice.SpeakerVerificationEngine
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * MultiSpeakerRecognitionEngine:
 * Extracts biometric voice embeddings, performs speaker diarization,
 * identifies enrolled vs unknown speakers, and detects speaker transitions.
 */
class MultiSpeakerRecognitionEngine(
    context: Context,
    private val verificationEngine: SpeakerVerificationEngine = SpeakerVerificationEngine(context)
) {

    companion object {
        private const val TAG = "MultiSpeakerEngine"
        const val FEATURE_DIM = SpeakerVerificationEngine.FEATURE_DIM
        private const val MIN_SAMPLES_FOR_DIARIZATION = 16000 // 1 sec at 16kHz
    }

    private var lastIdentifiedSpeakerId: String? = null
    private val profileRepo = MultiVoiceProfileRepository(context)

    /**
     * Extracts a normalized 24-dimensional acoustic voice embedding from PCM audio.
     */
    fun extractEmbedding(pcmSamples: ShortArray): FloatArray {
        return verificationEngine.extractAcousticFeatures(pcmSamples)
    }

    /**
     * Identifies which speaker produced the given audio using all enrolled profiles in the repository.
     */
    fun identifySpeaker(pcmSamples: ShortArray): SpeakerIdentificationResult {
        return identifySpeaker(pcmSamples, profileRepo.getAllProfiles())
    }

    /**
     * Identifies which speaker produced the given audio among enrolled profiles.
     */
    fun identifySpeaker(
        pcmSamples: ShortArray,
        enrolledProfiles: List<SpeakerProfile>
    ): SpeakerIdentificationResult {
        if (pcmSamples.isEmpty()) {
            return SpeakerIdentificationResult(
                speaker = null,
                confidence = 0f,
                state = SpeakerConfidenceState.NO_MATCH,
                isPrimaryUser = false,
                isUnknownSpeaker = true,
                details = "Empty audio buffer"
            )
        }

        if (enrolledProfiles.isEmpty()) {
            return SpeakerIdentificationResult(
                speaker = null,
                confidence = 0f,
                state = SpeakerConfidenceState.NO_MATCH,
                isPrimaryUser = false,
                isUnknownSpeaker = true,
                details = "No enrolled voice profiles in registry"
            )
        }

        // 1. Check for Multiple Speakers / Diarization Shift across audio segments
        val segments = diarizeAudio(pcmSamples, enrolledProfiles)
        val hasMultipleSpeakers = segments.size > 1 && segments.mapNotNull { it.speaker?.id }.distinct().size > 1

        val liveEmbedding = extractEmbedding(pcmSamples)

        // 2. Score live embedding against each enrolled profile
        var bestSpeaker: SpeakerProfile? = null
        var bestScore = -1f

        for (profile in enrolledProfiles) {
            if (!profile.isActive) continue
            val similarity = computeSimilarity(liveEmbedding, profile.embedding)
            if (similarity > bestScore) {
                bestScore = similarity
                bestSpeaker = profile
            }
        }

        val primaryProfile = enrolledProfiles.firstOrNull { it.role == SpeakerRole.PRIMARY_USER }
        val threshold = bestSpeaker?.confidenceThreshold ?: 0.65f

        val state = when {
            hasMultipleSpeakers -> SpeakerConfidenceState.MULTIPLE_SPEAKERS
            bestScore >= (threshold + 0.08f) -> SpeakerConfidenceState.HIGH_CONFIDENCE
            bestScore >= (threshold - 0.05f) -> SpeakerConfidenceState.MEDIUM_CONFIDENCE
            bestScore >= 0.35f -> SpeakerConfidenceState.LOW_CONFIDENCE
            else -> SpeakerConfidenceState.NO_MATCH
        }

        val isPrimaryUser = (bestSpeaker?.role == SpeakerRole.PRIMARY_USER) && (bestScore >= threshold)
        val isUnknown = bestSpeaker == null || bestScore < threshold

        val resolvedSpeaker = if (isUnknown) null else bestSpeaker
        val speakerChanged = (resolvedSpeaker?.id != null && resolvedSpeaker.id != lastIdentifiedSpeakerId)
        if (resolvedSpeaker != null) {
            lastIdentifiedSpeakerId = resolvedSpeaker.id
        }

        val details = if (resolvedSpeaker != null) {
            "Speaker '${resolvedSpeaker.name}' (${resolvedSpeaker.role}) recognized with score=${"%.2f".format(bestScore)}, state=$state"
        } else {
            "Unknown speaker (top score=${"%.2f".format(bestScore)}, threshold=${"%.2f".format(threshold)}, state=$state)"
        }

        Log.d(TAG, details)

        return SpeakerIdentificationResult(
            speaker = resolvedSpeaker,
            confidence = bestScore.coerceIn(0f, 1f),
            state = state,
            isPrimaryUser = isPrimaryUser,
            isUnknownSpeaker = isUnknown,
            isDiarizationChange = speakerChanged,
            details = details
        )
    }

    /**
     * Splits long utterances into segments to detect if two people spoke in sequence or overlapped.
     */
    fun diarizeAudio(
        pcmSamples: ShortArray,
        enrolledProfiles: List<SpeakerProfile>
    ): List<SpeakerDiarizationSegment> {
        val list = mutableListOf<SpeakerDiarizationSegment>()
        if (pcmSamples.size < MIN_SAMPLES_FOR_DIARIZATION) {
            val live = extractEmbedding(pcmSamples)
            val top = findBestMatch(live, enrolledProfiles)
            list.add(SpeakerDiarizationSegment(top.first, 0, pcmSamples.size, top.second, top.first?.role == SpeakerRole.PRIMARY_USER))
            return list
        }

        // Split into 2 halves for sequence detection (e.g. Person A speaks then Person B speaks)
        val mid = pcmSamples.size / 2
        val half1 = pcmSamples.copyOfRange(0, mid)
        val half2 = pcmSamples.copyOfRange(mid, pcmSamples.size)

        val emb1 = extractEmbedding(half1)
        val emb2 = extractEmbedding(half2)

        val top1 = findBestMatch(emb1, enrolledProfiles)
        val top2 = findBestMatch(emb2, enrolledProfiles)

        list.add(SpeakerDiarizationSegment(top1.first, 0, mid, top1.second, top1.first?.role == SpeakerRole.PRIMARY_USER))
        list.add(SpeakerDiarizationSegment(top2.first, mid, pcmSamples.size, top2.second, top2.first?.role == SpeakerRole.PRIMARY_USER))

        return list
    }

    private fun findBestMatch(embedding: FloatArray, profiles: List<SpeakerProfile>): Pair<SpeakerProfile?, Float> {
        var best: SpeakerProfile? = null
        var maxSim = -1f
        for (p in profiles) {
            if (!p.isActive) continue
            val sim = computeSimilarity(embedding, p.embedding)
            if (sim > maxSim) {
                maxSim = sim
                best = p
            }
        }
        val threshold = best?.confidenceThreshold ?: 0.65f
        return if (maxSim >= threshold) Pair(best, maxSim) else Pair(null, maxSim)
    }

    /**
     * Computes similarity between a live embedding and an enrolled profile embedding.
     */
    fun computeSimilarity(sample: FloatArray, enrolled: FloatArray): Float {
        val dim = minOf(sample.size, enrolled.size)
        if (dim < 10) return 0f

        // 1. Pearson correlation across spectral and timbre features
        var meanS = 0f
        var meanE = 0f
        for (i in 0 until dim) {
            meanS += sample[i]
            meanE += enrolled[i]
        }
        meanS /= dim
        meanE /= dim

        var num = 0f
        var denS = 0f
        var denE = 0f
        for (i in 0 until dim) {
            val ds = sample[i] - meanS
            val de = enrolled[i] - meanE
            num += ds * de
            denS += ds * ds
            denE += de * de
        }
        val den = sqrt(denS * denE).coerceAtLeast(1e-6f)
        val pearson = (num / den).coerceIn(-1f, 1f)

        // 2. Cosine similarity
        var dot = 0f
        var normS = 0f
        var normE = 0f
        for (i in 0 until dim) {
            dot += sample[i] * enrolled[i]
            normS += sample[i] * sample[i]
            normE += enrolled[i] * enrolled[i]
        }
        val cosine = (dot / (sqrt(normS * normE).coerceAtLeast(1e-6f))).coerceIn(-1f, 1f)

        // 3. Pitch penalty (F0 is at index 0)
        val pitchDiff = abs(sample[0] - enrolled[0])
        val pitchPenalty = (pitchDiff * 1.5f).coerceAtMost(0.35f)

        // Combined biometric score
        val baseScore = (pearson * 0.55f) + (cosine * 0.45f)
        return (baseScore - pitchPenalty).coerceIn(0f, 1f)
    }

    fun resetSession() {
        lastIdentifiedSpeakerId = null
    }
}
