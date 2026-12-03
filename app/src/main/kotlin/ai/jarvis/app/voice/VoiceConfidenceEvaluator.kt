package ai.jarvis.app.voice

enum class SpeakerMatchType {
    REGISTERED_USER,
    UNCERTAIN_SPEAKER,
    UNKNOWN_SPEAKER
}

data class SpeakerVerificationResult(
    val matchType: SpeakerMatchType,
    val confidence: Float,
    val details: String
)

class VoiceConfidenceEvaluator {

    companion object {
        const val HIGH_CONFIDENCE_THRESHOLD = 0.72f
        const val UNCERTAIN_THRESHOLD = 0.50f
    }

    fun evaluate(similarity: Float): SpeakerVerificationResult {
        return when {
            similarity >= HIGH_CONFIDENCE_THRESHOLD -> {
                SpeakerVerificationResult(
                    matchType = SpeakerMatchType.REGISTERED_USER,
                    confidence = similarity,
                    details = "Acoustic signature strongly matches enrolled speaker."
                )
            }
            similarity >= UNCERTAIN_THRESHOLD -> {
                SpeakerVerificationResult(
                    matchType = SpeakerMatchType.UNCERTAIN_SPEAKER,
                    confidence = similarity,
                    details = "Speaker voice features partially match enrolled template. Manual confirmation advised."
                )
            }
            else -> {
                SpeakerVerificationResult(
                    matchType = SpeakerMatchType.UNKNOWN_SPEAKER,
                    confidence = similarity,
                    details = "Acoustic properties do not match enrolled voice template."
                )
            }
        }
    }
}
