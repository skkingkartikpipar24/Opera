package ai.jarvis.app.telephony

enum class CallState {
    IDLE,
    RINGING,
    ACTIVE,
    DISCONNECTED
}

enum class CallMode {
    CALL_ASSIST,          // Shows caller info, suggests responses, manual user control
    AI_RECEPTIONIST,      // AI handles authorized call on speakerphone with predefined purpose
    USER_ASSISTED_LIVE    // AI provides suggested answers during live call, user in control
}

data class CallMetadata(
    val callerNumber: String?,
    val callerName: String?,
    val timestamp: Long = System.currentTimeMillis(),
    var state: CallState = CallState.IDLE
)

data class CallScope(
    val authorizedContact: String,
    val purpose: String,
    val maxTurns: Int = 4,
    val expirationTimestamp: Long = System.currentTimeMillis() + 30 * 60 * 1000L // 30 min window
) {
    val isExpired: Boolean get() = System.currentTimeMillis() > expirationTimestamp
}

data class TelephonyCapabilities(
    val canDetectIncomingCalls: Boolean,
    val canControlCalls: Boolean,
    val canInjectCellularAudioDirectly: Boolean,
    val isSpeakerphoneBridgeSupported: Boolean,
    val limitationReport: String
)
