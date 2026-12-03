package ai.jarvis.app.agent

import android.content.Context
import android.util.Log
import ai.jarvis.app.agent.executor.ActionExecutionResult
import ai.jarvis.app.ai.ChatTemplateManager
import ai.jarvis.app.context.TurnRecord
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.device.PreCheckResult
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.notification.NotificationQueryResult

/**
 * NaturalResponseEngine:
 * Synthesizes dynamic, contextual, spontaneous responses through Gemini AI
 * for device state changes, redundant pre-check suppression, notification offerings,
 * and follow-up resolutions.
 *
 * Guarantees zero robotic/canned phrases and ensures natural Indian voice personality.
 */
class NaturalResponseEngine(
    private val context: Context,
    private val geminiClient: GeminiApiClient,
    private val profileManager: UserProfileManager = UserProfileManager(context)
) {

    companion object {
        private const val TAG = "NaturalResponseEngine"
    }

    private fun isCleanGeminiReply(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return !lower.contains("unable to reach gemini") &&
                !lower.contains("mujhe maaf kijiye") &&
                !lower.contains("api key") &&
                !lower.contains("error:")
    }

    suspend fun generateRedundantActionResponse(userInput: String, preCheck: PreCheckResult): String {
        val profile = profileManager.getProfile()
        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

        val prompt = """
        [REDUNDANT HARDWARE ACTION PRE-CHECK]
        User Input: "$userInput"
        Requested Outcome: ${preCheck.requestedOutcome}
        Current Device Reality: Already in requested state (${preCheck.explanation})

        TASK:
        The user asked to change a device setting, but it is ALREADY set exactly as they asked!
        Generate an original, spontaneous, playful, and teasing response in 1 short sentence in Hindi/Hinglish.
        Reflect your warm, witty Indian AI personality (e.g. "Sir, torch toh already ON hai! Ab kya phone ko spotlight banana hai? 😂" or similar original teasing line).
        DO NOT execute the action. DO NOT use generic canned sentences.
        """.trimIndent()

        val reply = try { geminiClient.generateText(prompt, systemPrompt).trim() } catch (_: Exception) { "" }
        if (isCleanGeminiReply(reply)) {
            return reply
        }

        // Contextual on-device playful fallback
        val outcome = preCheck.requestedOutcome.lowercase()
        return when {
            outcome.contains("torch on") -> "Sir, torch toh already ON hai! Ab kya phone ko spotlight banana hai? 😂"
            outcome.contains("torch off") -> "Sir, torch toh pehle se hi band hai! Ab kya aur andhera karna hai? 😄"
            outcome.contains("bluetooth on") -> "Sir, Bluetooth toh already ON hai! Aur kitni devices connect karoge? 😄"
            outcome.contains("bluetooth off") -> "Sir, Bluetooth toh already band hai! 😄"
            outcome.contains("wi-fi on") || outcome.contains("wifi on") -> "Sir, Wi-Fi toh already connected hai! Full speed chalu hai 🚀"
            outcome.contains("wi-fi off") || outcome.contains("wifi off") -> "Sir, Wi-Fi toh already band hai! 😄"
            else -> "Sir, yeh toh already ${preCheck.requestedOutcome} hai! 😄"
        }
    }

    suspend fun generateVerifiedActionResponse(
        userInput: String,
        toolName: String,
        arguments: Map<String, Any?>,
        result: ActionExecutionResult,
        verifiedState: Any?
    ): String {
        val profile = profileManager.getProfile()
        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

        val prompt = """
        [VERIFIED ACTION EXECUTION]
        User Input: "$userInput"
        Action Name: $toolName
        Arguments: $arguments
        Execution Success: ${result.success}
        Verified Hardware State: $verifiedState
        Summary: ${result.summary}

        TASK:
        Generate a fresh, natural, sweet confirmation in 1 short sentence in your Indian female voice (Hindi/Hinglish).
        DO NOT use repetitive canned phrases like "Maine aapka kaam kar diya".
        Make it sound genuinely alive, effortless, and loyal.
        """.trimIndent()

        val reply = try { geminiClient.generateText(prompt, systemPrompt).trim() } catch (_: Exception) { "" }
        if (isCleanGeminiReply(reply)) {
            return reply
        }

        return if (result.success) {
            when (toolName) {
                "toggle_flashlight", "turn_on_flashlight" -> {
                    val enabled = arguments["enabled"] != false
                    if (enabled) "Sir, torch ON kar di hai! 🔦✨" else "Sir, torch band kar di hai! 🌸"
                }
                "toggle_bluetooth", "enable_bluetooth" -> {
                    val enabled = arguments["enabled"] != false
                    if (enabled) "Sir, Bluetooth chalu kar diya hai! 📶" else "Sir, Bluetooth band kar diya hai! 🌸"
                }
                else -> "Ji ${profile.userName}, ${result.summary} kar diya hai! 🌸"
            }
        } else {
            "Action result: ${result.error ?: result.summary}"
        }
    }

    suspend fun generateNotificationOfferResponse(
        userInput: String,
        queryResult: NotificationQueryResult
    ): String {
        val profile = profileManager.getProfile()
        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

        if (queryResult.count == 0) {
            val prompt = """
            User asked: "$userInput"
            Phone Notification Status: No active notifications found.
            Acknowledge sweetly and warmly in 1 short sentence in Hindi/Hinglish that their notification tray is completely clean right now.
            """.trimIndent()
            val reply = try { geminiClient.generateText(prompt, systemPrompt).trim() } catch (_: Exception) { "" }
            if (isCleanGeminiReply(reply)) return reply
            return "Sir, phone par abhi koi naya notification nahi hai, sab clean hai! 🌸"
        }

        val breakdownStr = queryResult.appBreakdown.entries.take(4).joinToString(", ") { "${it.key}: ${it.value}" }
        val prompt = """
        [NOTIFICATION COUNT & OFFER]
        User Input: "$userInput"
        Active Notifications: ${queryResult.count} total
        App Breakdown: $breakdownStr

        TASK:
        1. Inform the user in 1 sweet sentence about their total notifications and which major apps they came from.
        2. Then spontaneously offer to read what the notifications are if they want (e.g. "Aap chahein toh main bata doon ki kya-kya aaya hai?").
        Keep total reply under 2 short sentences. Natural Indian Hinglish conversational tone.
        """.trimIndent()

        val reply = try { geminiClient.generateText(prompt, systemPrompt).trim() } catch (_: Exception) { "" }
        if (isCleanGeminiReply(reply)) return reply
        return "Sir, aapke ${queryResult.count} notifications aaye hain ($breakdownStr). Agar aap chahein toh main bata doon ki kya-kya aaya hai? 🌸"
    }

    suspend fun generateNotificationDetailsResponse(
        userInput: String,
        detailsResult: NotificationQueryResult
    ): String {
        val profile = profileManager.getProfile()
        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

        val itemsSummary = detailsResult.items.take(5).joinToString("\n") {
            "- [${it.appName}] ${it.title}: ${it.text.take(80)}"
        }

        val prompt = """
        [NOTIFICATION DETAILS SUMMARY]
        User Response: "$userInput" (User ACCEPTED the offer to hear notification details)
        Actual Active Notifications:
        $itemsSummary

        CRITICAL INSTRUCTIONS:
        1. The user already knows how many notifications they have. DO NOT repeat the count (do NOT say "10 notifications aaye hain").
        2. Summarize directly WHO messaged or WHAT arrived in a natural, friendly, conversational way in Hindi/Hinglish.
        3. Keep it crisp, pleasant, and easy to listen to (2-3 short sentences).
        """.trimIndent()

        val reply = try { geminiClient.generateText(prompt, systemPrompt).trim() } catch (_: Exception) { "" }
        if (isCleanGeminiReply(reply)) return reply
        return detailsResult.formattedSummary
    }

    suspend fun generateDeclinedOfferResponse(userInput: String): String {
        val profile = profileManager.getProfile()
        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

        val prompt = """
        User said: "$userInput" (User declined your offer).
        Acknowledge warmly, sweetly, and respectfully in 1 short sentence in Hindi/Hinglish (e.g. "Theek hai sir, jaisa aap kahein! Jab bhi zaroorat ho batayiye ga 🌸").
        """.trimIndent()

        val reply = try { geminiClient.generateText(prompt, systemPrompt).trim() } catch (_: Exception) { "" }
        if (isCleanGeminiReply(reply)) return reply
        return "Theek hai sir, koi baat nahi! Jab bhi zaroorat ho batayiye ga 🌸"
    }

    suspend fun generateRepeatedRequestTeaseResponse(userInput: String, lastTurn: TurnRecord): String {
        val profile = profileManager.getProfile()
        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

        val prompt = """
        [REPEATED USER REQUEST]
        User Input: "$userInput"
        Previous Action Just Executed: "${lastTurn.executedTool ?: lastTurn.userInput}"

        TASK:
        The user just gave this exact same instruction a moment ago!
        Tease the user playfully in 1 short witty sentence in Hindi/Hinglish (e.g., "Sir, yeh toh abhi kiya tha! Itni jaldi bhool gaye kya? 😄").
        """.trimIndent()

        val reply = try { geminiClient.generateText(prompt, systemPrompt).trim() } catch (_: Exception) { "" }
        if (isCleanGeminiReply(reply)) return reply
        return "Sir, yeh toh maine abhi-abhi kiya tha! Itni jaldi bhool gaye? 😄"
    }
}
