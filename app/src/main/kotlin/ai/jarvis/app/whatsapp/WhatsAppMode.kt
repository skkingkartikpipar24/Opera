package ai.jarvis.app.whatsapp

enum class WhatsAppConversationMode {
    DRAFT_MODE,
    ASSISTED_CONVERSATION,
    LIMITED_AUTONOMY
}

data class WhatsAppMessageScope(
    val targetContact: String,
    val purpose: String,
    val maxTurns: Int = 4,
    val expirationTimestamp: Long = System.currentTimeMillis() + 15 * 60 * 1000L, // 15 mins default
    val allowAutonomousSend: Boolean = false
) {
    val isExpired: Boolean get() = System.currentTimeMillis() > expirationTimestamp
}

data class WhatsAppMessage(
    val sender: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isSentByJarvis: Boolean = false,
    var isVerifiedDelivered: Boolean = false
)
