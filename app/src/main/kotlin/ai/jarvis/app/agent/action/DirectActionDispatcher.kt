package ai.jarvis.app.agent.action

import ai.jarvis.app.agent.executor.ActionExecutionResult
import ai.jarvis.app.agent.executor.ActionExecutor
import ai.jarvis.app.data.profile.UserProfile
import android.util.Log

data class DirectActionDispatchResult(
    val handled: Boolean,
    val toolName: String,
    val executionResult: ActionExecutionResult,
    val spokenConfirmation: String
)

object DirectActionDispatcher {

    private const val TAG = "DirectActionDispatcher"

    suspend fun dispatch(
        rawInput: String,
        profile: UserProfile,
        actionExecutor: ActionExecutor
    ): DirectActionDispatchResult? {
        val clean = rawInput.trim()
            .replace(Regex("""^[Oo]pera\s*,?\s*"""), "")
            .trim()
        val lower = clean.lowercase().replace(Regex("""[.,!?]"""), "").trim()

        if (lower.isBlank()) return null

        // Self-development, file/skill/rule creation, or UI customization requests MUST go to Gemini
        // so Opera creates/edits real runtime files instead of triggering premature regex actions.
        val isSelfModOrDevRequest = Regex(
            """(?i)\b(?:skill|module|feature|script|rule|file|code|develop|create|edit|modify|update\s+ui|customize|theme|bg\s*color|accent|placeholder|ui\s+change|ui\s+reset|apna\s+ui|alias|patch|diagnostic|bugs?|backend|kotlin|source|gradle|apk|build|deploy|rollback|github|cloud|watch|watcher|monitor|monitoring|download|banwa)\b|mini[\s_-]?app|dev[\s_-]?bridge|file\s+banao|feature\s+banao|skill\s+banao|rule\s+banao|khud\s+ko\s+edit|apne\s+system|apne\s+app|apne\s+backend|handle\s+kar|fix\s+karo?"""
        ).containsMatchIn(lower)
        if (isSelfModOrDevRequest) {
            return null
        }

        val isJarvis = hasPositivePersonaKeyword(profile.customPersonalityPrompt, "jarvis") ||
                profile.operaPersonality.contains("Professional", ignoreCase = true)
        val isAnime = hasPositivePersonaKeyword(profile.customPersonalityPrompt, "anime") ||
                hasPositivePersonaKeyword(profile.customPersonalityPrompt, "senpai")

        val isQueryOrAnalysis = lower.contains("analyse") || lower.contains("analyze") ||
                lower.contains("batao") || lower.contains("kya hai") || lower.contains("kya chal") ||
                lower.contains("kaise") || lower.contains("kyun") || lower.contains("who") ||
                lower.contains("what") || lower.contains("explain") || lower.contains("samjhao") ||
                lower.contains("photo") || lower.contains("video") || lower.contains("tasveer") ||
                lower.contains("image")

        val sysFileMgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(actionExecutor.context)

        // 00. AI-DEVELOPED DYNAMIC SKILLS (created by Opera in opera_system/skills/*.json)
        val dynamicSkillMatch = sysFileMgr.matchAndExecuteDynamicSkill(clean, actionExecutor)
        if (dynamicSkillMatch != null) {
            val (skill, res) = dynamicSkillMatch
            return DirectActionDispatchResult(
                handled = true,
                toolName = "dynamic_skill:${skill.id}",
                executionResult = res,
                spokenConfirmation = res.summary
            )
        }

        // 00B. AI-SAVED SELF-HEALING COMMAND PATCHES (opera_system/command_patches.json)
        val patchMatch = sysFileMgr.matchAndExecuteCommandPatch(clean, actionExecutor)
        if (patchMatch != null) {
            val (patch, res) = patchMatch
            if (res == null) {
                // "route_to_gemini" patch intentionally bypasses regex fast-paths
                return null
            }
            return DirectActionDispatchResult(
                handled = true,
                toolName = patch.targetTool,
                executionResult = res,
                spokenConfirmation = res.summary
            )
        }

        // 0A. DIRECT YOUTUBE MEDIA PLAYBACK (including compound e.g. "YouTube Khol aur uske andar Tu Mane Meri Jaan song play kar")
        val youtubeQuery = extractYouTubePlayQuery(clean, lower)
        if (youtubeQuery != null) {
            val res = actionExecutor.execute("play_youtube_media", mapOf("query" to youtubeQuery))
            // Empty spokenConfirmation keeps TTS silent so YouTube audio never clashes with Opera's voice!
            return DirectActionDispatchResult(true, "play_youtube_media", res, "")
        }

        // 0B. MULTI-STEP CHAINED ACTION COMMANDS (only for deterministic local hardware/navigation chains; screen/UI/search chains go to AgentOrchestrator!)
        val chainConnectors = Regex("""(?i)\s+(?:aur|and|then|fir|phir|ke\s+baad|uske\s+baad)\s+""")
        val needsAgentReasoning = lower.contains("search") || lower.contains("likh") || lower.contains("type") ||
            lower.contains("send") || lower.contains("bhej") || lower.contains("google") ||
            lower.contains("message") || lower.contains("msg") || lower.contains("theme") ||
            lower.contains("background") || lower.contains("wallpaper") || lower.contains("image") ||
            lower.contains("dekh") || lower.contains("read") || lower.contains("padh")
        if (!isQueryOrAnalysis && !needsAgentReasoning && clean.contains(chainConnectors)) {
            val subtasks = clean.split(chainConnectors).map { it.trim() }.filter { it.isNotBlank() }
            if (subtasks.size > 1) {
                val confirmations = mutableListOf<String>()
                var succeededCount = 0
                var lastTool = "multi_step_task"

                for ((idx, step) in subtasks.withIndex()) {
                    val pct = (((idx + 1).toFloat() / subtasks.size) * 90f).toInt().coerceIn(10, 95)
                    ai.jarvis.app.floating.LiveCaptionManager.onProgress(pct, "Step ${idx + 1}/${subtasks.size}: $step")
                    val subResult = dispatch(step, profile, actionExecutor)
                    if (subResult != null && subResult.executionResult.success) {
                        lastTool = subResult.toolName
                        succeededCount++
                        if (subResult.spokenConfirmation.isNotBlank()) {
                            confirmations.add(subResult.spokenConfirmation)
                        }
                    } else {
                        // Any unrecognized or failed sub-step -> hand off cleanly to Gemini AgentOrchestrator!
                        ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
                        return null
                    }
                    if (idx < subtasks.size - 1) {
                        kotlinx.coroutines.delay(900L)
                    }
                }

                if (succeededCount == 0) {
                    return null
                }

                val combinedText = when {
                    lastTool == "play_youtube_media" -> ""
                    confirmations.isNotEmpty() -> confirmations.distinct().joinToString(" ")
                    isJarvis -> "Multi-stage directive sequence executed successfully, Sir."
                    isAnime -> "Maine saare steps complete kar diye hain Senpai! ✨ 🌸"
                    else -> "Ho gaya! Saare steps complete kar diye hain ✨"
                }

                val overallResult = ActionExecutionResult.success(lastTool, combinedText.ifBlank { "Completed multi-step task" })

                return DirectActionDispatchResult(
                    handled = true,
                    toolName = lastTool,
                    executionResult = overallResult,
                    spokenConfirmation = combinedText
                )
            }
        }

        // 1. FLASHLIGHT / TORCH
        if (lower.contains("torch on") || lower.contains("flashlight on") ||
            lower.contains("torch jalao") || lower.contains("torch chalu") ||
            lower.contains("turn on flashlight") || lower.contains("turn on torch")
        ) {
            val res = actionExecutor.execute("toggle_flashlight", mapOf("enabled" to true))
            val text = when {
                !res.success -> "Flashlight access nahi ho paayi: ${res.error}"
                isJarvis -> "Illumination active, Sir. Flashlight turned on."
                isAnime -> "Flashlight on kar di Senpai! ✨"
                else -> "Haanji Boss, torch on kar di hai! ✨"
            }
            return DirectActionDispatchResult(true, "toggle_flashlight", res, text)
        }

        if (lower.contains("torch off") || lower.contains("flashlight off") ||
            lower.contains("torch band") || lower.contains("torch bujhao") ||
            lower.contains("turn off flashlight") || lower.contains("turn off torch")
        ) {
            val res = actionExecutor.execute("toggle_flashlight", mapOf("enabled" to false))
            val text = when {
                !res.success -> "Flashlight access nahi ho paayi: ${res.error}"
                isJarvis -> "Illumination deactivated, Sir."
                isAnime -> "Flashlight band kar di Senpai! 🌸"
                else -> "Torch band kar di hai Boss! 🌸"
            }
            return DirectActionDispatchResult(true, "toggle_flashlight", res, text)
        }

        // 2. VOLUME CONTROLS
        if (lower.contains("volume up") || lower.contains("volume badhao") ||
            lower.contains("awaaz badhao") || lower.contains("increase volume") ||
            lower.contains("volume tez")
        ) {
            val res = actionExecutor.execute("adjust_volume", mapOf("direction" to "UP"))
            val text = if (isJarvis) "Audio output volume increased, Sir." else "Volume badha di hai Boss! 🔊"
            return DirectActionDispatchResult(true, "adjust_volume", res, text)
        }

        if (lower.contains("volume down") || lower.contains("volume kam") ||
            lower.contains("awaaz kam") || lower.contains("decrease volume") ||
            lower.contains("volume slow") || lower.contains("volume dheere")
        ) {
            val res = actionExecutor.execute("adjust_volume", mapOf("direction" to "DOWN"))
            val text = if (isJarvis) "Audio output volume lowered, Sir." else "Volume kam kar di hai Boss! 🔉"
            return DirectActionDispatchResult(true, "adjust_volume", res, text)
        }

        if (lower.contains("mute volume") || lower.contains("volume mute") ||
            lower.contains("awaaz band karo") || lower.contains("mute karo")
        ) {
            val res = actionExecutor.execute("adjust_volume", mapOf("direction" to "MUTE"))
            val text = if (isJarvis) "Audio output muted, Sir." else "Volume mute kar di hai! 🔇"
            return DirectActionDispatchResult(true, "adjust_volume", res, text)
        }

        // 3. YOUTUBE SEARCH & MEDIA PLAYBACK (Direct Play with Silent TTS to avoid audio clash)
        val ytPlayMatch = Regex("""(?i)^(?:youtube\s*par\s*(.+?)\s*(?:chalao|play\s*karo|lagao|dekho|search\s*karo)|play\s*(.+?)\s*on\s*youtube)$""").find(clean)
        if (ytPlayMatch != null) {
            val query = (ytPlayMatch.groupValues[1].ifBlank { ytPlayMatch.groupValues[2] }).trim()
            val res = actionExecutor.execute("play_youtube_media", mapOf("query" to query))
            // Empty spoken text so TTS does NOT clash with the YouTube video sound!
            return DirectActionDispatchResult(true, "play_youtube_media", res, "")
        }

        if (lower == "gaana chalao" || lower == "gaane chalao" || lower == "play music" ||
            lower == "play song" || lower == "play a song" || lower.startsWith("koi gaana")
        ) {
            val songName = clean.replace(Regex("""(?i)^(?:gaana|gaane|play music|play song|koi gaana)\s*"""), "").trim()
            val finalQuery = if (songName.isNotBlank() && songName.length > 2) songName else "top hindi trending songs"
            val res = actionExecutor.execute("play_youtube_media", mapOf("query" to finalQuery))
            // Empty spoken text so TTS does NOT clash with the YouTube video sound!
            return DirectActionDispatchResult(true, "play_youtube_media", res, "")
        }

        // 4. GLOBAL NAVIGATION GESTURES
        if (lower == "back" || lower == "back jao" || lower == "peeche jao" || lower == "go back" || lower == "back karo") {
            val res = actionExecutor.execute("perform_global_action", mapOf("action" to "BACK"))
            val text = if (isJarvis) "Navigating back, Sir." else "Gayi back! 🌸"
            return DirectActionDispatchResult(true, "perform_global_action", res, text)
        }

        if (lower == "home" || lower == "home jao" || lower == "home screen" || lower == "go home" || lower == "home screen par jao") {
            val res = actionExecutor.execute("perform_global_action", mapOf("action" to "HOME"))
            val text = if (isJarvis) "Returning to device home screen, Sir." else "Home screen par aa gaye Boss! 🌸"
            return DirectActionDispatchResult(true, "perform_global_action", res, text)
        }

        if (lower == "recents" || lower.contains("recent apps") || lower == "open recents" || lower.contains("recent kholo")) {
            val res = actionExecutor.execute("perform_global_action", mapOf("action" to "RECENTS"))
            val text = if (isJarvis) "Displaying recent tasks, Sir." else "Recent apps open kar diye hain Boss! ✨"
            return DirectActionDispatchResult(true, "perform_global_action", res, text)
        }

        if (lower.contains("notification panel") || lower == "notification kholo" || lower == "open notifications" || lower == "notifications kholo") {
            val res = actionExecutor.execute("perform_global_action", mapOf("action" to "NOTIFICATIONS"))
            val text = if (isJarvis) "Opening notification shade, Sir." else "Notification panel open kar diya hai! ✨"
            return DirectActionDispatchResult(true, "perform_global_action", res, text)
        }

        // 5. SCREEN SCROLLING
        if (lower.contains("scroll down") || lower.contains("niche scroll") || lower.contains("niche jao") || lower.contains("niche karo")) {
            val res = actionExecutor.execute("scroll_screen", mapOf("forward" to true))
            val text = if (!res.success) res.error ?: "Scroll nahi ho paaya Boss." else if (isJarvis) "Scrolling viewport downward, Sir." else "Maine screen scroll kar di hai Boss! 🌸"
            return DirectActionDispatchResult(true, "scroll_screen", res, text)
        }

        if (lower.contains("scroll up") || lower.contains("upar scroll") || lower.contains("upar jao") || lower.contains("upar karo")) {
            val res = actionExecutor.execute("scroll_screen", mapOf("forward" to false))
            val text = if (!res.success) res.error ?: "Scroll nahi ho paaya Boss." else if (isJarvis) "Scrolling viewport upward, Sir." else "Maine screen scroll kar di hai Boss! 🌸"
            return DirectActionDispatchResult(true, "scroll_screen", res, text)
        }

        // 6. SCREEN TOUCH / CLICK ELEMENT
        val clickMatch = Regex("""(?i)^(?:click\s*(?:on)?\s*(.+)|tap\s*(?:on)?\s*(.+)|(.+?)\s*par\s*(?:click|touch|tap)\s*karo)$""").find(clean)
        if (clickMatch != null) {
            val target = clickMatch.groupValues[1].ifBlank {
                clickMatch.groupValues[2].ifBlank { clickMatch.groupValues[3] }
            }.trim()

            if (target.isNotBlank() && target.length > 1) {
                val res = actionExecutor.execute("click_screen_element", mapOf("keyword" to target))
                val text = if (res.success) {
                    if (isJarvis) "Interacted with target '$target', Sir." else "Haanji Boss, maine '$target' par tap kar diya hai! ✨"
                } else {
                    if (res.error?.contains("Accessibility", ignoreCase = true) == true) {
                        "Boss, phone ki Accessibility setting off hai. Screen touch karne ke liye phone Settings se OPERA Accessibility on kar lijiye na 🌸"
                    } else {
                        "Screen par '$target' nahi mil paaya Boss. Kripya check karein ki wo screen par dikh raha hai ya nahi."
                    }
                }
                return DirectActionDispatchResult(true, "click_screen_element", res, text)
            }
        }

        // 7. COMMON APPLICATION LAUNCHING (supports both formal "kholo" and casual "khol" / "open kar")
        val appLaunchMatch = Regex("""(?i)^(?:open|launch|start|kholo?|chala(?:o)?)\s+([a-zA-Z0-9\s]+)$""").find(clean)
            ?: Regex("""(?i)^([a-zA-Z0-9\s]+)\s+(?:kholo?|open\s*karo?|chala(?:o)?|start\s*karo?)$""").find(clean)

        if (appLaunchMatch != null && !clean.contains(chainConnectors)) {
            val appQuery = appLaunchMatch.groupValues[1].trim()
            val blockedWords = listOf("system", "settings", "chat", "kuch", "prompt", "personality", "voice", "music", "gaana", "torch")
            if (appQuery.isNotBlank() && !blockedWords.contains(appQuery.lowercase())) {
                val res = actionExecutor.execute("open_application", mapOf("package_name" to appQuery))
                val text = if (res.success) {
                    if (isJarvis) "Launching $appQuery as requested, Sir." else "Haan, $appQuery open kar diya hai ✨"
                } else {
                    "'$appQuery' open nahi ho paaya: ${res.error ?: "App phone mein nahi mili"}"
                }
                return DirectActionDispatchResult(true, "open_application", res, text)
            }
        }

        // Specific Fast-path Apps
        val specificAppPackage = when {
            lower == "youtube" || lower == "youtube khol" || lower == "youtube kholo" || lower == "open youtube" || lower == "youtube open kar" || lower == "youtube open karo" || lower == "youtube chalao" || lower == "youtube chala" -> "com.google.android.youtube"
            lower == "whatsapp" || lower == "whatsapp khol" || lower == "whatsapp kholo" || lower == "open whatsapp" || lower == "whatsapp open kar" || lower == "whatsapp open karo" -> "com.whatsapp"
            lower == "camera" || lower == "camera khol" || lower == "camera kholo" || lower == "open camera" || lower == "camera open kar" || lower.contains("photo khincho") -> "camera"
            lower == "chrome" || lower == "chrome khol" || lower == "chrome kholo" || lower == "open chrome" || lower == "browser khol" || lower == "browser kholo" -> "com.android.chrome"
            lower == "calculator" || lower == "calculator khol" || lower == "calculator kholo" || lower == "open calculator" -> "calculator"
            lower == "settings" || lower == "settings khol" || lower == "settings kholo" || lower == "open settings" -> "settings"
            lower == "instagram" || lower == "instagram khol" || lower == "instagram kholo" || lower == "open instagram" -> "com.instagram.android"
            lower == "spotify" || lower == "spotify khol" || lower == "spotify kholo" || lower == "open spotify" -> "com.spotify.music"
            lower == "gallery" || lower == "gallery khol" || lower == "gallery kholo" || lower == "photos khol" || lower == "photos kholo" -> "gallery"
            else -> null
        }

        if (specificAppPackage != null) {
            val res = if (specificAppPackage == "camera") {
                actionExecutor.execute("take_photo", emptyMap())
            } else if (specificAppPackage == "settings") {
                actionExecutor.execute("open_system_settings", emptyMap())
            } else {
                actionExecutor.execute("open_application", mapOf("package_name" to specificAppPackage))
            }
            val appLabel = specificAppPackage.substringAfterLast(".").replaceFirstChar { it.uppercase() }
            val text = if (res.success) {
                if (isJarvis) "$appLabel interface initialized, Sir." else "Haan, $appLabel open kar diya hai ✨"
            } else {
                "$appLabel open nahi ho paaya: ${res.error ?: "App not found"}"
            }
            return DirectActionDispatchResult(true, "open_application", res, text)
        }

        // 8. SCREEN AWARENESS & SCREEN READING QUERIES
        val isDeepVisualAnalysis = lower.contains("analyse") || lower.contains("analyze") ||
                lower.contains("photo") || lower.contains("video") || lower.contains("tasveer") ||
                lower.contains("image") || lower.contains("detail")
        if (isDeepVisualAnalysis) {
            // Allow Gemini Multimodal Vision to inspect the actual live frame in AgentOrchestrator
            return null
        }

        val isScreenQuery = lower == "can you see the screen" || lower == "can you see my screen" ||
                lower == "kya screen dikh rahi hai" || lower == "kya tum screen dekh sakti ho" ||
                lower == "screen dikh rahi hai" || lower == "screen dekh sakti ho" ||
                lower == "now check" || lower == "ab check karo" || lower == "check karo" ||
                lower == "screen check karo" || lower == "screen par kya hai" ||
                lower == "what is on the screen" || lower == "what is on my screen" ||
                lower == "what's on my screen" || lower == "what's on the screen" ||
                lower == "read screen" || lower == "screen padho" || lower == "kya likha hai screen par" ||
                lower == "screen dekho" || lower == "kya dikh raha hai" || lower == "kya dikh raha hai screen par"

        if (isScreenQuery) {
            val a11yActive = ai.jarvis.app.service.accessibility.JarvisAccessibilityService.isRunning.value &&
                    ai.jarvis.app.service.accessibility.JarvisAccessibilityService.instance != null
            if (!a11yActive) {
                val failureText = if (isJarvis) {
                    "Accessibility permissions are currently inactive, Sir. Please enable OPERA in Android Accessibility Settings."
                } else {
                    "Boss, screen dekhne ke liye phone Settings mein jaakar OPERA Accessibility on kar lijiye na 🌸 Taaki main screen dekh sakun!"
                }
                return DirectActionDispatchResult(
                    true,
                    "inspect_screen",
                    ActionExecutionResult.failure("inspect_screen", failureText),
                    failureText
                )
            } else {
                val sc = ai.jarvis.app.service.accessibility.JarvisAccessibilityService.getCurrentScreenContext()
                val spokenText = if (isJarvis) {
                    "Visual telemetry confirmed, Sir. ${sc.humanDescription}"
                } else if (isAnime) {
                    "Haan Senpai! ${sc.humanDescription}"
                } else {
                    "Haanji Boss! ${sc.humanDescription}"
                }
                return DirectActionDispatchResult(
                    true,
                    "inspect_screen",
                    ActionExecutionResult.success("inspect_screen", sc.humanDescription),
                    spokenText
                )
            }
        }

        // 9. CONTINUOUS AUTONOMOUS WHATSAPP CHAT LOOP ("isse whatsapp par chat karte raho jab tak me mana na karu")
        if (lower.contains("chat karte raho") || lower.contains("baatein karte raho") ||
            lower.contains("chatting karte raho") || lower.contains("auto chat") ||
            (lower.contains("whatsapp") && (lower.contains("chat karo") || lower.contains("reply karte raho") || lower.contains("baat karte raho")))
        ) {
            val text = ai.jarvis.app.whatsapp.ContinuousChatLoopController.start(actionExecutor.context, userInstruction = clean)
            return DirectActionDispatchResult(
                handled = true,
                toolName = "start_continuous_chat",
                executionResult = ActionExecutionResult.success("start_continuous_chat", text),
                spokenConfirmation = text
            )
        }

        if (lower == "chat band karo" || lower == "chat rok do" || lower == "stop chatting" ||
            lower == "auto chat band" || (ai.jarvis.app.whatsapp.ContinuousChatLoopController.isRunning.value && (lower == "stop" || lower == "ruk jao" || lower == "bas karo" || lower.contains("mana")))
        ) {
            val text = ai.jarvis.app.whatsapp.ContinuousChatLoopController.stop()
            return DirectActionDispatchResult(
                handled = true,
                toolName = "stop_continuous_chat",
                executionResult = ActionExecutionResult.success("stop_continuous_chat", text),
                spokenConfirmation = text
            )
        }

        return null
    }

    private fun hasPositivePersonaKeyword(prompt: String, keyword: String): Boolean {
        if (prompt.isBlank()) return false
        val lines = prompt.lines()
        val negationRegex = Regex("""(?i)\b(?:never|not|don't|dont|do\s+not|no|avoid|mat|nahi)\b""")
        for (line in lines) {
            if (line.contains(keyword, ignoreCase = true)) {
                val idx = line.lowercase().indexOf(keyword.lowercase())
                val before = line.substring(0, idx)
                if (!negationRegex.containsMatchIn(before)) {
                    return true
                }
            }
        }
        return false
    }

    private fun extractYouTubePlayQuery(clean: String, lower: String): String? {
        if (!lower.contains("youtube")) return null
        val hasPlaybackVerb = Regex("""(?i)\b(?:play|chala(?:o)?|laga(?:o)?|baja(?:o)?|suna(?:o)?|search|dekho?)\b""").containsMatchIn(lower)
        if (!hasPlaybackVerb) return null
        // Avoid catching scroll / touch / screen inspection commands inside YouTube
        if (lower.contains("scroll") || lower.contains("click") || lower.contains("tap") ||
            lower.contains("screen") || lower.contains("kya dikh") || lower.contains("kya chal")
        ) {
            return null
        }

        val patterns = listOf(
            // e.g. "YouTube Khol aur uske andar Tu Mane Meri Jaan song play kar"
            Regex("""(?i)^(?:open|launch|start)?\s*youtube\s*(?:kholo?|open\s*karo?|chala(?:o)?|start\s*karo?)?\s*(?:aur|and|then|fir|phir)?\s*(?:uske\s*andar|usmein|usme|wahan|there|ismein|isme)?\s*(?:par|pe|mein|me|on|in)?\s*(.+?)\s*(?:song|songs|gaana|gaane|video|music)?\s*(?:play\s*karo?|chala(?:o)?|laga(?:o)?|baja(?:o)?|suna(?:o)?|dekh[eo]?|search\s*karo?)$"""),
            // e.g. "open youtube and play Tu Mane Meri Jaan"
            Regex("""(?i)^(?:open|launch|start|kholo?)\s+youtube\s+(?:and|aur|then|fir|phir)\s+(?:uske\s+andar\s+)?(?:play|search|chala(?:o)?|laga(?:o)?|baja(?:o)?)\s+(.+)$"""),
            // e.g. "play Tu Mane Meri Jaan on youtube"
            Regex("""(?i)^(?:play|chala(?:o)?|laga(?:o)?|baja(?:o)?|suna(?:o)?|search)\s+(.+?)\s+(?:on|in|par|pe|mein|me)\s+youtube$"""),
            // e.g. "Tu Mane Meri Jaan song youtube par play kar"
            Regex("""(?i)^(.+?)\s+(?:on|in|par|pe|mein|me)\s+youtube\s+(?:play\s*karo?|chala(?:o)?|laga(?:o)?|baja(?:o)?|suna(?:o)?|search\s*karo?)$""")
        )

        for (pattern in patterns) {
            val match = pattern.find(clean) ?: continue
            var extracted = match.groupValues[1].trim()
                .replace(Regex("""(?i)^(?:song|gaana|video|music)\s+"""), "")
                .replace(Regex("""(?i)\s+(?:song|songs|gaana|gaane|video|music)$"""), "")
                .trim()
            // Ensure extracted isn't just leftover connector words
            if (extracted.isNotBlank() && extracted.lowercase() !in listOf("youtube", "kuch", "koi", "uske andar", "usme", "par", "pe")) {
                return extracted
            }
        }
        return null
    }
}
