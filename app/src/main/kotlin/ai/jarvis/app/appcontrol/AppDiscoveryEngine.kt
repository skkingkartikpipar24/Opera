package ai.jarvis.app.appcontrol

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService

data class DiscoveredApp(
    val label: String,
    val packageName: String,
    val launchActivity: String?,
    val isSystemApp: Boolean,
    val aliases: List<String>
)

class AppDiscoveryEngine(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val appCache = mutableMapOf<String, DiscoveredApp>()

    // Predefined popular and OEM aliases
    private val commonAliases = mapOf(
        "calculator" to listOf("calc", "calculator", "math"),
        "camera" to listOf("cam", "camera", "photo", "recorder"),
        "chrome" to listOf("browser", "web", "internet", "google"),
        "clock" to listOf("alarm", "timer", "stopwatch", "clock"),
        "settings" to listOf("settings", "config", "preferences"),
        "youtube" to listOf("yt", "video", "youtube"),
        "photos" to listOf("gallery", "images", "photos", "album"),
        "messages" to listOf("sms", "mms", "text", "messaging"),
        "phone" to listOf("dialer", "call", "contacts", "telephone")
    )

    init {
        refreshInstalledApps()
    }

    fun refreshInstalledApps(): List<DiscoveredApp> {
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos: List<ResolveInfo> = try {
            packageManager.queryIntentActivities(intent, 0)
        } catch (_: Exception) {
            emptyList()
        }

        appCache.clear()
        val apps = mutableListOf<DiscoveredApp>()

        for (info in resolveInfos) {
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(packageManager).toString()
            val activityName = info.activityInfo.name
            val isSystem = (info.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0

            val assignedAliases = mutableListOf<String>()
            val labelLower = label.lowercase()
            for ((key, aliases) in commonAliases) {
                if (labelLower.contains(key) || pkg.contains(key)) {
                    assignedAliases.addAll(aliases)
                }
            }

            val discovered = DiscoveredApp(
                label = label,
                packageName = pkg,
                launchActivity = activityName,
                isSystemApp = isSystem,
                aliases = assignedAliases.distinct()
            )
            appCache[pkg] = discovered
            apps.add(discovered)
        }
        return apps
    }

    fun findApp(query: String): DiscoveredApp? {
        val q = query.lowercase().trim()
        if (appCache.isEmpty()) refreshInstalledApps()

        // 1. Direct package match
        appCache[q]?.let { return it }

        // 2. Exact label match
        appCache.values.firstOrNull { it.label.equals(q, ignoreCase = true) }?.let { return it }

        // 3. Alias match
        appCache.values.firstOrNull { app -> app.aliases.any { it.equals(q, ignoreCase = true) } }?.let { return it }

        // 4. Substring in label or package
        return appCache.values.firstOrNull {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    fun launchApp(target: String): Boolean {
        val app = findApp(target)
        val pkg = app?.packageName ?: target
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun navigateBack(): Boolean {
        return JarvisAccessibilityService.performAction("BACK")
    }

    fun navigateHome(): Boolean {
        return JarvisAccessibilityService.performAction("HOME")
    }

    fun openRecentTasks(): Boolean {
        return JarvisAccessibilityService.performAction("RECENTS")
    }

    fun getDiscoveredApps(): List<DiscoveredApp> {
        if (appCache.isEmpty()) refreshInstalledApps()
        return appCache.values.toList()
    }
}
