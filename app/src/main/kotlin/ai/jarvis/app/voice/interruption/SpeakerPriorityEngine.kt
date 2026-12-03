package ai.jarvis.app.voice.interruption

import android.content.Context
import android.util.Log
import ai.jarvis.app.voice.SpeakerMatchType
import ai.jarvis.app.voice.SpeakerVerificationEngine
import ai.jarvis.app.voice.VoiceProfileRepository

enum class BargeInDecision {
    INTERRUPT_ALLOWED,
    INTERRUPT_IGNORED_DIFFERENT_SPEAKER,
    INTERRUPT_ALLOWED_UNENROLLED
}

data class BargeInEvaluation(
    val decision: BargeInDecision,
    val confidence: Float,
    val details: String
)

/**
 * SpeakerPriorityEngine: Evaluates whether an incoming voice interruption originates
 * from the authorized registered owner. Background TV voices and third-party chatter
 * are filtered out so that assistant speech is not unnecessarily halted.
 */
class SpeakerPriorityEngine(
    context: Context,
    private val verificationEngine: SpeakerVerificationEngine = SpeakerVerificationEngine(context),
    private val profileRepo: VoiceProfileRepository = VoiceProfileRepository(context)
) {

    companion object {
        private const val TAG = "SpeakerPriorityEngine"
    }

    fun evaluateBargeIn(audioSamples: ShortArray): BargeInEvaluation {
        if (!verificationEngine.isEnrolled()) {
            // If user has not enrolled their voice profile yet, permit barge-in from any speaker
            return BargeInEvaluation(
                decision = BargeInDecision.INTERRUPT_ALLOWED_UNENROLLED,
                confidence = 1.0f,
                details = "No speaker profile registered; interruption allowed."
            )
        }

        val result = verificationEngine.verifySpeaker(audioSamples)
        Log.d(TAG, "Barge-in speaker verification: ${result.matchType} (confidence: ${result.confidence})")

        return if (result.matchType == SpeakerMatchType.REGISTERED_USER) {
            BargeInEvaluation(
                decision = BargeInDecision.INTERRUPT_ALLOWED,
                confidence = result.confidence,
                details = "Verified registered speaker; executing barge-in interrupt."
            )
        } else {
            BargeInEvaluation(
                decision = BargeInDecision.INTERRUPT_IGNORED_DIFFERENT_SPEAKER,
                confidence = result.confidence,
                details = "Interruption ignored: Speaker does not match enrolled user profile."
            )
        }
    }
}
