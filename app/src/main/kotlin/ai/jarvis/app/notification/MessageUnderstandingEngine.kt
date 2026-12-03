package ai.jarvis.app.notification

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.gemini.GeminiStreamEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class MessageCategory {
    QUESTION,
    ACTION_REQUEST,
    MEETING_SCHEDULE,
    CASUAL_GREETING,
    ALERT
}

data class MessageUnderstanding(
    val category: MessageCategory,
    val needsReply: Boolean,
    val urgencyScore: Float,
    val summary: String
)

class MessageUnderstandingEngine {

    fun analyzeMessage(text: String): MessageUnderstanding {
        val lower = text.lowercase().trim()
        val isQuestion = lower.contains("?") || lower.contains("kya") || lower.contains("kab") ||
                lower.contains("kahan") || lower.contains("kaise") || lower.contains("why") || lower.contains("how") || lower.contains("when")

        val isUrgent = lower.contains("urgent") || lower.contains("jaldi") || lower.contains("asap") ||
                lower.contains("emergency") || lower.contains("important")

        val isGreeting = lower.contains("hi") || lower.contains("hello") || lower.contains("namaste") ||
                lower.contains("gm") || lower.contains("good morning")

        val isSchedule = lower.contains("meet") || lower.contains("milte") || lower.contains("call") ||
                lower.contains("timing") || lower.contains("aana")

        val cat = when {
            isUrgent -> MessageCategory.ALERT
            isQuestion -> MessageCategory.QUESTION
            isSchedule -> MessageCategory.MEETING_SCHEDULE
            isGreeting -> MessageCategory.CASUAL_GREETING
            else -> MessageCategory.ACTION_REQUEST
        }

        return MessageUnderstanding(
            category = cat,
            needsReply = isQuestion || isSchedule || isUrgent || isGreeting,
            urgencyScore = if (isUrgent) 0.9f else if (isQuestion) 0.7f else 0.4f,
            summary = text.take(60)
        )
    }
}

class ReplyDraftEngine(
    private val context: Context,
    private val geminiClient: GeminiApiClient
) {

    companion object {
        private const val TAG = "ReplyDraftEngine"
    }

    suspend fun generateReplyDraft(
        incomingMessage: IncomingMessageItem,
        userIntentHint: String? = null
    ): String = withContext(Dispatchers.IO) {
        val prompt = if (!userIntentHint.isNullOrBlank()) {
            "Craft a natural, friendly reply to this message based on the user's instructions.\nSender: ${incomingMessage.sender}\nMessage: \"${incomingMessage.text}\"\nUser's direction: \"$userIntentHint\"\nLanguage: Natural Hinglish/Hindi. Output only the message text without quotes or prefix."
        } else {
            "Craft a helpful, warm, concise reply to this message:\nSender: ${incomingMessage.sender}\nMessage: \"${incomingMessage.text}\"\nLanguage: Natural Hinglish/Hindi. Output only the message text without quotes or prefix."
        }

        val sb = StringBuilder()
        try {
            geminiClient.streamResponse(
                userMessage = prompt,
                history = emptyList(),
                systemPrompt = "You are JARVIS Personal Companion crafting ready-to-send messaging replies. Keep it conversational, respectful, and sweet. Do not include quotes or metadata.",
                includeTools = false
            ).collect { event ->
                if (event is GeminiStreamEvent.TextChunk) {
                    sb.append(event.text)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate reply draft: ${e.message}")
            return@withContext "Ji, main thodi der mein call/reply karta hoon!"
        }

        sb.toString().trim().removeSurrounding("\"")
    }

    /**
     * Dispatches reply via Notification RemoteInput (Level 2 action: ONLY upon user confirmation).
     */
    fun sendReplyViaRemoteInput(item: IncomingMessageItem, replyText: String): Boolean {
        val action = item.quickReplyAction ?: return false
        val remoteInputs = action.remoteInputs ?: return false

        try {
            val intent = Intent()
            val bundle = Bundle()
            for (ri in remoteInputs) {
                bundle.putCharSequence(ri.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(remoteInputs, intent, bundle)
            action.actionIntent.send(context, 0, intent)
            Log.i(TAG, "Sent confirmed reply via RemoteInput to ${item.sender}: '$replyText'")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "RemoteInput dispatch failed: ${e.message}", e)
            return false
        }
    }

    /**
     * Fallback: Opens WhatsApp with pre-filled text intent.
     */
    fun openWhatsAppWithDraft(draft: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(draft)}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch WhatsApp: ${e.message}")
            false
        }
    }
}
