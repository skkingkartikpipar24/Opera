package ai.jarvis.app.voice.multispeaker

import android.content.Context
import android.util.Log
import ai.jarvis.app.voice.EnrollmentStep
import ai.jarvis.app.voice.SpeakerVerificationEngine
import java.util.UUID

class MultiVoiceEnrollmentManager(
    private val context: Context,
    val repository: MultiVoiceProfileRepository = MultiVoiceProfileRepository(context),
    private val verificationEngine: SpeakerVerificationEngine = SpeakerVerificationEngine(context)
) {

    companion object {
        private const val TAG = "MultiVoiceEnrollmentMgr"

        val ENROLLMENT_PROMPTS = listOf(
            EnrollmentStep(1, "Suno Opera, main tumhara owner hoon.", "सुनो ओपेरा, मैं तुम्हारा ओनर हूँ।"),
            EnrollmentStep(2, "Opera, mera phone manage karo aur har command follow karo.", "ओपेरा, मेरा फोन मैनेज करो और हर कमांड फॉलो करो।"),
            EnrollmentStep(3, "Suno Opera, meri aawaz verify karo aur system lock karo.", "सुनो ओपेरा, मेरी आवाज़ वेरीफाई करो और सिस्टम लॉक करो।")
        )
    }

    private val collectedVectors = mutableListOf<FloatArray>()
    private var currentStep = 0
    private var enrollingName: String = "Primary User"
    private var enrollingRole: SpeakerRole = SpeakerRole.PRIMARY_USER
    private var hasConsent: Boolean = false

    fun startEnrollment(speakerName: String, role: SpeakerRole, consentGiven: Boolean): Boolean {
        if (!consentGiven) {
            Log.w(TAG, "Enrollment aborted: Person's explicit knowledge and consent is mandatory.")
            return false
        }
        enrollingName = speakerName.trim().ifBlank { "Speaker ${repository.getAllProfiles().size + 1}" }
        enrollingRole = role
        hasConsent = true
        collectedVectors.clear()
        currentStep = 0
        Log.i(TAG, "Started voice enrollment for '$enrollingName' as $enrollingRole.")
        return true
    }

    fun getCurrentPrompt(): EnrollmentStep? {
        return if (currentStep < ENROLLMENT_PROMPTS.size) ENROLLMENT_PROMPTS[currentStep] else null
    }

    fun getCurrentStepIndex(): Int = currentStep

    fun getTotalSteps(): Int = ENROLLMENT_PROMPTS.size

    fun submitAudioSample(pcmSamples: ShortArray): Boolean {
        if (!hasConsent || pcmSamples.isEmpty()) return false

        val features = verificationEngine.extractAcousticFeatures(pcmSamples)
        collectedVectors.add(features)
        currentStep++
        Log.d(TAG, "Captured sample for '$enrollingName' - step $currentStep / ${ENROLLMENT_PROMPTS.size}")

        if (currentStep >= ENROLLMENT_PROMPTS.size) {
            finalizeEnrollment()
            return true
        }
        return false
    }

    fun isComplete(): Boolean = currentStep >= ENROLLMENT_PROMPTS.size

    private fun finalizeEnrollment(): SpeakerProfile? {
        if (collectedVectors.isEmpty()) return null

        val dim = MultiSpeakerRecognitionEngine.FEATURE_DIM
        val centroid = FloatArray(dim)

        for (vec in collectedVectors) {
            for (i in 0 until dim) {
                centroid[i] += vec[i]
            }
        }

        val count = collectedVectors.size.toFloat()
        for (i in 0 until dim) {
            centroid[i] /= count
        }

        // L2 Normalize
        var sumSquares = 0f
        for (f in centroid) sumSquares += f * f
        val norm = kotlin.math.sqrt(sumSquares).coerceAtLeast(0.0001f)
        for (i in 0 until dim) {
            centroid[i] /= norm
        }

        val profileId = if (enrollingRole == SpeakerRole.PRIMARY_USER && repository.getPrimarySpeakerId() != null) {
            repository.getPrimarySpeakerId()!!
        } else {
            "speaker-${UUID.randomUUID().toString().take(8)}"
        }

        val profile = SpeakerProfile(
            id = profileId,
            name = enrollingName,
            role = enrollingRole,
            embedding = centroid,
            enrolledAt = System.currentTimeMillis(),
            confidenceThreshold = if (enrollingRole == SpeakerRole.PRIMARY_USER) 0.68f else 0.62f,
            isActive = true
        )

        repository.saveProfile(profile)
        Log.i(TAG, "Successfully enrolled speaker profile: '${profile.name}' (${profile.role}). Total profiles: ${repository.getAllProfiles().size}")

        hasConsent = false
        collectedVectors.clear()
        currentStep = 0
        return profile
    }

    fun cancelEnrollment() {
        collectedVectors.clear()
        currentStep = 0
        hasConsent = false
        Log.i(TAG, "Enrollment cancelled.")
    }
}
