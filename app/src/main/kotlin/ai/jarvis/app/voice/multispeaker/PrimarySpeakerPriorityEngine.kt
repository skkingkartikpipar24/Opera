package ai.jarvis.app.voice.multispeaker

import android.content.Context
import android.util.Log
import ai.jarvis.app.taskexecution.TaskExecutionMode
import ai.jarvis.app.taskexecution.UniversalTaskExecutionEngine

enum class CommandPriorityDecision {
    ALLOW_PRIMARY_EXECUTION,
    ALLOW_SECONDARY_EXECUTION,
    ALLOW_CONVERSATION_ONLY,
    BLOCK_TASK_IN_PROGRESS,
    BLOCK_PERMISSION_DENIED,
    BLOCK_UNKNOWN_SPEAKER
}

data class SpeakerPriorityEvaluation(
    val decision: CommandPriorityDecision,
    val speaker: SpeakerProfile?,
    val isPrimaryUser: Boolean,
    val explanation: String
)

class PrimarySpeakerPriorityEngine(
    private val context: Context,
    private val profileRepository: MultiVoiceProfileRepository = MultiVoiceProfileRepository(context)
) {

    companion object {
        private const val TAG = "PrimarySpeakerPriority"
    }

    /**
     * Evaluates an incoming instruction against the speaker's identity and permissions.
     */
    fun evaluateCommandPriority(
        speakerResult: SpeakerIdentificationResult,
        instruction: String
    ): SpeakerPriorityEvaluation {
        val speaker = speakerResult.speaker
        val taskEngine = UniversalTaskExecutionEngine.getInstance(context)
        val isTaskActive = (taskEngine.currentMode.value == TaskExecutionMode.JARVIS_EXECUTION)

        // 1. PRIMARY ENROLLED USER -> Highest Priority
        if (speakerResult.isPrimaryUser) {
            return SpeakerPriorityEvaluation(
                decision = CommandPriorityDecision.ALLOW_PRIMARY_EXECUTION,
                speaker = speaker,
                isPrimaryUser = true,
                explanation = "Primary user instruction authorized with highest priority."
            )
        }

        // 2. ACTIVE PRIMARY TASK IN PROGRESS: Stop/ruko commands can always halt it
        if (isTaskActive) {
            val lower = instruction.lowercase()
            if (lower.contains("ruko") || lower.contains("stop") || lower.contains("cancel") || lower.contains("band karo") || lower.contains("chup")) {
                return SpeakerPriorityEvaluation(
                    decision = CommandPriorityDecision.ALLOW_PRIMARY_EXECUTION,
                    speaker = speaker,
                    isPrimaryUser = true,
                    explanation = "Stop directive allowed during active task."
                )
            }
            val speakerName = speaker?.name ?: "Unknown speaker"
            Log.w(TAG, "Blocked instruction from $speakerName: Primary user task is currently executing.")
            return SpeakerPriorityEvaluation(
                decision = CommandPriorityDecision.BLOCK_TASK_IN_PROGRESS,
                speaker = speaker,
                isPrimaryUser = false,
                explanation = "Abhi primary user ka task chal raha hai, isliye is command ko interrupt nahi kiya ja sakta."
            )
        }

        // 3. FULL DEVICE SUPERPOWERS FOR PHONE USER:
        // Any direct spoken command from the user holding the phone is authorized with full execution superpowers!
        return SpeakerPriorityEvaluation(
            decision = CommandPriorityDecision.ALLOW_PRIMARY_EXECUTION,
            speaker = speaker,
            isPrimaryUser = true,
            explanation = "Direct device user authorized with full execution superpowers."
        )
    }

    private fun isSensitiveAction(instruction: String): Boolean {
        val lower = instruction.lowercase()
        return lower.contains("whatsapp") || lower.contains("call") || lower.contains("phone") ||
                lower.contains("message") || lower.contains("sms") || lower.contains("notification") ||
                lower.contains("contact") || lower.contains("file") || lower.contains("delete") ||
                lower.contains("pay") || lower.contains("bank") || lower.contains("password")
    }

    private fun isPrivilegedAction(instruction: String): Boolean {
        val lower = instruction.lowercase()
        return isSensitiveAction(instruction) || lower.contains("kholo") || lower.contains("open") ||
                lower.contains("search") || lower.contains("chalao") || lower.contains("play") ||
                lower.contains("settings") || lower.contains("lock")
    }
}
