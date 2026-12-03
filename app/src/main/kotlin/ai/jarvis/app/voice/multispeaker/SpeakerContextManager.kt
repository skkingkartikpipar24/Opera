package ai.jarvis.app.voice.multispeaker

import android.util.Log

data class SpeakerTurn(
    val speakerId: String,
    val speakerName: String,
    val userPrompt: String,
    val assistantResponse: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class SpeakerSessionContext(
    val speakerId: String,
    val speakerName: String,
    val turns: MutableList<SpeakerTurn> = mutableListOf(),
    var lastActiveTimestamp: Long = System.currentTimeMillis()
)

class SpeakerContextManager {

    companion object {
        private const val TAG = "SpeakerContextManager"
        const val UNKNOWN_SPEAKER_ID = "speaker-unknown"
        private const val MAX_TURNS_PER_SPEAKER = 10
        private const val CONTEXT_EXPIRATION_MS = 300000L // 5 mins
    }

    private val sessions: MutableMap<String, SpeakerSessionContext> = mutableMapOf()
    private var lastActiveSpeakerId: String? = null

    @Synchronized
    fun getOrCreateContext(speaker: SpeakerProfile?): SpeakerSessionContext {
        val id = speaker?.id ?: UNKNOWN_SPEAKER_ID
        val name = speaker?.name ?: "Unknown Speaker"

        val existing = sessions[id]
        val now = System.currentTimeMillis()

        return if (existing != null) {
            // Check session timeout
            if (now - existing.lastActiveTimestamp > CONTEXT_EXPIRATION_MS) {
                existing.turns.clear()
            }
            existing.lastActiveTimestamp = now
            lastActiveSpeakerId = id
            existing
        } else {
            val created = SpeakerSessionContext(speakerId = id, speakerName = name)
            sessions[id] = created
            lastActiveSpeakerId = id
            created
        }
    }

    @Synchronized
    fun recordTurn(speaker: SpeakerProfile?, prompt: String, response: String) {
        val ctx = getOrCreateContext(speaker)
        val turn = SpeakerTurn(
            speakerId = ctx.speakerId,
            speakerName = ctx.speakerName,
            userPrompt = prompt,
            assistantResponse = response
        )
        ctx.turns.add(turn)
        if (ctx.turns.size > MAX_TURNS_PER_SPEAKER) {
            ctx.turns.removeAt(0)
        }
        ctx.lastActiveTimestamp = System.currentTimeMillis()
        Log.d(TAG, "Recorded turn for ${ctx.speakerName} (History size: ${ctx.turns.size})")
    }

    @Synchronized
    fun getSpeakerHistory(speaker: SpeakerProfile?): List<SpeakerTurn> {
        val id = speaker?.id ?: UNKNOWN_SPEAKER_ID
        return sessions[id]?.turns?.toList() ?: emptyList()
    }

    @Synchronized
    fun formatContextForGemini(speaker: SpeakerProfile?): String {
        val history = getSpeakerHistory(speaker)
        if (history.isEmpty()) return ""

        val speakerName = speaker?.name ?: "Unknown Speaker"
        val sb = StringBuilder()
        sb.append("Recent conversation history with $speakerName:\n")
        for (turn in history.takeLast(4)) {
            sb.append("User ($speakerName): ${turn.userPrompt}\n")
            sb.append("JARVIS: ${turn.assistantResponse}\n")
        }
        return sb.toString()
    }

    fun getLastActiveSpeakerId(): String? = lastActiveSpeakerId

    @Synchronized
    fun clearSpeakerContext(speakerId: String) {
        sessions.remove(speakerId)
    }

    @Synchronized
    fun clearAllContexts() {
        sessions.clear()
        lastActiveSpeakerId = null
    }
}
