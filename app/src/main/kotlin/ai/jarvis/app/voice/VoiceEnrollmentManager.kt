package ai.jarvis.app.voice

import android.content.Context
import android.util.Log

data class EnrollmentStep(
    val index: Int,
    val promptText: String,
    val hindiGuide: String
)

class VoiceEnrollmentManager(
    private val context: Context,
    val repository: VoiceProfileRepository = VoiceProfileRepository(context),
    private val verificationEngine: SpeakerVerificationEngine = SpeakerVerificationEngine(context, repository)
) {

    companion object {
        private const val TAG = "VoiceEnrollmentMgr"

        val ENROLLMENT_SENTENCES = listOf(
            EnrollmentStep(1, "Suno Opera, main tumhara owner hoon.", "सुनो ओपेरा, मैं तुम्हारा ओनर हूँ।"),
            EnrollmentStep(2, "Opera, mera phone manage karo aur har command follow karo.", "ओपेरा, मेरा फोन मैनेज करो और हर कमांड फॉलो करो।"),
            EnrollmentStep(3, "Suno Opera, meri aawaz verify karo aur system lock karo.", "सुनो ओपेरा, मेरी आवाज़ वेरीफाई करो और सिस्टम लॉक करो।")
        )
    }

    private val collectedVectors = mutableListOf<FloatArray>()
    private var currentStepIndex = 0

    fun startEnrollment() {
        collectedVectors.clear()
        currentStepIndex = 0
        Log.i(TAG, "Started voice enrollment session for 'Suno Opera'.")
    }

    fun getCurrentPrompt(): EnrollmentStep? {
        return if (currentStepIndex < ENROLLMENT_SENTENCES.size) {
            ENROLLMENT_SENTENCES[currentStepIndex]
        } else null
    }

    fun getCurrentStepIndex(): Int = currentStepIndex

    fun getTotalSteps(): Int = ENROLLMENT_SENTENCES.size

    fun submitAudioSample(pcmSamples: ShortArray): Boolean {
        if (pcmSamples.isEmpty()) return false

        val features = verificationEngine.extractAcousticFeatures(pcmSamples)
        collectedVectors.add(features)
        currentStepIndex++
        Log.d(TAG, "Captured sample for step $currentStepIndex / ${ENROLLMENT_SENTENCES.size}")

        if (currentStepIndex >= ENROLLMENT_SENTENCES.size) {
            finalizeEnrollment()
            return true
        }
        return false
    }

    fun isComplete(): Boolean = currentStepIndex >= ENROLLMENT_SENTENCES.size

    private fun finalizeEnrollment() {
        if (collectedVectors.isEmpty()) return

        // Compute centroid / average acoustic profile vector
        val dim = SpeakerVerificationEngine.FEATURE_DIM
        val centroid = FloatArray(dim)

        for (v in collectedVectors) {
            for (i in 0 until dim) {
                centroid[i] += v[i]
            }
        }

        val count = collectedVectors.size.toFloat()
        for (i in 0 until dim) {
            centroid[i] /= count
        }

        // L2 Normalize centroid
        var normSum = 0f
        for (f in centroid) normSum += f * f
        val norm = kotlin.math.sqrt(normSum).coerceAtLeast(0.0001f)
        for (i in 0 until dim) {
            centroid[i] /= norm
        }

        repository.saveProfile(centroid)
        // Automatically enable registered speaker only lock mode
        repository.setRegisteredSpeakerOnly(true)
        Log.i(TAG, "Voice enrollment completed successfully for 'Suno Opera' with ${collectedVectors.size} samples. Registered speaker lock activated.")
    }

    fun resetEnrollment() {
        repository.clearProfile()
        repository.setRegisteredSpeakerOnly(false)
        collectedVectors.clear()
        currentStepIndex = 0
    }
}
