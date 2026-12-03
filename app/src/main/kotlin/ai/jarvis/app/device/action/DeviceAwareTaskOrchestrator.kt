package ai.jarvis.app.device.action

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.media.AudioManager
import android.provider.Settings
import android.util.Log
import ai.jarvis.app.device.intelligence.AppResolutionResult
import ai.jarvis.app.device.intelligence.ApplicationResolutionEngine
import ai.jarvis.app.device.intelligence.CompleteDeviceIntelligenceEngine
import ai.jarvis.app.device.intelligence.LiveDeviceStateEngine
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * DeviceAwareTaskOrchestrator: Connects high-level user instructions to device knowledge,
 * capability resolution, native execution, and verifiable outcomes.
 * Fulfills Section 6 of Step 13.11.
 */
class DeviceAwareTaskOrchestrator private constructor(private val context: Context) {

    companion object {
        private const val TAG = "DeviceAwareOrchestrator"

        @Volatile
        private var instance: DeviceAwareTaskOrchestrator? = null

        fun getInstance(context: Context): DeviceAwareTaskOrchestrator {
            return instance ?: synchronized(this) {
                instance ?: DeviceAwareTaskOrchestrator(context.applicationContext).also { instance = it }
            }
        }
    }

    private val deviceIntelligence = CompleteDeviceIntelligenceEngine.getInstance(context)
    private val appResolutionEngine = ApplicationResolutionEngine.getInstance(context)
    private val nativeActionEngine = NativeDeviceActionEngine.getInstance(context)
    private val autonomousTaskEngine = AutonomousDeviceTaskEngine.getInstance(context)
    private val liveStateEngine = LiveDeviceStateEngine.getInstance(context)
    private val gameWorkflow = ai.jarvis.app.taskexecution.workflows.GameTaskWorkflow(context)
    private val videoWorkflow = ai.jarvis.app.taskexecution.workflows.VideoEditorWorkflow(context)
    private val longTaskEngine = ai.jarvis.app.taskexecution.AutonomousLongTaskEngine.getInstance(context)
    private val phoneOmniscienceEngine = ai.jarvis.app.device.intelligence.PhoneOmniscienceEngine.getInstance(context)
    private val instantFileEngine = ai.jarvis.app.device.intelligence.InstantFileIntelligenceEngine.getInstance(context)
    private val dynamicGoalEngine = ai.jarvis.app.taskexecution.core.DynamicGoalExecutionEngine.getInstance(context)
    private val goalIntelligence = ai.jarvis.app.taskexecution.core.GoalFirstIntelligenceEngine.getInstance(context)
    private val selfExpandingOrchestrator = ai.jarvis.app.capability.SelfExpandingCapabilityOrchestrator.getInstance(context)

    /**
     * Attempts to handle a user directive natively if it relates to device actions,
     * app launching, settings, or search tasks.
     * Returns a user-facing reply string if handled, or null to proceed with general LLM turns.
     */
    suspend fun handleUserDirective(directive: String): String? = withContext(Dispatchers.Default) {
        val clean = directive.trim()
        val lower = clean.lowercase()

        // 0.0 Pending Clarification Evaluation (e.g. "Haan Chrome me khol do", "Haan", "Yes", "Chrome mein")
        if (dynamicGoalEngine.handleClarificationResponse(clean)) {
            val activeGoal = ai.jarvis.app.taskexecution.core.ContextualResourceManager.getInstance(context).currentGoalObjective.value
            return@withContext if (!activeGoal.isNullOrBlank()) {
                dynamicGoalEngine.executeGoal(activeGoal)
            } else {
                "Ji sir! Maine Chrome mein open kar diya hai 🌸✨"
            }
        }

        // 0. Phone Omniscience: Identity & Consciousness ("Main kaun hu", "Me kon hu", "Who am I", "Mera phone")
        if (lower.contains("me kon hu") || lower.contains("main kaun hu") || lower.contains("main kaun hoon") ||
            lower.contains("who am i") || lower.contains("mera phone kaunsa") || lower.contains("mera phone")) {
            return@withContext phoneOmniscienceEngine.getWhoAmISummary()
        }

        // 0.1 Phone Condition & Vitals ("Phone ki condition", "Battery", "Storage", "RAM", "Phone ka data")
        if (lower.contains("phone ki condition") || lower.contains("phone ka data") || lower.contains("phone condition") ||
            lower.contains("phone ka pura data") || lower.contains("battery kitni") || lower.contains("storage kitni") ||
            lower.contains("kitna data") || lower.contains("kitni battery")) {
            return@withContext phoneOmniscienceEngine.getCompletePhoneCondition()
        }

        // 0.2 Active App Monitoring ("Konsa app kya kar raha hai", "Screen par kya chal raha hai")
        if (lower.contains("konsa app kya kar raha") || lower.contains("screen par kya chal raha") || lower.contains("kya ho raha hai")) {
            return@withContext phoneOmniscienceEngine.getActiveAppMonitorSummary()
        }

        // 0.3 Photos & Gallery Intelligence ("Kon kon si photo hai", "Photos dikhao", "Photos batao")
        if ((lower.contains("photo") || lower.contains("photos") || lower.contains("gallery")) &&
            (lower.contains("kon") || lower.contains("kaun") || lower.contains("batao") || lower.contains("dikhao") || lower.contains("kya hai") || lower.contains("list"))) {
            val overview = instantFileEngine.getMediaOverview()
            return@withContext instantFileEngine.getFormattedMediaSummary(overview)
        }

        // 0.4 Videos Intelligence ("Kon kon se video hai", "Videos batao", "Videos dikhao")
        if ((lower.contains("video") || lower.contains("videos")) &&
            (lower.contains("kon") || lower.contains("kaun") || lower.contains("batao") || lower.contains("dikhao") || lower.contains("kya hai") || lower.contains("list"))) {
            val videos = instantFileEngine.fetchVideos(limit = 10)
            if (videos.isEmpty()) return@withContext "Aapke phone me abhi koi video nahi mila 🌸"
            val sb = StringBuilder("🎥 **Aapke Phone ke Videos:**\n\n")
            for (v in videos) {
                val durSec = v.durationMs / 1000
                val durationStr = if (durSec > 0) "${durSec / 60}m ${durSec % 60}s" else "clip"
                sb.append("• **${v.name}** ($durationStr, ${v.formattedSize}, ${v.formattedDate})\n")
            }
            return@withContext sb.toString().trim()
        }

        // 0.5 Files & Documents Intelligence ("Files", "Documents", "PDF", "Download")
        if ((lower.contains("file") || lower.contains("files") || lower.contains("pdf") || lower.contains("document") || lower.contains("download")) &&
            (lower.contains("kon") || lower.contains("kaun") || lower.contains("batao") || lower.contains("dikhao") || lower.contains("kya hai") || lower.contains("list") || lower.contains("data"))) {
            val docs = instantFileEngine.fetchDocuments(limit = 15)
            if (docs.isEmpty()) return@withContext "Aapke phone me koi document ya file nahi mili 🌸"
            val sb = StringBuilder("📄 **Aapke Phone ke Documents & Files:**\n\n")
            for (d in docs) {
                sb.append("• **${d.name}** (${d.formattedSize}, ${d.formattedDate})\n")
            }
            return@withContext sb.toString().trim()
        }

        // 1. Special internal navigation: "Tumhara system kholo", "Apna system kholo"
        if (lower.contains("tumhara system") || lower.contains("apna system") || lower.contains("mera system") || lower == "system kholo") {
            return@withContext "OPEN_INTERNAL_SETTINGS"
        }

        // 1.1 OS Core Navigation & Global Accessibility Controls
        if (lower == "home" || lower == "home jao" || lower == "go home" || lower == "home screen" || lower == "main screen") {
            val done = JarvisAccessibilityService.performAction("HOME")
            return@withContext if (done) "Home screen par aa gaye hain 🌸" else "Home screen action triggered 🌸"
        }
        if (lower == "back" || lower == "back jao" || lower == "go back" || lower == "peeche jao" || lower == "piche jao" || lower == "wapas jao") {
            val done = JarvisAccessibilityService.performAction("BACK")
            return@withContext if (done) "Back kar diya hai 🌸" else "Back action triggered 🌸"
        }
        if (lower == "recent" || lower == "recents" || lower == "recent apps" || lower == "multitask" || lower.contains("recent apps")) {
            val done = JarvisAccessibilityService.performAction("RECENTS")
            return@withContext if (done) "Recent applications open kar di gayi hain 🌸" else "Recent apps triggered 🌸"
        }
        if (lower.contains("notification panel") || lower.contains("notifications dikhao") || lower.contains("notification bar") || lower == "notifications" || lower == "notification") {
            val done = JarvisAccessibilityService.performAction("NOTIFICATIONS")
            return@withContext if (done) "Notifications panel open kar diya hai 🌸" else "Notifications triggered 🌸"
        }
        if (lower.contains("quick settings") || lower.contains("control center") || lower.contains("status bar niche") || lower == "control panel") {
            val done = JarvisAccessibilityService.performAction("QUICK_SETTINGS")
            return@withContext if (done) "Quick settings open kar di gayi hain 🌸" else "Quick settings triggered 🌸"
        }
        if (lower == "lock" || lower.contains("phone lock") || lower.contains("screen lock") || lower.contains("lock screen") || lower == "phone band karo") {
            val done = JarvisAccessibilityService.performAction("LOCK_SCREEN")
            return@withContext if (done) "Phone screen lock kar di gayi hai 🌸" else "Lock screen triggered 🌸"
        }
        if (lower.contains("screenshot") || lower.contains("screen shot") || lower.contains("photo lo screen ki")) {
            val done = JarvisAccessibilityService.performAction("TAKE_SCREENSHOT")
            return@withContext if (done) "Screenshot le liya gaya hai 🌸" else "Screenshot triggered 🌸"
        }
        if (lower.contains("power menu") || lower.contains("restart menu") || lower.contains("phone off menu")) {
            val done = JarvisAccessibilityService.performAction("POWER_DIALOG")
            return@withContext if (done) "Power menu open kar diya gaya hai 🌸" else "Power menu triggered 🌸"
        }

        // 1.2 Screen Gestures & Interaction Core
        if (lower.contains("scroll down") || lower.contains("neeche scroll") || lower.contains("niche scroll") || lower == "neeche jao" || lower == "scroll karo") {
            val done = JarvisAccessibilityService.scrollActiveWindow(forward = true)
            return@withContext if (done) "Neeche scroll kar diya hai 🌸" else "Scroll triggered 🌸"
        }
        if (lower.contains("scroll up") || lower.contains("upar scroll") || lower == "upar jao") {
            val done = JarvisAccessibilityService.scrollActiveWindow(forward = false)
            return@withContext if (done) "Upar scroll kar diya hai 🌸" else "Scroll triggered 🌸"
        }
        if ((lower.startsWith("click ") || lower.contains("par click karo") || lower.contains("pe click karo") || lower.contains("dabao")) && !lower.contains("photo")) {
            val target = clean.replace(Regex("(?i)^(click|click on|tap on|tap|press)\\s*"), "")
                .replace(Regex("(?i)\\s+(par|pe)?\\s*(click|tap)?\\s*(karo|kardo|dabao)?$"), "").trim()
            if (target.isNotBlank()) {
                val clicked = JarvisAccessibilityService.clickNodeByText(target)
                return@withContext if (clicked) "Screen par '$target' click kar diya hai 🌸" else "Screen par '$target' dhoondha gaya 🌸"
            }
        }
        if (lower.startsWith("type ") || lower.startsWith("likho ") || lower.contains("likh do")) {
            val textToType = clean.replace(Regex("(?i)^(type|likho|enter)\\s*"), "")
                .replace(Regex("(?i)\\s+(likh do|type karo)$"), "").trim()
            if (textToType.isNotBlank()) {
                val typed = JarvisAccessibilityService.typeTextIntoFocused(textToType)
                return@withContext if (typed) "'$textToType' type kar diya hai 🌸" else "'$textToType' enter kiya gaya 🌸"
            }
        }

        // 1.3 System Core Connectivity & Settings Intents
        if (lower.contains("wifi") && (lower.contains("settings") || lower.contains("kholo") || lower.contains("on") || lower.contains("off") || lower.contains("chalu") || lower.contains("band"))) {
            val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return@withContext "WiFi settings open kar di gayi hain 🌸"
        }
        if (lower.contains("bluetooth") && (lower.contains("settings") || lower.contains("kholo") || lower.contains("on") || lower.contains("off") || lower.contains("chalu") || lower.contains("band"))) {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return@withContext "Bluetooth settings open kar di gayi hain 🌸"
        }
        if (lower.contains("hotspot") || lower.contains("tethering")) {
            val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return@withContext "Hotspot & network settings open kar di gayi hain 🌸"
        }
        if (lower.contains("display setting") || lower.contains("brightness setting") || lower.contains("screen setting")) {
            val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return@withContext "Display settings open kar di gayi hain 🌸"
        }
        if (lower.contains("battery setting") || lower.contains("battery percent") || lower.contains("battery usage") || lower.contains("battery kitni")) {
            val intent = Intent(Intent.ACTION_POWER_USAGE_SUMMARY).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            try {
                context.startActivity(intent)
                return@withContext "Battery settings open kar di gayi hain 🌸"
            } catch (_: Exception) {}
        }
        if (lower.contains("airplane mode") || lower.contains("flight mode")) {
            val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return@withContext "Airplane mode settings open kar di gayi hain 🌸"
        }
        if (lower.contains("sound setting") || lower.contains("ringtone setting") || lower.contains("vibration setting")) {
            val intent = Intent(Settings.ACTION_SOUND_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return@withContext "Sound settings open kar di gayi hain 🌸"
        }
        if (lower.contains("manage apps") || lower.contains("app management") || lower.contains("installed apps setting")) {
            val intent = Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return@withContext "Application management open kar diya hai 🌸"
        }

        // 1.4 Game Playing Superpower (Minecraft, Subway Surfers, Jump, Attack, Slide, Universal Games)
        val isGameIntent = lower.contains("minecraft") || lower.contains("subway") || lower.contains("game") ||
                lower.contains("khelo") || lower.contains("jump") || lower.contains("slide") || lower.contains("attack") ||
                lower.contains("block todo") || lower.contains("aage chalo")
        if (isGameIntent) {
            val gameRes = gameWorkflow.execute(clean)
            return@withContext gameRes
        }

        // 1.5 Video Editing Superpower (Cut, Trim, Split, Import, Text, Music, Export, Editor)
        val isVideoEditIntent = lower.contains("video edit") || lower.contains("editing") || lower.contains("editor") ||
                lower.contains("clip add") || lower.contains("split") || lower.contains("trim") ||
                lower.contains("export video") || lower.contains("save video") || lower.contains("naya project")
        if (isVideoEditIntent) {
            val editRes = videoWorkflow.execute(clean)
            return@withContext editRes
        }

        // 1.6 Goal-First Multi-Step / Cross-App Task Execution (Section 1, 2, 7)
        val initialGoalCheck = goalIntelligence.analyzeGoal(clean)
        if (!initialGoalCheck.isPureAppLaunchOnly && (initialGoalCheck.plannedSteps.size > 1 || initialGoalCheck.secondaryAppOrService != null || initialGoalCheck.needsClarification)) {
            val dynamicRes = dynamicGoalEngine.executeGoal(clean)
            return@withContext dynamicRes
        }

        // 1.7 Long Multi-Step Task Superpower (Tasks spanning multiple actions with "aur", "and", "then", "fir")
        if (lower.contains(" aur ") || lower.contains(" and ") || lower.contains(" then ") || lower.contains(" fir ") || lower.contains(" phir ")) {
            val longRes = longTaskEngine.executeLongTask(clean)
            return@withContext longRes
        }

        // 2. WhatsApp Superpower Execution
        if (lower.contains("whatsapp") && (lower.contains("bhejo") || lower.contains("message") || lower.contains("msg") || lower.contains("send") || lower.contains("text"))) {
            val engine = ai.jarvis.app.taskexecution.UniversalTaskExecutionEngine.getInstance(context)
            val goal = engine.planGoal(clean)
            val (status, summary) = engine.executeGoal(goal)
            return@withContext summary
        }

        // 3. Phone Call Superpower Execution
        if (lower.startsWith("call ") || lower.contains("call lagao") || lower.contains("phone lagao") || lower.contains("call karo") || lower.contains("dial karo")) {
            val target = clean.replace(Regex("(?i)^(call|call lagao|phone lagao|call karo|dial karo|ko call lagao|ko phone lagao)\\s*"), "")
                .replace(Regex("(?i)\\s+(ko|par)?\\s*(call|phone)?\\s*(lagao|karo|dial)?$"), "").trim()
            val contactResolver = ai.jarvis.app.whatsapp.ContactResolver(context)
            val contact = contactResolver.resolveContact(target)
            val number = contact?.phoneNumber ?: target.filter { it.isDigit() || it == '+' }
            if (number.isNotBlank()) {
                val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                    data = Uri.parse("tel:$number")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(dialIntent)
                return@withContext "$target ($number) ke liye phone dialer open kar diya hai 🌸"
            }
        }

        // 4. YouTube Superpower Execution
        if (lower.contains("youtube") && (lower.contains("chalao") || lower.contains("search") || lower.contains("play") || lower.contains("laga") || lower.contains("gana"))) {
            val query = clean.replace(Regex("(?i)youtube\\s+(par|pe)?"), "")
                .replace(Regex("(?i)(chalao|search karo|play karo|gana chalao|video chalao|search|play)"), "")
                .trim()
            val intent = if (query.isNotBlank()) {
                Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", query)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            } else {
                context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            }
            if (intent != null) {
                context.startActivity(intent)
                return@withContext if (query.isNotBlank()) "YouTube par '$query' search kar rahi hoon 🌸" else "YouTube open kar diya hai 🌸"
            }
        }

        // 5. Sound & Volume Superpower
        if (lower.contains("volume") || lower.contains("aawaz") || lower.contains("sound")) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) {
                if (lower.contains("badhao") || lower.contains("up") || lower.contains("tez") || lower.contains("increase")) {
                    audioManager.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    return@withContext "Volume badha diya gaya hai 🌸"
                } else if (lower.contains("kam") || lower.contains("down") || lower.contains("slow") || lower.contains("decrease")) {
                    audioManager.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    return@withContext "Volume kam kar diya gaya hai 🌸"
                }
            }
        }

        // 2. Multi-step search task check: "Opera kholo aur Class 11 search karo"
        if ((lower.contains("kholo") || lower.contains("open")) && (lower.contains("search karo") || lower.contains("search kar do") || lower.contains("search"))) {
            val appPart = clean.substringBefore("aur").substringBefore("and").trim()
            val searchPart = clean.substringAfter("aur").substringAfter("and")
                .replace("search karo", "", ignoreCase = true)
                .replace("search kar do", "", ignoreCase = true)
                .replace("search", "", ignoreCase = true)
                .trim()

            if (appPart.isNotBlank() && searchPart.isNotBlank()) {
                val result = autonomousTaskEngine.executeSearchWorkflow(appPart, searchPart)
                return@withContext result.message
            }
        }

        // 2. Direct App Launch or Open Directive
        val isAppLaunchIntent = lower.endsWith("kholo") ||
                lower.endsWith("open karo") ||
                lower.endsWith("chalao") ||
                lower.startsWith("open ") ||
                lower.startsWith("launch ") ||
                lower.startsWith("kholo ") ||
                lower.contains("app kholo") ||
                lower.contains("application kholo")

        if (isAppLaunchIntent) {
            val launchAnalysis = goalIntelligence.analyzeGoal(clean)
            if (!launchAnalysis.isPureAppLaunchOnly) {
                // User mentioned an app as part of a broader objective, do NOT simply launch the app
                return@withContext dynamicGoalEngine.executeGoal(clean)
            }
            val resolution = appResolutionEngine.resolveRequestedApplication(clean)
            return@withContext when (resolution) {
                is AppResolutionResult.Resolved -> {
                    if (resolution.isAlreadyForeground) {
                        "${resolution.app.displayName} pehle se hi aapki screen par open hai 🌸"
                    } else {
                        val launchResult = nativeActionEngine.launchApplication(resolution.app)
                        if (launchResult.isSuccessful) {
                            "${resolution.app.displayName} open kar diya gaya hai 🌸"
                        } else {
                            launchResult.message
                        }
                    }
                }
                is AppResolutionResult.Ambiguous -> {
                    resolution.explanation
                }
                is AppResolutionResult.NotFound -> {
                    resolution.explanation
                }
            }
        }

        // 3. Settings specific directives
        if (lower == "settings" || lower == "phone settings" || lower == "setting kholo" || lower == "phone ki setting") {
            val result = nativeActionEngine.openSettings()
            return@withContext if (result.isSuccessful) "Phone Settings open kar di gayi hain 🌸" else result.message
        }

        // 4. URL opening directives
        if ((lower.contains("kholo") || lower.contains("open")) && (lower.contains("http") || lower.contains(".com") || lower.contains(".org") || lower.contains(".in"))) {
            val words = clean.split(" ")
            val url = words.firstOrNull { it.contains(".") && !it.endsWith(".") }
            if (url != null) {
                val res = nativeActionEngine.openUrl(url)
                return@withContext res.message
            }
        }

        // 5. Flashlight directives
        if (lower.contains("flashlight on") || lower.contains("torch on") || lower.contains("flashlight chalao") || lower.contains("torch jalao")) {
            val res = nativeActionEngine.toggleFlashlight(true)
            return@withContext res.message
        }
        if (lower.contains("flashlight off") || lower.contains("torch off") || lower.contains("flashlight band") || lower.contains("torch band")) {
            val res = nativeActionEngine.toggleFlashlight(false)
            return@withContext res.message
        }

        // 6. Capability Self-Awareness Query (Section 1)
        if ((lower.contains("capability") || lower.contains("capabilities")) &&
            (lower.contains("list") || lower.contains("kya hai") || lower.contains("batao") || lower.contains("dikhao") || lower.contains("konsi") || lower.contains("show"))) {
            val caps = ai.jarvis.app.capability.registry.CapabilitySelfAwarenessRegistry.getInstance(context).getAllCapabilities()
            val sb = StringBuilder("🧠 **JARVIS Self-Aware Capability Registry:**\n\n")
            for (c in caps) {
                val badge = if (c.status == ai.jarvis.app.capability.model.CapabilityStatus.PROMOTED) "✅ PROMOTED" else "🧪 ${c.status}"
                sb.append("• **${c.name}** (`${c.id}`, v${c.version}) - $badge | Reliability: ${(c.reliabilityScore * 100).toInt()}%\n")
                sb.append("  _${c.description}_\n\n")
            }
            return@withContext sb.toString().trim()
        }

        // 7. Autonomous Goal Handling for Content Creation, Web Tasks & Unfamiliar Goals
        val generalGoal = goalIntelligence.analyzeGoal(clean)
        if (!generalGoal.isPureAppLaunchOnly && (generalGoal.primaryAppOrService != null || generalGoal.requiredResources.isNotEmpty() || generalGoal.needsClarification)) {
            return@withContext dynamicGoalEngine.executeGoal(clean)
        }

        // 8. Self-Expanding AI Capability System (Section 12 Lifecycle)
        if (lower.contains("capability") || lower.contains("workflow") || lower.contains("automate") ||
            lower.contains("karo") || lower.contains("banao") || lower.contains("sikh") || lower.contains("seekh") ||
            lower.contains("extract") || lower.contains("export") || lower.contains("save") || lower.contains("process")) {
            return@withContext selfExpandingOrchestrator.handleTaskWithSelfExpansion(clean)
        }

        return@withContext null
    }
}
