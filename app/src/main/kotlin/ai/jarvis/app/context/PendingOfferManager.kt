package ai.jarvis.app.context

enum class OfferType {
    NOTIFICATION_DETAILS,
    APP_OPTIONS,
    BATTERY_OPTIMIZATION,
    SYSTEM_SETTING,
    FILE_DETAILS,
    GENERAL_ACTION
}

enum class OfferStatus {
    OFFERED,
    ACCEPTED,
    DECLINED,
    EXPIRED
}

data class PendingOffer(
    val id: String,
    val offerType: OfferType,
    val relatedEntity: String, // e.g., "CURRENT_NOTIFICATIONS", "WHATSAPP_NOTIFICATIONS"
    val originalRequest: String,
    val offeredToolName: String, // e.g., "read_notifications"
    val offeredArguments: Map<String, Any?> = emptyMap(),
    val relatedSnapshotId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val expirationMs: Long = 120_000L, // 2 minutes expiration
    var status: OfferStatus = OfferStatus.OFFERED
) {
    fun isExpired(): Boolean = (System.currentTimeMillis() - timestamp) > expirationMs
}

data class OfferResolutionResult(
    val isResolved: Boolean,
    val isAccepted: Boolean,
    val offer: PendingOffer? = null,
    val resolvedToolName: String? = null,
    val resolvedArguments: Map<String, Any?> = emptyMap()
)

class PendingOfferManager {

    companion object {
        val instance = PendingOfferManager()

        private val ACCEPTANCE_PATTERNS = listOf(
            Regex("""(?i)\b(batao|bata do|bataiye|ha|haan|yes|yeah|sure|ok|theek hai|karo|kar do|kar dijiye|dikhao|dikhaye|show me|open|read|padho|details|aur batao|aur details do)\b"""),
            Regex("""(?i)\b(kaun kaun se|kya kya aaya|kya aaya|kya notification|batao to|batao na|bata do na)\b"""),
            Regex("""(?i)\b(isko batao|woh dikhao|pehle wali cheez|iska summary|uski details)\b""")
        )

        private val DECLINE_PATTERNS = listOf(
            Regex("""(?i)\b(nahi|rehne do|mat batao|no|nope|cancel|baad mein|chhod do|zarurat nahi)\b""")
        )
    }

    private var activeOffer: PendingOffer? = null

    fun registerOffer(
        offerType: OfferType,
        relatedEntity: String,
        originalRequest: String,
        offeredToolName: String,
        offeredArguments: Map<String, Any?> = emptyMap(),
        relatedSnapshotId: String? = null
    ): PendingOffer {
        val offer = PendingOffer(
            id = "offer_${System.currentTimeMillis()}",
            offerType = offerType,
            relatedEntity = relatedEntity,
            originalRequest = originalRequest,
            offeredToolName = offeredToolName,
            offeredArguments = offeredArguments,
            relatedSnapshotId = relatedSnapshotId
        )
        activeOffer = offer
        return offer
    }

    fun getActiveOffer(): PendingOffer? {
        val offer = activeOffer ?: return null
        if (offer.isExpired() || offer.status != OfferStatus.OFFERED) {
            activeOffer = null
            return null
        }
        return offer
    }

    fun hasPendingOffer(): Boolean = getActiveOffer() != null

    fun evaluateOfferResponse(userPrompt: String): OfferResolutionResult {
        val offer = getActiveOffer() ?: return OfferResolutionResult(isResolved = false, isAccepted = false)
        val cleanPrompt = userPrompt.trim()

        // Check explicit decline
        if (DECLINE_PATTERNS.any { it.containsMatchIn(cleanPrompt) }) {
            offer.status = OfferStatus.DECLINED
            activeOffer = null
            return OfferResolutionResult(
                isResolved = true,
                isAccepted = false,
                offer = offer
            )
        }

        // Check acceptance
        val isAcceptance = ACCEPTANCE_PATTERNS.any { it.containsMatchIn(cleanPrompt) } ||
                cleanPrompt.length <= 15 // Short conversational responses (e.g. "haan", "batao", "kaun se?")

        if (isAcceptance) {
            offer.status = OfferStatus.ACCEPTED
            activeOffer = null
            return OfferResolutionResult(
                isResolved = true,
                isAccepted = true,
                offer = offer,
                resolvedToolName = offer.offeredToolName,
                resolvedArguments = offer.offeredArguments
            )
        }

        return OfferResolutionResult(isResolved = false, isAccepted = false)
    }

    fun clearOffer() {
        activeOffer = null
    }
}
