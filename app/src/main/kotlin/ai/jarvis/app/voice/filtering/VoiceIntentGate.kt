package ai.jarvis.app.voice.filtering

import android.content.Context
import android.util.Log
import ai.jarvis.app.voice.VoiceProfileRepository
import ai.jarvis.app.voice.SpeakerVerificationEngine
import ai.jarvis.app.voice.SpeakerMatchType

class VoiceIntentGate(
    private val context: Context,
    val wakeWordManager: WakeWordManager = WakeWordManager(context),
    val audioContextAnalyzer: AudioContextAnalyzer = AudioContextAnalyzer(context),
    val conversationTurnManager: ConversationTurnManager = ConversationTurnManager(),
    private val voiceProfileRepo: VoiceProfileRepository = VoiceProfileRepository(context),
    private val speakerEngine: SpeakerVerificationEngine = SpeakerVerificationEngine(context, voiceProfileRepo)
) {

    companion object {
        private const val TAG = "VoiceIntentGate"

        // Common command trigger words in Hinglish and English
        private val COMMAND_VERBS = listOf(
            "karo", "kar do", "khol", "kholo", "chalao", "band karo", "batao", "dikhao",
            "search", "open", "turn on", "turn off", "check", "call", "message", "play"
        )
    }

    /**
     * Executes the mandatory 3-Stage Voice Filtering pipeline:
     * Stage A: Audio Detection
     * Stage B: Speaker & Context Filtering
     * Stage C: Intent Classification
     */
    fun evaluateUtterance(spokenText: String, audioSamples: ShortArray? = null): VoiceGateDecision {
        val raw = spokenText.trim()
        if (raw.isBlank()) {
            return VoiceGateDecision(
                isAccepted = false,
                intentType = VoiceIntentType.UNCERTAIN_SPEECH,
                cleanedText = "",
                reason = "Stage A: Empty audio input",
                shouldActivateGemini = false
            )
        }

        // 1. Check for Emergency Stop Command
        if (wakeWordManager.isStopCommand(raw)) {
            conversationTurnManager.resetToWakeWordMode()
            ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logVoiceEvent(
                "Emergency Stop Detected",
                "Text: '$raw' -> Silencing assistant and resetting conversation turn state"
            )
            return VoiceGateDecision(
                isAccepted = true,
                intentType = VoiceIntentType.STOP_COMMAND,
                cleanedText = raw,
                reason = "Stop command detected - immediate operation halt",
                shouldActivateGemini = true
            )
        }

        val hasWakeWord = wakeWordManager.hasWakeWord(raw)
        val inActiveConversation = conversationTurnManager.isInActiveConversation()

        // 2. STAGE B: Speaker & Media Context Filtering
        // Check if media (YouTube, Spotify) is playing and audio is background media chatter
        if (audioContextAnalyzer.isLikelyMediaAudio(raw, hasWakeWord)) {
            Log.d(TAG, "Suppressed utterance as MEDIA_AUDIO (YouTube/music is active): '$raw'")
            ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logMediaEvent(
                "Media Audio Suppressed",
                "Utterance: '$raw' suppressed during active media playback without wake word"
            )
            return VoiceGateDecision(
                isAccepted = false,
                intentType = VoiceIntentType.MEDIA_AUDIO,
                cleanedText = raw,
                reason = "Background media playback detected without explicit wake phrase",
                shouldActivateGemini = false
            )
        }

        // Check Registered Speaker Biometrics where enrolled and active
        if (voiceProfileRepo.isEnrolled() && voiceProfileRepo.isRegisteredSpeakerOnly() && audioSamples != null && audioSamples.size >= 1600) {
            val eval = speakerEngine.verifySpeaker(audioSamples)
            if (eval.matchType != SpeakerMatchType.REGISTERED_USER) {
                Log.w(TAG, "Rejected utterance: speaker did not match registered owner (${eval.matchType}, conf=${eval.confidence})")
                ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logVoiceEvent(
                    "Third-Party Speaker Rejected",
                    "Text: '$raw', MatchType=${eval.matchType}, Confidence=${eval.confidence}"
                )
                return VoiceGateDecision(
                    isAccepted = false,
                    intentType = VoiceIntentType.BACKGROUND_SPEECH,
                    cleanedText = raw,
                    reason = "Third-party speaker rejected by biometric filter",
                    shouldActivateGemini = false
                )
            }
        }

        // 3. STAGE C: Intent Classification
        val cleaned = if (hasWakeWord) wakeWordManager.stripWakeWord(raw) else raw
        val lowerClean = cleaned.lowercase()

        // Case 1: Direct Wake Word Command
        if (hasWakeWord) {
            conversationTurnManager.onUserAddressedJarvis()
            ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logVoiceEvent(
                "Wake Word Command Accepted",
                "Raw: '$raw' -> Cleaned: '$cleaned' (Wake Word Present)"
            )
            if (cleaned.isBlank() || cleaned.equals("jarvis", ignoreCase = true) || cleaned.equals("opera", ignoreCase = true)) {
                return VoiceGateDecision(
                    isAccepted = true,
                    intentType = VoiceIntentType.WAKE_WORD,
                    cleanedText = "Hello",
                    reason = "Wake word detected without follow-on command",
                    shouldActivateGemini = true
                )
            }
            return VoiceGateDecision(
                isAccepted = true,
                intentType = VoiceIntentType.DIRECT_COMMAND,
                cleanedText = cleaned,
                reason = "Direct command addressed to JARVIS with wake word",
                shouldActivateGemini = true
            )
        }

        // Case 2: In Active Multi-Turn Conversation Window
        if (inActiveConversation) {
            conversationTurnManager.onUserAddressedJarvis()
            val isFollowUp = isLikelyFollowUpOrResponse(lowerClean)
            val intent = if (isFollowUp) VoiceIntentType.FOLLOW_UP_COMMAND else VoiceIntentType.RESPONSE_TO_JARVIS
            ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logVoiceEvent(
                "Active Conversation Turn Accepted",
                "Text: '$cleaned' ($intent) inside active conversation window"
            )
            return VoiceGateDecision(
                isAccepted = true,
                intentType = intent,
                cleanedText = cleaned,
                reason = "Multi-turn interaction within active conversation window",
                shouldActivateGemini = true
            )
        }

        // Case 3: Outside conversation and NO wake word -> Background Speech to be IGNORED!
        Log.d(TAG, "Ignored ambient speech (no wake word, not in conversation): '$raw'")
        ai.jarvis.app.diagnostics.DeveloperDiagnosticsEngine.logVoiceEvent(
            "Ambient Speech Ignored",
            "Text: '$raw' (Wake word mode active, no wake phrase detected)"
        )
        return VoiceGateDecision(
            isAccepted = false,
            intentType = VoiceIntentType.BACKGROUND_SPEECH,
            cleanedText = raw,
            reason = "Ambient speech ignored (wake word mode active)",
            shouldActivateGemini = false
        )
    }

    private fun isLikelyFollowUpOrResponse(lowerText: String): Boolean {
        val shortResponses = listOf("haan", "ha", "nahi", "theek hai", "ok", "yes", "no", "batao", "kar de", "dikhao", "suno")
        if (shortResponses.any { lowerText.startsWith(it) || lowerText == it }) return true
        return COMMAND_VERBS.any { lowerText.contains(it) }
    }
}
