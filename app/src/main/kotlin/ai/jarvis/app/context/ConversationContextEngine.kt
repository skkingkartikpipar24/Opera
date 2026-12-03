package ai.jarvis.app.context

import android.content.Context
import android.util.Log
import java.util.UUID

enum class TurnType {
    NEW_REQUEST,
    REPEATED_REQUEST,
    FOLLOW_UP,
    OFFER_ACCEPTANCE,
    OFFER_DECLINED,
    CORRECTION,
    DETAILS_REQUEST
}

data class TurnRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val userInput: String,
    val turnType: TurnType,
    val executedTool: String? = null,
    val toolArguments: Map<String, Any?> = emptyMap(),
    val actionResultSummary: String? = null,
    val assistantReply: String,
    val isRedundant: Boolean = false
)

data class ActiveTask(
    val taskId: String,
    val description: String,
    val status: String,
    val startTime: Long = System.currentTimeMillis()
)

/**
 * ConversationContextEngine:
 * Persistent conversation context maintainer.
 * Tracks recent instructions, verified device states, active tasks, user corrections,
 * unresolved requests, and distinguishes between turn types (new, repeated, follow-up, etc.).
 */
class ConversationContextEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "ConvContextEngine"

        @Volatile
        private var INSTANCE: ConversationContextEngine? = null

        fun getInstance(context: Context): ConversationContextEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ConversationContextEngine(context.applicationContext).also { INSTANCE = it }
            }
        }

        private val CORRECTION_PATTERNS = listOf(
            Regex("""(?i)\b(nahi|arre nahi|galat|ruko ruko|maine ye nahi bola|dusra|dusri|change karo|mera matlab)\b"""),
            Regex("""(?i)\b(torch nahi|bluetooth nahi|ye wala nahi|galat app|wrong app)\b""")
        )

        private val DETAILS_PATTERNS = listOf(
            Regex("""(?i)\b(aur batao|details do|kya kya hai|kya aaya|kaun kaun se|list batao|show me details|read all)\b""")
        )

        private val FOLLOW_UP_PRONOUNS = listOf(
            Regex("""(?i)\b(ise|isko|use|usko|wapas|dobara|aur|phir se|next|ab|ispe|uspe)\b""")
        )
    }

    private val turnHistory = mutableListOf<TurnRecord>()
    private val maxHistorySize = 30

    private var activeTask: ActiveTask? = null
    private val unresolvedRequests = mutableListOf<String>()
    private val verifiedDeviceStates = mutableMapOf<String, Any?>()

    fun classifyTurn(userInput: String, pendingOffer: PendingOffer?): TurnType {
        val cleanInput = userInput.trim().lowercase()

        // 1. Check if an offer is active and user accepted or declined
        if (pendingOffer != null) {
            val res = PendingOfferManager.instance.evaluateOfferResponse(userInput)
            if (res.isResolved) {
                return if (res.isAccepted) TurnType.OFFER_ACCEPTANCE else TurnType.OFFER_DECLINED
            }
        }

        // 2. Check for explicit correction
        if (CORRECTION_PATTERNS.any { it.containsMatchIn(cleanInput) }) {
            return TurnType.CORRECTION
        }

        // 3. Check for details request
        if (DETAILS_PATTERNS.any { it.containsMatchIn(cleanInput) }) {
            return TurnType.DETAILS_REQUEST
        }

        // 4. Check for repeated request (e.g. repeated within last 60 seconds)
        val lastTurn = getLastTurn()
        if (lastTurn != null) {
            val timeDiff = System.currentTimeMillis() - lastTurn.timestamp
            if (timeDiff < 60_000L) {
                val lastClean = lastTurn.userInput.trim().lowercase()
                if (cleanInput == lastClean || (cleanInput.length > 4 && lastClean.contains(cleanInput))) {
                    return TurnType.REPEATED_REQUEST
                }
            }
        }

        // 5. Check for follow-up / anaphora
        if (FOLLOW_UP_PRONOUNS.any { it.containsMatchIn(cleanInput) } && lastTurn != null) {
            return TurnType.FOLLOW_UP
        }

        return TurnType.NEW_REQUEST
    }

    @Synchronized
    fun recordTurn(turn: TurnRecord) {
        turnHistory.add(turn)
        if (turnHistory.size > maxHistorySize) {
            turnHistory.removeAt(0)
        }
        Log.d(TAG, "Recorded turn: [${turn.turnType}] User: '${turn.userInput}' -> Assistant: '${turn.assistantReply.take(40)}...'")
    }

    @Synchronized
    fun getLastTurn(): TurnRecord? {
        return turnHistory.lastOrNull()
    }

    @Synchronized
    fun getLastExecutedAction(): TurnRecord? {
        return turnHistory.findLast { it.executedTool != null }
    }

    @Synchronized
    fun updateDeviceState(featureName: String, stateValue: Any?) {
        verifiedDeviceStates[featureName] = stateValue
    }

    @Synchronized
    fun getVerifiedDeviceState(featureName: String): Any? {
        return verifiedDeviceStates[featureName]
    }

    @Synchronized
    fun setActiveTask(task: ActiveTask?) {
        activeTask = task
    }

    @Synchronized
    fun getActiveTask(): ActiveTask? = activeTask

    @Synchronized
    fun addUnresolvedRequest(request: String) {
        unresolvedRequests.add(request)
    }

    @Synchronized
    fun clearUnresolvedRequests() {
        unresolvedRequests.clear()
    }

    /**
     * Builds a structured summary of the recent conversation context to feed to Gemini
     */
    @Synchronized
    fun buildContextPrompt(): String {
        val sb = StringBuilder()
        sb.append("[CONVERSATION & DEVICE CONTEXT]\n")

        val last = getLastTurn()
        if (last != null) {
            sb.append("- Last User Turn: \"${last.userInput}\" (Type: ${last.turnType})\n")
            if (last.executedTool != null) {
                sb.append("- Last Action: ${last.executedTool} | Result: ${last.actionResultSummary ?: "Done"}\n")
            }
        }

        if (verifiedDeviceStates.isNotEmpty()) {
            sb.append("- Verified Device States: ")
            sb.append(verifiedDeviceStates.entries.joinToString(", ") { "${it.key}=${it.value}" })
            sb.append("\n")
        }

        val offer = PendingOfferManager.instance.getActiveOffer()
        if (offer != null) {
            sb.append("- Active Pending Offer: Type=${offer.offerType}, Entity=${offer.relatedEntity}, OfferedAction=${offer.offeredToolName}\n")
        }

        return sb.toString().trim()
    }
}
