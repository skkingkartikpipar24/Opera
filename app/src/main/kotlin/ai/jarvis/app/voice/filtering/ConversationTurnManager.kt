package ai.jarvis.app.voice.filtering

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ConversationTurnManager {

    companion object {
        private const val ACTIVE_CONVERSATION_TIMEOUT_MS = 25_000L // 25 seconds follow-up window
    }

    private val _operatingMode = MutableStateFlow(ListeningOperatingMode.WAKE_WORD_MODE)
    val operatingMode: StateFlow<ListeningOperatingMode> = _operatingMode.asStateFlow()

    private var lastUserTurnTimestamp: Long = 0L
    private var lastAssistantTurnTimestamp: Long = 0L
    private var isTaskPendingFollowUp: Boolean = false

    @Synchronized
    fun onUserAddressedJarvis() {
        lastUserTurnTimestamp = System.currentTimeMillis()
        _operatingMode.value = ListeningOperatingMode.ACTIVE_CONVERSATION_MODE
    }

    @Synchronized
    fun onAssistantSpoke(pendingFollowUp: Boolean = false) {
        lastAssistantTurnTimestamp = System.currentTimeMillis()
        isTaskPendingFollowUp = pendingFollowUp
        _operatingMode.value = ListeningOperatingMode.ACTIVE_CONVERSATION_MODE
    }

    @Synchronized
    fun isInActiveConversation(): Boolean {
        val now = System.currentTimeMillis()
        val elapsedSinceUser = now - lastUserTurnTimestamp
        val elapsedSinceAssistant = now - lastAssistantTurnTimestamp

        val isActive = (elapsedSinceUser <= ACTIVE_CONVERSATION_TIMEOUT_MS) ||
                (elapsedSinceAssistant <= ACTIVE_CONVERSATION_TIMEOUT_MS) ||
                isTaskPendingFollowUp

        if (!isActive && _operatingMode.value != ListeningOperatingMode.WAKE_WORD_MODE) {
            _operatingMode.value = ListeningOperatingMode.WAKE_WORD_MODE
        }
        return isActive
    }

    @Synchronized
    fun resetToWakeWordMode() {
        lastUserTurnTimestamp = 0L
        lastAssistantTurnTimestamp = 0L
        isTaskPendingFollowUp = false
        _operatingMode.value = ListeningOperatingMode.WAKE_WORD_MODE
    }
}
