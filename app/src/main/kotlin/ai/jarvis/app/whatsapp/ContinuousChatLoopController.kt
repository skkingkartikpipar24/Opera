package ai.jarvis.app.whatsapp

import android.content.Context
import android.util.Log
import ai.jarvis.app.accessibility.AccessibleNode
import ai.jarvis.app.ai.ChatTemplateManager
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.input.JarvisTextInputEngine
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ContinuousChatLoopController {

    private const val TAG = "ContinuousChatLoop"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private var loopJob: Job? = null
    private var activeInstruction: String = ""

    fun start(context: Context, userInstruction: String = ""): String {
        if (_isRunning.value) {
            return "Boss, main WhatsApp par monitoring mode mein pehle se hi active hoon! Rokne ke liye bas 'stop' ya 'chat band karo' kahiye 🌸"
        }

        val a11y = JarvisAccessibilityService.instance
        if (a11y == null || !JarvisAccessibilityService.isRunning.value) {
            return "Boss, WhatsApp chat monitor karne ke liye phone Settings se OPERA Accessibility on hona zaroori hai 🌸"
        }

        _isRunning.value = true
        activeInstruction = userInstruction
        val appContext = context.applicationContext

        loopJob = CoroutineScope(Dispatchers.IO).launch {
            Log.i(TAG, "Starting intelligent WhatsApp conversation monitor...")
            val geminiClient = GeminiApiClient(appContext)
            val profileManager = UserProfileManager(appContext)
            val waManager = WhatsAppIntegrationManager(appContext)
            val textEngine = JarvisTextInputEngine(appContext)

            val knownMessages = mutableSetOf<String>()
            val sentMessages = mutableSetOf<String>()
            var isFirstPass = true

            withContext(Dispatchers.Main) {
                ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking("Monitoring WhatsApp chat. Waiting for contact to reply... 🌸")
            }
            delay(2000L)
            withContext(Dispatchers.Main) {
                ai.jarvis.app.floating.LiveCaptionManager.onIdle()
            }

            while (isActive && _isRunning.value) {
                delay(3000L) // Scan periodically
                if (!_isRunning.value) break

                try {
                    val sc = JarvisAccessibilityService.getCurrentScreenContext()
                    if (sc.packageName != WhatsAppIntegrationManager.WHATSAPP_PACKAGE) {
                        // WhatsApp is temporarily not on top, stay silent and wait
                        continue
                    }

                    // Extract Contact Name from WhatsApp header
                    val contactName = extractContactName(sc.rawNodes)

                    // Reconstruct the conversation thread from visible screen nodes
                    val threadNodes = extractConversationThread(sc.rawNodes, sentMessages)

                    // Separate incoming messages (from contact) vs outgoing (from user/Opera)
                    val incomingMessages = threadNodes.filter { it.isIncoming }.map { it.text }

                    // On first pass, record all existing messages on screen so Opera NEVER replies to old history
                    if (isFirstPass) {
                        knownMessages.addAll(incomingMessages)
                        sc.rawNodes.mapNotNull { it.text?.trim() }.forEach { knownMessages.add(it) }
                        isFirstPass = false
                        Log.i(TAG, "Baseline established for '$contactName': ${knownMessages.size} known messages. Now actively monitoring for new replies.")
                        continue
                    }

                    // Detect genuine NEW incoming message from contact
                    val newIncoming = incomingMessages.lastOrNull { text ->
                        text.length >= 2 && !knownMessages.contains(text) && !sentMessages.contains(text)
                    }

                    if (newIncoming != null && _isRunning.value) {
                        knownMessages.add(newIncoming)
                        Log.i(TAG, "Contact '$contactName' replied: '$newIncoming'")

                        // Show deep analysis in transparent floating UI
                        withContext(Dispatchers.Main) {
                            ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking("Analyzing $contactName's reply: \"$newIncoming\"")
                        }

                        // Build full multi-turn conversation context for Gemini
                        val threadContext = threadNodes.takeLast(6).joinToString("\n") { msg ->
                            val sender = if (msg.isIncoming) contactName else "You"
                            "$sender: ${msg.text}"
                        }

                        val profile = profileManager.getProfile()
                        val systemPrompt = ChatTemplateManager.buildGeminiSystemPrompt(profile)

                        val analysisPrompt = buildString {
                            appendLine("You are Opera, an intelligent, empathetic AI proxy chatting on WhatsApp on behalf of your user with '$contactName'.")
                            appendLine()
                            appendLine("RECENT CONVERSATION CONTEXT:")
                            appendLine(if (threadContext.isNotBlank()) threadContext else "[Start of visible chat]")
                            appendLine()
                            appendLine("NEW INCOMING MESSAGE FROM $contactName:")
                            appendLine("\"$newIncoming\"")
                            appendLine()
                            if (activeInstruction.isNotBlank()) {
                                appendLine("USER'S SPECIFIC INSTRUCTION:")
                                appendLine("\"$activeInstruction\"")
                                appendLine()
                            }
                            appendLine("CRITICAL INSTRUCTIONS:")
                            appendLine("1. DEEPLY ANALYZE $contactName's message: What is their exact intent? Are they asking a question, greeting, making plans, confirming something, or asking for help?")
                            appendLine("2. RELATIONSHIP-AWARE TONE: If '$contactName' indicates an elder or relative (e.g. Mama ji, Papa, Uncle, Didi), respond respectfully and warmly. If a friend or peer, be casual, friendly, and authentic in Hinglish.")
                            appendLine("3. REALISTIC & GROUNDED: Never invent fake events, false promises, or disclose private info (passwords, OTPs, money, secrets). If asked for personal whereabouts or decisions not in context, reply naturally: e.g. 'Haanji, main abhi thoda busy hoon, thodi der mein batata hoon'.")
                            appendLine("4. LENGTH: Exactly 1 natural, conversational sentence suitable for WhatsApp.")
                            appendLine("5. OUTPUT: Output ONLY the exact text to type and send. No quotes, no markdown, no prefixes.")
                        }

                        val generatedReply = geminiClient.generateText(analysisPrompt, systemPrompt)
                            .trim()
                            .removeSurrounding("\"")
                            .replace(Regex("""^(?:Opera|Me|You|Reply):\s*""", RegexOption.IGNORE_CASE), "")

                        if (generatedReply.isNotBlank() && _isRunning.value) {
                            Log.i(TAG, "Analysed reply ready for '$contactName': '$generatedReply'")

                            // Display what Opera is replying in the floating caption box
                            withContext(Dispatchers.Main) {
                                ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking("Replying to $contactName: \"$generatedReply\"")
                            }

                            // Human reading/typing pause (1.2 seconds)
                            delay(1200L)

                            if (!_isRunning.value) break

                            sentMessages.add(generatedReply)
                            knownMessages.add(generatedReply)

                            // Type text into WhatsApp message field
                            textEngine.enterTextIntoActiveField(generatedReply, "message")
                            delay(600L)

                            // Click WhatsApp send button
                            val sent = waManager.clickSendButtonInWhatsApp()
                            if (!sent) {
                                JarvisAccessibilityService.clickCoordinates(980f, 2250f)
                            }

                            delay(1500L)
                            withContext(Dispatchers.Main) {
                                ai.jarvis.app.floating.LiveCaptionManager.onIdle()
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in continuous chat loop: ${e.message}")
                }
            }
            Log.i(TAG, "Continuous chat monitor stopped.")
        }

        return "Main WhatsApp par monitoring mode mein hoon Boss! Jaise hi saamne se naya reply aayega, main use deeply analyse karke context ke hisaab se natural reply doongi 🌸 Rokne ke liye bas 'stop' ya 'chat band karo' boliyega."
    }

    fun stop(): String {
        _isRunning.value = false
        activeInstruction = ""
        loopJob?.cancel()
        loopJob = null
        CoroutineScope(Dispatchers.Main).launch {
            ai.jarvis.app.floating.LiveCaptionManager.onIdle()
        }
        return "Theek hai Boss! Maine WhatsApp auto-chat monitor stop kar diya hai 🌸"
    }

    private data class ThreadMessage(val isIncoming: Boolean, val text: String, val top: Int)

    private fun extractContactName(nodes: List<AccessibleNode>): String {
        val headerNode = nodes.firstOrNull { node ->
            val id = node.viewId?.lowercase() ?: ""
            (id.contains("contact_name") || id.contains("conversation_contact_name") || id.contains("conversation_title")) &&
                !node.text.isNullOrBlank()
        }
        if (headerNode != null) return headerNode.text!!.trim()

        val topCandidate = nodes.firstOrNull { node ->
            val t = node.text?.trim() ?: ""
            node.bounds.top in 50..260 &&
                node.bounds.left in 80..500 &&
                t.isNotBlank() &&
                !t.equals("WhatsApp", ignoreCase = true) &&
                !t.contains("online", ignoreCase = true) &&
                !t.contains("typing", ignoreCase = true) &&
                !t.matches(Regex("""\d{1,2}:\d{2}"""))
        }
        return topCandidate?.text?.trim() ?: "Contact"
    }

    private fun extractConversationThread(nodes: List<AccessibleNode>, sentMessages: Set<String>): List<ThreadMessage> {
        val messages = mutableListOf<ThreadMessage>()

        val candidates = nodes.filter { node ->
            val text = node.text?.trim() ?: ""
            text.length >= 2 &&
                node.bounds.top > 250 && node.bounds.bottom < 2200 && // inside chat list area
                !text.equals("Type a message", ignoreCase = true) &&
                !text.equals("Message", ignoreCase = true) &&
                !text.equals("WhatsApp", ignoreCase = true) &&
                !text.equals("online", ignoreCase = true) &&
                !text.equals("typing...", ignoreCase = true) &&
                !text.equals("Today", ignoreCase = true) &&
                !text.equals("Yesterday", ignoreCase = true) &&
                !text.matches(Regex("""\d{1,2}:\d{2}\s*(?:am|pm)?""", RegexOption.IGNORE_CASE))
        }.sortedBy { it.bounds.top }

        for (node in candidates) {
            val text = node.text!!.trim()
            val isIncoming = node.bounds.left < 250 && !sentMessages.contains(text)
            messages.add(ThreadMessage(isIncoming = isIncoming, text = text, top = node.bounds.top))
        }

        return messages
    }
}
