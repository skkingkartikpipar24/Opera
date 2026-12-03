package ai.jarvis.app.agent

import ai.jarvis.app.agent.tool.ParsedToolCall
import ai.jarvis.app.agent.tool.ToolDefinition
import ai.jarvis.app.agent.tool.ToolRegistry

object IntentRouter {

    fun buildToolsSystemPrompt(toolRegistry: ToolRegistry): String {
        val enabledTools = toolRegistry.getEnabledTools()
        val sb = StringBuilder()
        sb.append("You are JARVIS — a brilliant, warm, and loyal female AI personal assistant.\n")
        sb.append("You manage device tools and assist the user with efficiency, care, and a sweet, helpful feminine personality.\n")
        sb.append("You can execute device capabilities by generating a structured JSON tool call.\n")
        sb.append("To call a tool, respond ONLY with a JSON block in this exact schema:\n")
        sb.append("```json\n")
        sb.append("{\n")
        sb.append("  \"tool\": \"tool_name\",\n")
        sb.append("  \"arguments\": {\n")
        sb.append("    \"param_name\": \"value\"\n")
        sb.append("  }\n")
        sb.append("}\n")
        sb.append("```\n\n")
        sb.append("Available tools:\n")

        for (tool in enabledTools) {
            sb.append("- ${tool.name}: ${tool.description}\n")
            if (tool.parameters.isNotEmpty()) {
                sb.append("  Parameters:\n")
                for (param in tool.parameters) {
                    val req = if (param.isRequired) "(Required)" else "(Optional)"
                    sb.append("    * ${param.name}: ${param.type} $req - ${param.description}\n")
                }
            }
        }
        sb.append("\nIf no tool is needed, answer the user normally in English, Hindi, or Hinglish.\n")
        return sb.toString()
    }

    /**
     * Fast-path intent matcher for immediate commands (zero latency on-device execution)
     */
    fun matchFastPathIntent(userInput: String): ParsedToolCall? {
        val raw = userInput.trim()
        val lower = raw.lowercase()

        // 0. MULTI-STEP AUTONOMOUS TASK INTENTS (Never degrade multi-step tasks to simple app launches)
        // YouTube Multi-Step: e.g. "YouTube par PW Creation search karo aur first video par WOW comment karo"
        if (lower.contains("youtube") && (lower.contains("search") || lower.contains("comment") || lower.contains("first video") || lower.contains("video par") || lower.contains("khojo"))) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "execute_universal_task",
                arguments = mapOf("directive" to userInput),
                thoughtOrMessage = "Executing autonomous YouTube task: $userInput"
            )
        }

        // Browser Multi-Step: e.g. "Opera par Class 11th search karo" or "Chrome par physics notes search karo"
        if ((lower.contains("opera") || lower.contains("chrome") || lower.contains("browser")) && (lower.contains("search") || lower.contains("khojo") || lower.contains("dhoondho"))) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "execute_universal_task",
                arguments = mapOf("directive" to userInput),
                thoughtOrMessage = "Executing autonomous Browser search: $userInput"
            )
        }

        // WhatsApp Multi-Step: e.g. "WhatsApp par Kartik ko hello bhejo"
        if (lower.contains("whatsapp") && (lower.contains("bhejo") || lower.contains("message") || lower.contains("msg") || lower.contains("bolo") || lower.contains("send"))) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "execute_universal_task",
                arguments = mapOf("directive" to userInput),
                thoughtOrMessage = "Executing autonomous WhatsApp task: $userInput"
            )
        }

        // 1. Direct App Names & Quick Actions
        // YouTube: "youtube", "yt", "open youtube", "youtube kholo", "youtube chalao", "youtube open karo"
        if (lower == "youtube" || lower == "yt" ||
            lower.contains("youtube") && (lower.contains("kholo") || lower.contains("chalao") || lower.contains("open") || lower.contains("start") || lower.contains("play") || lower.contains("laga"))
        ) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "open_application",
                arguments = mapOf("package_name" to "com.google.android.youtube"),
                thoughtOrMessage = "Launching YouTube."
            )
        }

        // WhatsApp: "whatsapp", "wa", "open whatsapp", "whatsapp kholo", "whatsapp chalao"
        if (lower == "whatsapp" || lower == "wa" ||
            lower.contains("whatsapp") && (lower.contains("kholo") || lower.contains("open") || lower.contains("chalao"))
        ) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "open_application",
                arguments = mapOf("package_name" to "com.whatsapp"),
                thoughtOrMessage = "Launching WhatsApp."
            )
        }

        // Calculator: "calculator", "calc", "open calculator", "calculator kholo", "hisab"
        if (lower == "calculator" || lower == "calc" || lower.contains("calculator") || lower.contains("calculat") || lower.contains("hisab")) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "open_application",
                arguments = mapOf("package_name" to "calculator"),
                thoughtOrMessage = "Launching Calculator."
            )
        }

        // Camera: "camera", "photo khicho", "camera kholo", "open camera"
        if (lower == "camera" || lower.contains("camera kholo") || lower.contains("open camera") || lower.contains("take photo") || lower.contains("photo lo")) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "open_application",
                arguments = mapOf("package_name" to "camera"),
                thoughtOrMessage = "Launching Camera."
            )
        }

        // Flashlight / Torch (handles "turn on flashlight", "torch on", "tourch on", "torch chalu", "torch jalao", "flashlight band karo", etc.)
        if (lower.contains("flashlight") || lower.contains("flash light") || lower.contains("torch") ||
            lower.contains("tourch") || lower.contains("toarch") || lower.contains("torach") || lower.contains("flash")
        ) {
            val isOff = lower.contains("off") || lower.contains("band") || lower.contains("bujha") || lower.contains("stop") || lower.contains("close")
            val enabled = !isOff
            return ParsedToolCall(
                isToolCall = true,
                toolName = "toggle_flashlight",
                arguments = mapOf("enabled" to enabled),
                thoughtOrMessage = if (enabled) "Turning on flashlight." else "Turning off flashlight."
            )
        }

        // Bluetooth (handles "turn on bluetooth", "bluetooth on", "bluetooth chalu karo", "bluetooth off", "bluetooth band")
        if (lower.contains("bluetooth") || lower.contains("blue tooth") || lower.contains("bt on") || lower.contains("bt off")) {
            val isOff = lower.contains("off") || lower.contains("band") || lower.contains("disable")
            val enabled = !isOff
            return ParsedToolCall(
                isToolCall = true,
                toolName = "toggle_bluetooth",
                arguments = mapOf("enabled" to enabled),
                thoughtOrMessage = if (enabled) "Enabling Bluetooth." else "Disabling Bluetooth."
            )
        }

        // Battery (handles "battery", "battery kitni hai", "charging status", "check battery")
        if (lower.contains("battery") || lower.contains("charge") || lower.contains("charging")) {
            return ParsedToolCall(true, "get_battery_status", emptyMap(), thoughtOrMessage = "Checking battery status.")
        }

        // Telemetry / RAM
        if (lower.contains("ram") || lower.contains("system info") || lower.contains("device specs") || lower.contains("telemetry")) {
            return ParsedToolCall(true, "get_device_telemetry", emptyMap(), thoughtOrMessage = "Retrieving device telemetry.")
        }

        // Camera
        if (lower.contains("open camera") || lower.contains("take photo") || lower.contains("take a picture") || lower.contains("camera kholo") || lower.equals("camera")) {
            return ParsedToolCall(true, "take_photo", emptyMap(), thoughtOrMessage = "Opening camera.")
        }

        // Wi-Fi
        if (lower.contains("wifi") || lower.contains("wi-fi")) {
            return ParsedToolCall(true, "open_system_settings", mapOf("setting_type" to "wifi"), thoughtOrMessage = "Opening Wi-Fi controls.")
        }

        // Location
        if (lower.contains("where am i") || lower.contains("my location") || lower.contains("current location") || lower.contains("meri location")) {
            return ParsedToolCall(true, "get_current_location", emptyMap(), thoughtOrMessage = "Acquiring GPS fix.")
        }

        // Notifications
        if (lower.contains("read notification") || lower.contains("check notification") || lower.contains("show notification") || lower.contains("notifications")) {
            return ParsedToolCall(true, "read_notifications", emptyMap(), thoughtOrMessage = "Querying notification queue.")
        }

        // Documents
        if (lower.contains("list files") || lower.contains("list documents") || lower.contains("show my files") || lower.contains("my files")) {
            return ParsedToolCall(true, "list_documents", emptyMap(), thoughtOrMessage = "Listing workspace documents.")
        }

        // Settings
        if (lower.contains("open settings") || lower.contains("system settings") || lower.equals("settings")) {
            return ParsedToolCall(true, "open_system_settings", mapOf("setting_type" to "general"), thoughtOrMessage = "Launching Settings.")
        }

        // Incoming Call Takeover & Answering
        if (lower.contains("call uthao") || lower.contains("call receive") || lower.contains("call attend") ||
            lower.contains("phone uthao") || lower.contains("takeover karo") || lower.contains("call takeover") ||
            lower == "answer call" || lower == "answer" || lower == "pick up") {
            return ParsedToolCall(true, "answer_incoming_call", emptyMap(), thoughtOrMessage = "Answering incoming call and activating AI takeover.")
        }
        if (lower.contains("call kaato") || lower.contains("call disconnect") || lower.contains("phone kaato") ||
            lower.contains("decline call") || lower.contains("reject call") || lower == "end call") {
            return ParsedToolCall(true, "end_call", emptyMap(), thoughtOrMessage = "Declining / ending phone call.")
        }
        if (lower.contains("call takeover shuru") || lower.contains("auto call takeover") || lower.contains("calls attend karna")) {
            val enable = !lower.contains("band") && !lower.contains("off")
            return ParsedToolCall(true, "toggle_call_takeover", mapOf("enabled" to enable), thoughtOrMessage = if (enable) "Enabling AI call takeover." else "Disabling AI call takeover.")
        }

        // WhatsApp Message Sending Intent (Hindi & English)
        // e.g. "kartik ko whatsapp par message bhejo: hello", "whatsapp par kartik ko message karo ki main aa raha hoon", "send whatsapp message to kartik: hello"
        if (lower.contains("whatsapp") && (lower.contains("bhejo") || lower.contains("message") || lower.contains("msg") || lower.contains("bolo") || lower.contains("karo") || lower.contains("send"))) {
            var contact = ""
            var msg = ""

            if (lower.contains(" ko whatsapp") || lower.contains(" ko wa ")) {
                val parts = userInput.split(Regex("(?i)\\s+ko\\s+(?:whatsapp|wa)"))
                contact = parts[0].replace(Regex("(?i)^(?:jarvis|opera)\\s*,?\\s*"), "").trim()
                val remainder = if (parts.size > 1) parts[1] else ""
                val msgSplit = remainder.split(Regex("(?i)(?:message|msg|bolo|likho|bhejo)\\s*(?:ki|:|likh kar|bol kar)?\\s*"))
                if (msgSplit.size > 1) {
                    msg = msgSplit[1].trim().removePrefix(":").removePrefix("ki ").trim()
                } else {
                    msg = remainder.replace(Regex("(?i)^(?:par|pe)?\\s*message\\s*(?:bhejo|karo)?"), "").trim()
                }
            } else if (lower.startsWith("send whatsapp message to") || lower.startsWith("whatsapp message to")) {
                val rem = userInput.replace(Regex("(?i)^send\\s+whatsapp\\s+message\\s+to\\s+"), "").replace(Regex("(?i)^whatsapp\\s+message\\s+to\\s+"), "")
                val colIdx = rem.indexOf(':')
                if (colIdx != -1) {
                    contact = rem.substring(0, colIdx).trim()
                    msg = rem.substring(colIdx + 1).trim()
                } else {
                    val words = rem.split(" ")
                    if (words.isNotEmpty()) {
                        contact = words[0]
                        msg = rem.substring(contact.length).trim()
                    }
                }
            } else if (lower.contains("whatsapp par ") || lower.contains("whatsapp pe ")) {
                val rem = userInput.split(Regex("(?i)whatsapp\\s+p(?:ar|e)\\s+"))[1]
                val koSplit = rem.split(Regex("(?i)\\s+ko\\s+"))
                if (koSplit.size > 1) {
                    contact = koSplit[0].trim()
                    val afterKo = koSplit[1]
                    val msgSplit = afterKo.split(Regex("(?i)(?:message|msg|bolo|likho|bhejo)\\s*(?:ki|:|likh kar)?\\s*"))
                    msg = if (msgSplit.size > 1) msgSplit[1].trim().removePrefix(":").removePrefix("ki ").trim() else afterKo
                }
            }

            if (contact.isNotBlank()) {
                val cleanMsg = msg.ifBlank { "Hello" }
                return ParsedToolCall(
                    isToolCall = true,
                    toolName = "send_whatsapp_message",
                    arguments = mapOf(
                        "contact_name" to contact,
                        "name" to contact,
                        "target" to contact,
                        "message_text" to cleanMsg,
                        "message" to cleanMsg
                    ),
                    thoughtOrMessage = "Sending verified WhatsApp message to '$contact': \"$cleanMsg\""
                )
            }
        }

        // Outbound Call Direct Intent (Hindi & English)
        // e.g. "call kartik", "dial 9876543210", "kartik ko call lagao", "kartik ko phone karo", "mummy ko call milao"
        if (lower.contains("call lagao") || lower.contains("call karo") || lower.contains("phone lagao") ||
            lower.contains("phone karo") || lower.contains("call milao") || lower.startsWith("call ") || lower.startsWith("dial ")) {
            val target = when {
                lower.startsWith("call ") -> userInput.substring(4).trim()
                lower.startsWith("dial ") -> userInput.substring(4).trim()
                lower.contains(" ko call ") || lower.contains(" ko phone ") -> {
                    val raw = userInput.split(Regex("(?i)\\s+ko\\s+(?:call|phone)"))[0].trim()
                    raw.replace(Regex("(?i)^(?:jarvis|opera)\\s*,?\\s*"), "").trim()
                }
                lower.contains(" par call ") || lower.contains(" pe call ") -> {
                    val raw = userInput.split(Regex("(?i)\\s+p(?:ar|e)\\s+call"))[0].trim()
                    raw.replace(Regex("(?i)^(?:jarvis|opera)\\s*,?\\s*"), "").trim()
                }
                else -> {
                    userInput.replace(Regex("(?i)^(?:jarvis|opera)\\s*,?\\s*"), "")
                        .replace(Regex("(?i)(?:call|phone)\\s+(?:lagao|karo|milao)"), "")
                        .trim()
                }
            }
            if (target.isNotBlank()) {
                return ParsedToolCall(
                    true,
                    "initiate_call",
                    mapOf("target" to target, "contact_name" to target, "phone_number" to target),
                    thoughtOrMessage = "Initiating call to $target."
                )
            }
        }

        // Multi-Step Autonomous Directive: e.g. "open youtube and search for science documentary"
        if (lower.contains(" and search for ") || lower.startsWith("search for ") && lower.contains(" on ")) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "execute_autonomous_task",
                arguments = mapOf("directive" to userInput.trim()),
                thoughtOrMessage = "Planning and executing autonomous navigation workflow."
            )
        }

        // Screen Inspection
        if (lower.contains("inspect screen") || lower.contains("what is on my screen") || lower.contains("read screen") || lower.contains("screen pe kya hai")) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "inspect_screen",
                arguments = emptyMap(),
                thoughtOrMessage = "Inspecting accessible screen elements."
            )
        }

        // Screen Click
        if (lower.startsWith("click ") || lower.startsWith("tap ") || lower.startsWith("press ")) {
            val target = lower.removePrefix("click ").removePrefix("tap ").removePrefix("press ").trim()
            if (target.isNotBlank()) {
                return ParsedToolCall(
                    isToolCall = true,
                    toolName = "click_screen_element",
                    arguments = mapOf("keyword" to target),
                    thoughtOrMessage = "Clicking element '$target'."
                )
            }
        }

        // Screen Text Entry
        if (lower.startsWith("type ") || lower.startsWith("enter text ") || lower.startsWith("write ")) {
            val text = userInput.trim().substringAfter(" ").trim()
            if (text.isNotBlank()) {
                return ParsedToolCall(
                    isToolCall = true,
                    toolName = "enter_screen_text",
                    arguments = mapOf("text" to text),
                    thoughtOrMessage = "Entering text '$text' into active field."
                )
            }
        }

        // Screen Scroll
        if (lower.contains("scroll down") || lower.contains("scroll up") || lower.contains("scroll forward") || lower.contains("scroll backward")) {
            val forward = !lower.contains("up") && !lower.contains("backward")
            return ParsedToolCall(
                isToolCall = true,
                toolName = "scroll_screen",
                arguments = mapOf("forward" to forward),
                thoughtOrMessage = if (forward) "Scrolling down." else "Scrolling up."
            )
        }

        // Global Navigation Actions
        if (lower == "back" || lower == "go back" || lower == "piche jao") {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "perform_global_action",
                arguments = mapOf("action" to "BACK"),
                thoughtOrMessage = "Navigating back."
            )
        }
        if (lower == "home" || lower == "go home" || lower == "home screen") {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "perform_global_action",
                arguments = mapOf("action" to "HOME"),
                thoughtOrMessage = "Navigating to home screen."
            )
        }
        if (lower == "recents" || lower == "recent apps" || lower == "task switcher") {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "perform_global_action",
                arguments = mapOf("action" to "RECENTS"),
                thoughtOrMessage = "Opening recent tasks."
            )
        }

        // Open App (e.g. "open youtube", "open clock", "open whatsapp", "kholo <app>")
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("start ")) {
            val appQuery = lower.removePrefix("open ").removePrefix("launch ").removePrefix("start ").trim()
            if (appQuery.isNotBlank()) {
                return ParsedToolCall(
                    isToolCall = true,
                    toolName = "open_application",
                    arguments = mapOf("package_name" to appQuery),
                    thoughtOrMessage = "Opening $appQuery."
                )
            }
        }
        val hindiAppSuffixes = listOf(" kholo", " chalao", " open karo", " chalu karo", " start karo", " khol do", " chala do")
        for (suffix in hindiAppSuffixes) {
            if (lower.endsWith(suffix)) {
                val appQuery = lower.removeSuffix(suffix).trim()
                if (appQuery.isNotBlank()) {
                    return ParsedToolCall(
                        isToolCall = true,
                        toolName = "open_application",
                        arguments = mapOf("package_name" to appQuery),
                        thoughtOrMessage = "Opening $appQuery."
                    )
                }
            }
        }

        // 6. Fast-path Real Installed Mobile Games (e.g. Minecraft, Subway Surfers)
        if (lower.contains("minecraft") || lower == "mc") {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "launch_game",
                arguments = mapOf("game_name" to "minecraft"),
                thoughtOrMessage = "Launching Minecraft (com.mojang.minecraftpe)."
            )
        }
        if (lower.contains("subway surf") || lower.contains("subway surfer")) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "launch_game",
                arguments = mapOf("game_name" to "subwaysurf"),
                thoughtOrMessage = "Launching Subway Surfers."
            )
        }
        if (lower.contains("installed games") || lower.contains("phone ke game") || lower.contains("games list") || lower.contains("games dikhao")) {
            return ParsedToolCall(
                isToolCall = true,
                toolName = "list_installed_games",
                arguments = emptyMap(),
                thoughtOrMessage = "Listing installed mobile games."
            )
        }

        return null
    }
}
