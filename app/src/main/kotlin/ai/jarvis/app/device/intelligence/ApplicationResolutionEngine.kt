package ai.jarvis.app.device.intelligence

import android.content.Context
import android.util.Log

/**
 * ApplicationResolutionEngine: Translates natural language user intents into validated,
 * installed Android applications, checking for ambiguity and existing foreground status.
 * Fulfills Section 4 of Step 13.11.
 */
class ApplicationResolutionEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "AppResolutionEngine"

        @Volatile
        private var instance: ApplicationResolutionEngine? = null

        fun getInstance(context: Context): ApplicationResolutionEngine {
            return instance ?: synchronized(this) {
                instance ?: ApplicationResolutionEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appRegistry = DynamicApplicationRegistry.getInstance(context)
    private val liveStateEngine = LiveDeviceStateEngine.getInstance(context)

    /**
     * Resolves an app query from a natural language directive:
     * Examples:
     * "Browser kholo"
     * "Opera kholo"
     * "Mera messaging app kholo"
     * "Video editor kholo"
     * "Jisme coding karta hoon woh kholo"
     */
    fun resolveRequestedApplication(prompt: String): AppResolutionResult {
        val clean = prompt.trim()
        val lower = clean.lowercase()
        val currentFg = liveStateEngine.getCurrentForegroundPackage()

        // 0. Check AI-saved runtime self-healing app aliases (opera_system/app_aliases.json) FIRST!
        val sysMgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val aliasedPkg = sysMgr.resolveCustomAppAlias(lower) ?: sysMgr.resolveCustomAppAlias(extractTargetQuery(lower))
        if (!aliasedPkg.isNullOrBlank()) {
            val aliasRes = appRegistry.resolveApplication(aliasedPkg, currentFg)
            if (aliasRes is AppResolutionResult.Resolved) {
                Log.i(TAG, "Resolved via runtime self-healing alias '$prompt' -> ${aliasRes.app.packageName}")
                return aliasRes
            }
        }

        // Extract target noun phrase
        val extractedTarget = extractTargetQuery(lower)
        Log.i(TAG, "Resolving target '$extractedTarget' from user prompt '$prompt' (current foreground: $currentFg)")

        val resolution = appRegistry.resolveApplication(extractedTarget, currentFg)

        return when (resolution) {
            is AppResolutionResult.Resolved -> {
                Log.i(TAG, "Successfully resolved '$extractedTarget' -> ${resolution.app.displayName} (${resolution.app.packageName}) [isFg=${resolution.isAlreadyForeground}]")
                resolution
            }
            is AppResolutionResult.Ambiguous -> {
                Log.w(TAG, "Ambiguous resolution for '$extractedTarget': ${resolution.candidates.size} candidates")
                resolution
            }
            is AppResolutionResult.NotFound -> {
                // Secondary check: maybe the original full prompt contains an app name
                val secondary = appRegistry.resolveApplication(clean, currentFg)
                if (secondary is AppResolutionResult.Resolved) {
                    secondary
                } else {
                    Log.w(TAG, "Application not found on device for query: '$extractedTarget'")
                    resolution
                }
            }
        }
    }

    private fun extractTargetQuery(text: String): String {
        var clean = text
        val triggerPrefixes = listOf(
            "kholo", "open karo", "chalao", "launch karo", "start karo", "open", "launch", "run",
            "khol do", "open kar do", "dikhao", "mera", "meri", "woh", "jo", "par jao"
        )
        val triggerSuffixes = listOf(
            "kholo", "open karo", "chalao", "launch karo", "start karo", "khol do", "kholna hai",
            "app kholo", "application kholo", "open kar do", "dikhao", "pe jao", "par jao"
        )

        for (suffix in triggerSuffixes) {
            if (clean.endsWith(suffix)) {
                clean = clean.removeSuffix(suffix).trim()
            }
        }
        for (prefix in triggerPrefixes) {
            if (clean.startsWith(prefix)) {
                clean = clean.removePrefix(prefix).trim()
            }
        }

        // Special descriptive phrases
        return when {
            clean.contains("coding") || clean.contains("code") || clean.contains("programming") -> "coding"
            clean.contains("video edit") || clean.contains("video editor") -> "video editor"
            !clean.contains("chatgpt") && !clean.contains("snapchat") && !clean.contains("wechat") &&
                (clean.contains("messaging") || clean.contains("message") || Regex("""\bchat\b""").containsMatchIn(clean)) -> "messaging"
            clean.contains("browser") || clean.contains("net surfar") || clean.contains("internet") -> "browser"
            clean.contains("calculator") || clean.contains("hisaab") -> "calculator"
            clean.contains("camera") || clean.contains("photo") -> "camera"
            clean.contains("gallery") -> "gallery"
            clean.contains("settings") -> "settings"
            clean.isNotBlank() -> clean
            else -> text
        }
    }
}
