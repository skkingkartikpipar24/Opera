package ai.jarvis.app.voice.multispeaker

import android.content.Context
import android.util.Log
import ai.jarvis.app.voice.filtering.AudioContextAnalyzer
import ai.jarvis.app.voice.filtering.WakeWordManager
import ai.jarvis.app.voice.filtering.ConversationTurnManager

data class SpeakerIntentDecision(
    val category: SpeakerIntentCategory,
    val speakerResult: SpeakerIdentificationResult,
    val priorityEvaluation: SpeakerPriorityEvaluation,
    val isAccepted: Boolean,
    val shouldActivateGemini: Boolean,
    val cleanedText: String,
    val explanation: String
)

class SpeakerAwareIntentEngine(
    private val context: Context,
    val multiSpeakerEngine: MultiSpeakerRecognitionEngine = MultiSpeakerRecognitionEngine(context),
    val profileRepository: MultiVoiceProfileRepository = MultiVoiceProfileRepository(context),
    val priorityEngine: PrimarySpeakerPriorityEngine = PrimarySpeakerPriorityEngine(context, profileRepository),
    val contextManager: SpeakerContextManager = SpeakerContextManager(),
    private val wakeWordManager: WakeWordManager = WakeWordManager(context),
    private val audioContextAnalyzer: AudioContextAnalyzer = AudioContextAnalyzer(context),
    private val turnManager: ConversationTurnManager = ConversationTurnManager()
) {

    companion object {
        private const val TAG = "SpeakerAwareIntent"
    }

    /**
     * Evaluates incoming audio and transcribed text with multi-speaker awareness.
     */
    fun evaluate(spokenText: String, audioSamples: ShortArray?): SpeakerIntentDecision {
        val raw = spokenText.trim()
        if (raw.isBlank()) {
            val emptyResult = SpeakerIdentificationResult(null, 0f, SpeakerConfidenceState.NO_MATCH, false, true, false, "Empty")
            val eval = priorityEngine.evaluateCommandPriority(emptyResult, "")
            return SpeakerIntentDecision(
                category = SpeakerIntentCategory.UNCERTAIN_AUDIO,
                speakerResult = emptyResult,
                priorityEvaluation = eval,
                isAccepted = false,
                shouldActivateGemini = false,
                cleanedText = "",
                explanation = "Empty utterance."
            )
        }

        // 1. Emergency Stop Check
        if (wakeWordManager.isStopCommand(raw)) {
            val stopSpeaker = if (audioSamples != null) multiSpeakerEngine.identifySpeaker(audioSamples, profileRepository.getAllProfiles())
            else SpeakerIdentificationResult(null, 0.5f, SpeakerConfidenceState.MEDIUM_CONFIDENCE, false, true, false, "Stop")
            val eval = priorityEngine.evaluateCommandPriority(stopSpeaker, raw)
            return SpeakerIntentDecision(
                category = SpeakerIntentCategory.STOP_COMMAND,
                speakerResult = stopSpeaker,
                priorityEvaluation = eval,
                isAccepted = true,
                shouldActivateGemini = true,
                cleanedText = raw,
                explanation = "Emergency stop command detected."
            )
        }

        val hasWakeWord = wakeWordManager.hasWakeWord(raw)
        val cleanLower = raw.lowercase()

        // 1.1 Environmental Music / Song Intelligence Query Check
        val isMusicQuery = cleanLower.contains("kaunsa gaana") ||
                cleanLower.contains("kaun sa gana") ||
                cleanLower.contains("kaunsa song") ||
                cleanLower.contains("kaun sa song") ||
                cleanLower.contains("ye gana pehchano") ||
                cleanLower.contains("identify this song") ||
                cleanLower.contains("which song") ||
                cleanLower.contains("is gaane me") ||
                cleanLower.contains("is gaane mein") ||
                cleanLower.contains("gaane ke bol") ||
                cleanLower.contains("lyrics kya hai") ||
                cleanLower.contains("lyrics batao") ||
                cleanLower.contains("lyrics")

        if (isMusicQuery) {
            val enrolled = profileRepository.getAllProfiles()
            val speakerResult = if (audioSamples != null && audioSamples.size >= 1600 && enrolled.isNotEmpty()) {
                multiSpeakerEngine.identifySpeaker(audioSamples, enrolled)
            } else {
                SpeakerIdentificationResult(
                    speaker = null,
                    confidence = 0.8f,
                    state = SpeakerConfidenceState.MEDIUM_CONFIDENCE,
                    isPrimaryUser = true,
                    isUnknownSpeaker = false,
                    details = "Music Query"
                )
            }
            val eval = priorityEngine.evaluateCommandPriority(speakerResult, raw)
            return SpeakerIntentDecision(
                category = SpeakerIntentCategory.EXTERNAL_MUSIC_QUERY,
                speakerResult = speakerResult,
                priorityEvaluation = eval,
                isAccepted = true,
                shouldActivateGemini = true,
                cleanedText = if (hasWakeWord) wakeWordManager.stripWakeWord(raw) else raw,
                explanation = "User asking about external music/song identification."
            )
        }

        // 1.2 Environmental Audio Awareness Suppression (External Music, TV, Radio)
        val envEngine = ai.jarvis.app.voice.environmental.EnvironmentalAudioAwarenessEngine.getInstance(context)
        val envState = envEngine.audioState.value
        val isDirectCommand = cleanLower.contains("karo") || cleanLower.contains("kholo") || cleanLower.contains("chalao") ||
                cleanLower.contains("band") || cleanLower.contains("jump") || cleanLower.contains("slide") ||
                cleanLower.contains("left") || cleanLower.contains("right") || cleanLower.contains("play") ||
                cleanLower.contains("ruko") || cleanLower.contains("stop") || cleanLower.contains("home") ||
                cleanLower.contains("back") || cleanLower.contains("bhejo") || cleanLower.contains("likho") ||
                cleanLower.contains("video") || cleanLower.contains("subway") || cleanLower.contains("minecraft") ||
                cleanLower.contains("game") || cleanLower.contains("app") || cleanLower.contains("settings") ||
                hasWakeWord

        if ((envState.isMusicPlaying || envState.isBypassingCommandPipeline) && !isDirectCommand) {
            Log.d(TAG, "Suppressed external ambient audio (${envState.primarySource}): '$raw'")
            val dummy = SpeakerIdentificationResult(null, 0f, SpeakerConfidenceState.NO_MATCH, false, true, false, "External Ambient Audio")
            val eval = priorityEngine.evaluateCommandPriority(dummy, raw)
            return SpeakerIntentDecision(
                category = SpeakerIntentCategory.MEDIA_AUDIO,
                speakerResult = dummy,
                priorityEvaluation = eval,
                isAccepted = false,
                shouldActivateGemini = false,
                cleanedText = raw,
                explanation = "External audio (${envState.primarySource.displayName}) detected without wake word. Suppressed to protect command pipeline."
            )
        }

        // 2. Background Media (YouTube / Music) Filtering
        if (audioContextAnalyzer.isLikelyMediaAudio(raw, hasWakeWord) && !isDirectCommand) {
            Log.d(TAG, "Suppressed utterance as MEDIA_AUDIO: '$raw'")
            val dummy = SpeakerIdentificationResult(null, 0f, SpeakerConfidenceState.NO_MATCH, false, true, false, "Media")
            val eval = priorityEngine.evaluateCommandPriority(dummy, raw)
            return SpeakerIntentDecision(
                category = SpeakerIntentCategory.MEDIA_AUDIO,
                speakerResult = dummy,
                priorityEvaluation = eval,
                isAccepted = false,
                shouldActivateGemini = false,
                cleanedText = raw,
                explanation = "Background media playback detected without wake word."
            )
        }

        // 3. Multi-Speaker Diarization and Recognition
        val enrolled = profileRepository.getAllProfiles()
        val speakerResult = if (audioSamples != null && audioSamples.size >= 1600 && enrolled.isNotEmpty()) {
            multiSpeakerEngine.identifySpeaker(audioSamples, enrolled)
        } else {
            // If no samples or no enrolled profiles yet
            SpeakerIdentificationResult(
                speaker = null,
                confidence = 0f,
                state = SpeakerConfidenceState.NO_MATCH,
                isPrimaryUser = enrolled.isEmpty(), // If nothing enrolled, treat as primary default
                isUnknownSpeaker = enrolled.isNotEmpty(),
                details = "No audio sample buffer available for biometric matching"
            )
        }

        // 4. Command Priority Evaluation
        val priorityEval = priorityEngine.evaluateCommandPriority(speakerResult, raw)

        // 5. Intent Category Classification
        val category: SpeakerIntentCategory = when {
            hasWakeWord -> SpeakerIntentCategory.WAKE_WORD
            speakerResult.isPrimaryUser -> SpeakerIntentCategory.PRIMARY_USER_COMMAND
            speakerResult.speaker != null -> SpeakerIntentCategory.ENROLLED_SECONDARY_SPEAKER
            turnManager.isInActiveConversation() -> SpeakerIntentCategory.DIRECT_RESPONSE_TO_JARVIS
            speakerResult.isUnknownSpeaker -> SpeakerIntentCategory.UNKNOWN_SPEAKER
            else -> SpeakerIntentCategory.NORMAL_CONVERSATION
        }

        val isAccepted = when (priorityEval.decision) {
            CommandPriorityDecision.ALLOW_PRIMARY_EXECUTION -> true
            CommandPriorityDecision.ALLOW_SECONDARY_EXECUTION -> true
            CommandPriorityDecision.ALLOW_CONVERSATION_ONLY -> true
            CommandPriorityDecision.BLOCK_TASK_IN_PROGRESS -> false
            CommandPriorityDecision.BLOCK_PERMISSION_DENIED -> false
            CommandPriorityDecision.BLOCK_UNKNOWN_SPEAKER -> false
        }

        val shouldActivateGemini = isAccepted && (category != SpeakerIntentCategory.BACKGROUND_CONVERSATION && category != SpeakerIntentCategory.MEDIA_AUDIO)

        val cleaned = if (hasWakeWord) wakeWordManager.stripWakeWord(raw) else raw

        val decision = SpeakerIntentDecision(
            category = category,
            speakerResult = speakerResult,
            priorityEvaluation = priorityEval,
            isAccepted = isAccepted,
            shouldActivateGemini = shouldActivateGemini,
            cleanedText = cleaned,
            explanation = priorityEval.explanation
        )

        Log.i(TAG, "SpeakerAwareIntent: Category=$category, Speaker='${speakerResult.speaker?.name ?: "Unknown"}', Decision=${priorityEval.decision}, ActivateGemini=$shouldActivateGemini")

        return decision
    }
}
