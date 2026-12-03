package ai.jarvis.app.taskexecution.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log

/**
 * ServiceCapability: Describes how a requested service or platform can be accessed on this device.
 */
sealed class ServiceCapability {
    data class NativeApp(val packageName: String, val appLabel: String, val launchIntent: Intent) : ServiceCapability()
    data class WebInterface(val serviceName: String, val webUrl: String, val browserPackage: String?) : ServiceCapability()
    data class ClarificationRequired(
        val serviceName: String,
        val naturalQuestion: String,
        val fallbackWebUrl: String
    ) : ServiceCapability()
    data class Unavailable(val serviceName: String, val reason: String) : ServiceCapability()
}

/**
 * LiveCapabilityDiscoveryEngine: Discovers capabilities on live device state without hardcoding.
 * If an app like Google Flow is not installed, it checks web alternatives and user preferences
 * rather than endlessly searching for an APK.
 *
 * Implements Section 3 of Core Rearchitecture.
 */
class LiveCapabilityDiscoveryEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CapabilityDiscovery"

        @Volatile
        private var instance: LiveCapabilityDiscoveryEngine? = null

        fun getInstance(context: Context): LiveCapabilityDiscoveryEngine {
            return instance ?: synchronized(this) {
                instance ?: LiveCapabilityDiscoveryEngine(context.applicationContext).also { instance = it }
            }
        }

        // Well-known services and their web fallbacks
        private val WEB_FALLBACKS = mapOf(
            "google flow" to "https://labs.google/flow",
            "flow" to "https://labs.google/flow",
            "chatgpt" to "https://chatgpt.com",
            "openai" to "https://chatgpt.com",
            "gemini" to "https://gemini.google.com",
            "claude" to "https://claude.ai",
            "canva" to "https://canva.com",
            "capcut" to "https://www.capcut.com/editor",
            "midjourney" to "https://www.midjourney.com",
            "runway" to "https://runwayml.com",
            "luma" to "https://lumalabs.ai/dream-machine",
            "elevenlabs" to "https://elevenlabs.io",
            "instagram" to "https://www.instagram.com",
            "twitter" to "https://x.com",
            "x" to "https://x.com"
        )
    }

    private val packageManager: PackageManager = context.packageManager
    private val resourceManager = ContextualResourceManager.getInstance(context)

    /**
     * Resolves how to access a requested application or service.
     */
    fun resolveCapability(serviceQuery: String): ServiceCapability {
        val clean = serviceQuery.trim().lowercase()
        Log.i(TAG, "Resolving capability for service query: '$clean'")

        // 1. Check for installed native applications
        val installedApp = findInstalledApp(clean)
        if (installedApp != null) {
            val launchIntent = packageManager.getLaunchIntentForPackage(installedApp.packageName)
            if (launchIntent != null) {
                launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                Log.i(TAG, "Found native app: ${installedApp.label} (${installedApp.packageName})")
                return ServiceCapability.NativeApp(
                    packageName = installedApp.packageName,
                    appLabel = installedApp.label,
                    launchIntent = launchIntent
                )
            }
        }

        // 2. Not installed as a native app -> Check web alternatives
        val webUrl = findWebAlternative(clean)
        if (webUrl != null) {
            val userDecision = resourceManager.getUserDecision(clean)
            val browserPkg = findAvailableBrowserPackage()

            if (userDecision == "browser" || userDecision == "chrome" || userDecision == "allow_web") {
                Log.i(TAG, "Using remembered decision 'browser' for service '$clean' ($webUrl)")
                return ServiceCapability.WebInterface(
                    serviceName = serviceQuery,
                    webUrl = webUrl,
                    browserPackage = browserPkg
                )
            }

            // User has not yet decided -> ask natural Opera clarification once!
            val naturalQuestion = "Sir, $serviceQuery aapke phone mein installed nahi hai. Main Chrome mein open kar loon? 🌸"
            return ServiceCapability.ClarificationRequired(
                serviceName = serviceQuery,
                naturalQuestion = naturalQuestion,
                fallbackWebUrl = webUrl
            )
        }

        // 3. Check if user input is an explicit web URL
        if (clean.contains(".com") || clean.contains(".ai") || clean.contains(".org") || clean.startsWith("http")) {
            val url = if (!clean.startsWith("http")) "https://$clean" else clean
            return ServiceCapability.WebInterface(
                serviceName = serviceQuery,
                webUrl = url,
                browserPackage = findAvailableBrowserPackage()
            )
        }

        // 4. Fallback search via browser
        val searchUrl = "https://www.google.com/search?q=" + Uri.encode(serviceQuery)
        val browserPkg = findAvailableBrowserPackage()
        return ServiceCapability.WebInterface(
            serviceName = serviceQuery,
            webUrl = searchUrl,
            browserPackage = browserPkg
        )
    }

    private data class AppMatch(val packageName: String, val label: String)

    private fun findInstalledApp(serviceName: String): AppMatch? {
        val installed = packageManager.getInstalledApplications(0)
        for (info in installed) {
            val label = packageManager.getApplicationLabel(info).toString().lowercase()
            val pkg = info.packageName.lowercase()

            if (label == serviceName || pkg.endsWith(".$serviceName") || label.contains(serviceName) && serviceName.length > 3) {
                return AppMatch(info.packageName, packageManager.getApplicationLabel(info).toString())
            }
        }
        return null
    }

    private fun findWebAlternative(serviceName: String): String? {
        // Direct key lookup
        WEB_FALLBACKS[serviceName]?.let { return it }

        // Partial match
        for ((key, url) in WEB_FALLBACKS) {
            if (serviceName.contains(key) || key.contains(serviceName)) {
                return url
            }
        }
        return null
    }

    fun findAvailableBrowserPackage(): String? {
        val browsers = listOf("com.android.chrome", "com.opera.browser", "org.mozilla.firefox", "com.microsoft.emmx")
        for (pkg in browsers) {
            try {
                packageManager.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: PackageManager.NameNotFoundException) {}
        }
        return null
    }
}
