package ai.jarvis.app.model

enum class JarvisVoiceState(
    val label: String,
    val subText: String
) {
    IDLE("AWAITING VOICE COMMAND", "Tap core or prompt below"),
    LISTENING("LISTENING...", "Acoustic sensor active"),
    PROCESSING("NEURAL PROCESSING...", "Evaluating synthetic query context"),
    RESPONDING("SYNTHESIZING SPEECH...", "Delivering vocal audio response")
}

enum class JarvisScreen(
    val title: String,
    val subtitle: String
) {
    ONBOARDING("ONBOARDING", "SETUP & INITIALIZATION"),
    CONVERSATION("CONVERSATION", "DIRECT ENCRYPTED CHANNEL"),
    SETTINGS("SETTINGS", "SYSTEM PREFERENCES"),
    PERMISSIONS("PERMISSION CENTER", "DEVICE ACCESS & PRIVACY SUITE"),
    PERMISSION_DETAIL("PERMISSION INSPECTOR", "SECURITY & RATIONALE AUDIT"),
    PRIVACY_CONTROLS("PRIVACY CONTROLS", "EXCLUSIONS & HARDWARE SENSORS"),
    FLOATING_POSE_STUDIO("POSE STUDIO", "CUSTOMIZE FLOATING CHARACTER"),
    IDENTITY_SETUP("IDENTITY SETUP", "PERSONA & BEHAVIOUR REGISTRATION"),
    EDIT_PANEL("EDIT PANEL", "SYSTEM CUSTOMIZATION WORKSPACE"),
    MEMORY_BAR("MEMORY BAR", "PERMANENT AI + USER MEMORY VAULT")
}

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: String
)

data class QuickShortcut(
    val id: String,
    val title: String,
    val category: String,
    val iconDescription: String
)

data class SystemTelemetry(
    val neuralCoreStatus: String = "OPERATIONAL // L1",
    val latencyMs: Int = 8,
    val memoryUsageMb: Int = 142,
    val memoryTotalMb: Int = 4096,
    val activeRoutines: Int = 4,
    val acousticEngine: String = "Neural HiFi 48kHz",
    val contextWindow: String = "8,192 tokens"
)
