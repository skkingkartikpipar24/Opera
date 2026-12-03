package ai.jarvis.app.voice.filtering

enum class VoiceIntentType {
    DIRECT_COMMAND,
    FOLLOW_UP_COMMAND,
    RESPONSE_TO_JARVIS,
    NORMAL_CONVERSATION,
    BACKGROUND_SPEECH,
    MEDIA_AUDIO,
    UNCERTAIN_SPEECH,
    WAKE_WORD,
    STOP_COMMAND
}

enum class ListeningOperatingMode {
    WAKE_WORD_MODE,
    ACTIVE_CONVERSATION_MODE
}

data class VoiceGateDecision(
    val isAccepted: Boolean,
    val intentType: VoiceIntentType,
    val cleanedText: String,
    val reason: String,
    val shouldActivateGemini: Boolean
)
