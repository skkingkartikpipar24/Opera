package ai.jarvis.app.whatsapp

import ai.jarvis.app.gemini.GeminiApiClient

class MessageDraftEngine(
    private val geminiClient: GeminiApiClient
) {

    /**
     * Prepares a polite, context-appropriate message based on user intent.
     * Never commits financially or reveals sensitive info.
     */
    suspend fun draftMessage(
        contactName: String,
        purpose: String,
        recentContext: String? = null
    ): String {
        val prompt = """
            Draft a single short, natural, warm WhatsApp message in friendly Hinglish for contact '$contactName'.
            Purpose: $purpose
            ${if (!recentContext.isNullOrBlank()) "Recent conversation context: $recentContext" else ""}
            Requirements:
            - Keep it 1-2 natural sentences.
            - Casual and polite, like a real friend or personal message.
            - Do not include quotes, placeholders, or explanations. Just output the message text.
        """.trimIndent()

        val draft = geminiClient.generateText(prompt, "You are a thoughtful personal assistant drafting natural Hinglish messages.")
        return if (draft.isNotBlank()) draft.replace("\"", "").trim() else "Hi $contactName! Kal ka kya plan hai?"
    }
}
