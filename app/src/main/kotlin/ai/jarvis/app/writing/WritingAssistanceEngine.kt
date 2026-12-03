package ai.jarvis.app.writing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import ai.jarvis.app.awareness.ScreenContextManager
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.gemini.GeminiStreamEvent
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext

enum class WritingMode {
    GRAMMAR_FIX,
    PROFESSIONAL_REWRITE,
    CASUAL_REWRITE,
    TRANSLATE_TO_ENGLISH,
    TRANSLATE_TO_HINDI,
    SUMMARIZE,
    EXPAND,
    SHORTEN,
    REPLY_GENERATION,
    CONTINUE_DRAFT
}

data class WritingAssistanceResult(
    val success: Boolean,
    val originalText: String,
    val transformedText: String,
    val explanation: String,
    val canAutoInsert: Boolean
)

class WritingAssistanceEngine(
    private val context: Context,
    private val geminiClient: GeminiApiClient,
    private val contextManager: ScreenContextManager = ScreenContextManager.instance
) {

    companion object {
        private const val TAG = "WritingAssistant"
    }

    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    suspend fun processWritingDirective(
        directive: String,
        mode: WritingMode,
        customTargetText: String? = null
    ): WritingAssistanceResult = withContext(Dispatchers.IO) {
        val targetText: String
        val isFieldFocused: Boolean

        if (!customTargetText.isNullOrBlank()) {
            targetText = customTargetText
            isFieldFocused = contextManager.getSnapshot()?.activeEditableField != null
        } else {
            val resolution = contextManager.resolveContextualReference(directive)
            if (resolution.resolved && !resolution.targetText.isNullOrBlank()) {
                targetText = resolution.targetText
                isFieldFocused = resolution.targetField != null
            } else {
                return@withContext WritingAssistanceResult(
                    success = false,
                    originalText = "",
                    transformedText = "",
                    explanation = resolution.clarificationNeeded ?: "Koi text ya active message nahi mila jise improve kiya ja sake.",
                    canAutoInsert = false
                )
            }
        }

        // Build Prompt based on WritingMode
        val instruction = when (mode) {
            WritingMode.GRAMMAR_FIX -> "Fix any spelling and grammatical mistakes in the following text. Preserve the original tone and language (Hindi, English, or Hinglish). Return only the corrected text."
            WritingMode.PROFESSIONAL_REWRITE -> "Rewrite the following message in a polite, highly professional, polished business tone. Suitable for WhatsApp or email. Return only the rewritten message."
            WritingMode.CASUAL_REWRITE -> "Rewrite the following text in a warm, friendly, natural conversational Hindi/Hinglish tone. Return only the rewritten text."
            WritingMode.TRANSLATE_TO_ENGLISH -> "Translate the following text accurately into natural, modern English. Return only the translation."
            WritingMode.TRANSLATE_TO_HINDI -> "Translate the following text accurately into natural, clean Hindi / Hinglish. Return only the translation."
            WritingMode.SUMMARIZE -> "Summarize the key points of the following text concisely in 2-3 bullet points or a single crisp paragraph. Return only the summary."
            WritingMode.EXPAND -> "Elaborate and expand upon the ideas in the following text, making it more expressive and detailed. Return only the expanded text."
            WritingMode.SHORTEN -> "Make the following text concise and to the point, removing any fluff while keeping the core meaning. Return only the shortened text."
            WritingMode.REPLY_GENERATION -> "Craft a thoughtful, appropriate, ready-to-send reply to the following received message. Return only the reply text."
            WritingMode.CONTINUE_DRAFT -> "Continue the following draft naturally from where it left off, maintaining the exact style and context. Return only the continuation."
        }

        val prompt = "$instruction\n\nInput Text:\n\"\"\"\n$targetText\n\"\"\""

        val sb = StringBuilder()
        try {
            geminiClient.streamResponse(
                userMessage = prompt,
                history = emptyList(),
                systemPrompt = "You are JARVIS Writing Assistant. You produce high quality, natural, context-aware writing improvements without filler phrases or commentary. Output only the requested text.",
                includeTools = false
            ).collect { event ->
                if (event is GeminiStreamEvent.TextChunk) {
                    sb.append(event.text)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gemini writing request failed: ${e.message}", e)
            return@withContext WritingAssistanceResult(
                success = false,
                originalText = targetText,
                transformedText = "",
                explanation = "Network or API error while generating text improvement: ${e.message}",
                canAutoInsert = false
            )
        }

        val transformed = sb.toString().trim().removeSurrounding("\"")

        WritingAssistanceResult(
            success = true,
            originalText = targetText,
            transformedText = transformed,
            explanation = "Draft prepared successfully.",
            canAutoInsert = isFieldFocused
        )
    }

    /**
     * Inserts the prepared draft into the active focused text field using Accessibility ACTION_SET_TEXT,
     * or copies to clipboard as reliable fallback.
     */
    suspend fun insertDraftToActiveField(draft: String): Boolean = withContext(Dispatchers.Main) {
        val service = JarvisAccessibilityService.instance
        if (service != null) {
            val root = service.rootInActiveWindow
            val focused = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && focused.isEditable) {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, draft)
                }
                val setSuccess = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                if (setSuccess) {
                    Log.i(TAG, "Draft inserted into active editable field via Accessibility ACTION_SET_TEXT.")
                    return@withContext true
                }
            }
        }

        // Fallback: Copy to clipboard
        val clip = ClipData.newPlainText("JARVIS Draft", draft)
        clipboard.setPrimaryClip(clip)
        Log.i(TAG, "Draft copied to clipboard.")
        true
    }
}
