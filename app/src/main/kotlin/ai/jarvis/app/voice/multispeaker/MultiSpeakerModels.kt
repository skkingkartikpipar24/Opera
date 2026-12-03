package ai.jarvis.app.voice.multispeaker

enum class SpeakerRole {
    PRIMARY_USER,
    FAMILY,
    FRIEND,
    GUEST
}

enum class SpeakerPermission {
    EXECUTE_SYSTEM_COMMANDS,
    ACCESS_PERSONAL_DATA,
    MEDIA_CONTROL,
    CONVERSATION_ONLY
}

enum class SpeakerConfidenceState {
    HIGH_CONFIDENCE,
    MEDIUM_CONFIDENCE,
    LOW_CONFIDENCE,
    NO_MATCH,
    MULTIPLE_SPEAKERS
}

enum class SpeakerIntentCategory {
    PRIMARY_USER_COMMAND,
    ENROLLED_SECONDARY_SPEAKER,
    DIRECT_RESPONSE_TO_JARVIS,
    NORMAL_CONVERSATION,
    BACKGROUND_CONVERSATION,
    MEDIA_AUDIO,
    EXTERNAL_MUSIC_QUERY,
    UNKNOWN_SPEAKER,
    UNCERTAIN_AUDIO,
    WAKE_WORD,
    STOP_COMMAND
}

data class SpeakerProfile(
    val id: String,
    val name: String,
    val role: SpeakerRole,
    val embedding: FloatArray,
    val enrolledAt: Long = System.currentTimeMillis(),
    val confidenceThreshold: Float = if (role == SpeakerRole.PRIMARY_USER) 0.68f else 0.62f,
    val isActive: Boolean = true,
    val permissions: Set<SpeakerPermission> = when (role) {
        SpeakerRole.PRIMARY_USER -> setOf(
            SpeakerPermission.EXECUTE_SYSTEM_COMMANDS,
            SpeakerPermission.ACCESS_PERSONAL_DATA,
            SpeakerPermission.MEDIA_CONTROL
        )
        SpeakerRole.FAMILY -> setOf(
            SpeakerPermission.MEDIA_CONTROL,
            SpeakerPermission.CONVERSATION_ONLY
        )
        SpeakerRole.FRIEND -> setOf(
            SpeakerPermission.MEDIA_CONTROL,
            SpeakerPermission.CONVERSATION_ONLY
        )
        SpeakerRole.GUEST -> setOf(
            SpeakerPermission.CONVERSATION_ONLY
        )
    }
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpeakerProfile) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

data class SpeakerIdentificationResult(
    val speaker: SpeakerProfile?,
    val confidence: Float,
    val state: SpeakerConfidenceState,
    val isPrimaryUser: Boolean,
    val isUnknownSpeaker: Boolean,
    val isDiarizationChange: Boolean = false,
    val details: String = ""
)

data class SpeakerDiarizationSegment(
    val speaker: SpeakerProfile?,
    val startSample: Int,
    val endSample: Int,
    val confidence: Float,
    val isPrimaryUser: Boolean
)
