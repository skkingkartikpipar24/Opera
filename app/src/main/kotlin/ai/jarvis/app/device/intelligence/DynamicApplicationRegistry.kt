package ai.jarvis.app.device.intelligence

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * DynamicApplicationRegistry: Continuously updated, multilingual registry of all installed
 * and launchable applications on the Android device.
 * Fulfills Section 2 of Step 13.11.
 */
class DynamicApplicationRegistry private constructor(private val context: Context) {

    companion object {
        private const val TAG = "DynamicAppRegistry"

        @Volatile
        private var instance: DynamicApplicationRegistry? = null

        fun getInstance(context: Context): DynamicApplicationRegistry {
            return instance ?: synchronized(this) {
                instance ?: DynamicApplicationRegistry(context.applicationContext).also { instance = it }
            }
        }
    }

    private val packageManager: PackageManager = context.packageManager
    private val appMap = mutableMapOf<String, InstalledAppMetadata>()
    private val lock = Any()

    private val _installedApps = MutableStateFlow<List<InstalledAppMetadata>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppMetadata>> = _installedApps.asStateFlow()

    private val _lastRefreshTimestamp = MutableStateFlow(0L)
    val lastRefreshTimestamp: StateFlow<Long> = _lastRefreshTimestamp.asStateFlow()

    init {
        refreshRegistry()
    }

    /**
     * Discovers all launchable and installed applications on the device.
     */
    fun refreshRegistry(): List<InstalledAppMetadata> {
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos: List<ResolveInfo> = try {
            packageManager.queryIntentActivities(launcherIntent, 0)
        } catch (e: Exception) {
            Log.e(TAG, "Error querying launcher activities", e)
            emptyList()
        }

        val apps = mutableListOf<InstalledAppMetadata>()

        for (info in resolveInfos) {
            val pkg = info.activityInfo.packageName
            val label = try {
                info.loadLabel(packageManager).toString().trim()
            } catch (_: Exception) {
                pkg
            }
            val activityName = info.activityInfo.name
            val appInfo = info.activityInfo.applicationInfo
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isEnabled = appInfo.enabled

            var verName: String? = null
            var verCode: Long = 0L
            var targetSdk = 0
            var permissions: List<String> = emptyList()

            try {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                }
                verName = pkgInfo.versionName
                verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    pkgInfo.versionCode.toLong()
                }
                targetSdk = pkgInfo.applicationInfo?.targetSdkVersion ?: 0
                permissions = pkgInfo.requestedPermissions?.toList() ?: emptyList()
            } catch (_: Exception) {}

            val category = classifyAppCategory(pkg, label, permissions)
            val aliases = generateAliases(pkg, label, category)

            val metadata = InstalledAppMetadata(
                displayName = label,
                packageName = pkg,
                launchActivity = activityName,
                isSystemApp = isSystem,
                isEnabled = isEnabled,
                versionName = verName,
                versionCode = verCode,
                targetSdk = targetSdk,
                category = category,
                aliases = aliases,
                requestedPermissions = permissions
            )
            apps.add(metadata)
        }

        synchronized(lock) {
            appMap.clear()
            for (app in apps) {
                appMap[app.packageName] = app
            }
            _installedApps.value = apps
            _lastRefreshTimestamp.value = System.currentTimeMillis()
        }

        Log.i(TAG, "Discovered ${apps.size} launchable applications on device.")
        return apps
    }

    /**
     * Resolves natural user queries like:
     * "Opera kholo", "Browser kholo", "WhatsApp par message bhejo", "Jisme coding karta hoon woh kholo"
     */
    fun resolveApplication(query: String, liveForegroundPackage: String? = null): AppResolutionResult {
        val cleanQuery = query.trim().lowercase()
        val allApps = synchronized(lock) { appMap.values.toList() }

        if (allApps.isEmpty()) {
            refreshRegistry()
        }

        // 1. Direct package match
        if (cleanQuery.contains(".")) {
            allApps.firstOrNull { it.packageName.equals(cleanQuery, ignoreCase = true) }?.let { app ->
                val isForeground = (liveForegroundPackage != null && liveForegroundPackage.equals(app.packageName, ignoreCase = true))
                return AppResolutionResult.Resolved(app, app.packageName, 1.0f, isForeground)
            }
        }

        // 2. Exact Display Name Match
        allApps.firstOrNull { it.displayName.equals(cleanQuery, ignoreCase = true) }?.let { app ->
            val isForeground = (liveForegroundPackage != null && liveForegroundPackage.equals(app.packageName, ignoreCase = true))
            return AppResolutionResult.Resolved(app, app.displayName, 1.0f, isForeground)
        }

        // 3. Multilingual / Phonetic Alias Match
        val aliasMatches = allApps.filter { app ->
            app.aliases.any { alias -> alias.equals(cleanQuery, ignoreCase = true) }
        }
        if (aliasMatches.size == 1) {
            val app = aliasMatches.first()
            val isForeground = (liveForegroundPackage != null && liveForegroundPackage.equals(app.packageName, ignoreCase = true))
            return AppResolutionResult.Resolved(app, cleanQuery, 0.95f, isForeground)
        } else if (aliasMatches.size > 1) {
            return AppResolutionResult.Ambiguous(
                query = query,
                candidates = aliasMatches,
                explanation = "Aapke phone me ${aliasMatches.size} aise apps hain jo '${query}' se match karte hain: ${aliasMatches.joinToString { it.displayName }}. Kripya bataiye kaunsa kholna hai?"
            )
        }

        // 4. Functional Category Match (e.g. "browser kholo", "video editor kholo", "coding app kholo")
        val categoryRequested = when {
            cleanQuery.contains("browser") || cleanQuery.contains("ब्राउज़र") || cleanQuery.contains("internet") || cleanQuery.contains("net surfar") -> AppCategory.BROWSER
            !cleanQuery.contains("chatgpt") && !cleanQuery.contains("snapchat") && !cleanQuery.contains("wechat") &&
                (cleanQuery.contains("messaging") || Regex("""\bchat\b""").containsMatchIn(cleanQuery) || cleanQuery.contains("मैसेज") || cleanQuery.contains("संदेश")) -> AppCategory.MESSAGING
            cleanQuery.contains("video edit") || cleanQuery.contains("वीडियो एडिट") || cleanQuery.contains("reel edit") -> AppCategory.VIDEO_EDITOR
            cleanQuery.contains("coding") || cleanQuery.contains("code editor") || cleanQuery.contains("कोडिंग") || cleanQuery.contains("terminal") -> AppCategory.CODING_DEV
            cleanQuery.contains("camera") || cleanQuery.contains("कैमरा") || cleanQuery.contains("photo khicho") -> AppCategory.CAMERA
            cleanQuery.contains("gallery") || cleanQuery.contains("गैलरी") || cleanQuery.contains("photo dikhao") -> AppCategory.GALLERY
            cleanQuery.contains("calc") || cleanQuery.contains("कैलकुलेटर") || cleanQuery.contains("hisaab") -> AppCategory.UTILITY
            cleanQuery.contains("setting") || cleanQuery.contains("सेटिंग") -> AppCategory.SYSTEM_SETTINGS
            else -> null
        }

        if (categoryRequested != null) {
            val categoryApps = allApps.filter { it.category == categoryRequested }
            if (categoryApps.size == 1) {
                val app = categoryApps.first()
                val isForeground = (liveForegroundPackage != null && liveForegroundPackage.equals(app.packageName, ignoreCase = true))
                return AppResolutionResult.Resolved(app, categoryRequested.displayName, 0.90f, isForeground)
            } else if (categoryApps.size > 1) {
                // If one of them is already in the foreground, prefer the foreground one!
                if (liveForegroundPackage != null) {
                    val fgApp = categoryApps.firstOrNull { it.packageName.equals(liveForegroundPackage, ignoreCase = true) }
                    if (fgApp != null) {
                        return AppResolutionResult.Resolved(fgApp, categoryRequested.displayName, 0.95f, true)
                    }
                }
                // Return ambiguous query to let user choose
                return AppResolutionResult.Ambiguous(
                    query = query,
                    candidates = categoryApps,
                    explanation = "Aapke phone me ${categoryApps.size} ${categoryRequested.displayName} apps hain: ${categoryApps.joinToString { it.displayName }}. Kripya bataiye kaunsa use karna hai?"
                )
            }
        }

        // 5. Substring Match in Display Name or Package
        val substringMatches = allApps.filter { app ->
            app.displayName.lowercase().contains(cleanQuery) ||
                    app.packageName.lowercase().contains(cleanQuery) ||
                    app.aliases.any { it.contains(cleanQuery) }
        }

        if (substringMatches.size == 1) {
            val app = substringMatches.first()
            val isForeground = (liveForegroundPackage != null && liveForegroundPackage.equals(app.packageName, ignoreCase = true))
            return AppResolutionResult.Resolved(app, app.displayName, 0.80f, isForeground)
        } else if (substringMatches.size > 1) {
            return AppResolutionResult.Ambiguous(
                query = query,
                candidates = substringMatches,
                explanation = "Aapke phone me ${substringMatches.size} apps mile: ${substringMatches.joinToString { it.displayName }}. Kaunsa kholna chahte hain?"
            )
        }

        // 6. Application Not Found (Honest explanation, zero hallucination)
        return AppResolutionResult.NotFound(
            query = query,
            explanation = "'${query}' naam ka koi application aapke phone me installed nahi mila. Kripya check kijiye ya Play Store se install kijiye 🌸"
        )
    }

    fun getAppByPackage(packageName: String): InstalledAppMetadata? {
        return synchronized(lock) { appMap[packageName] }
    }

    fun getAppsByCategory(category: AppCategory): List<InstalledAppMetadata> {
        return synchronized(lock) { appMap.values.filter { it.category == category } }
    }

    private fun classifyAppCategory(pkg: String, label: String, perms: List<String>): AppCategory {
        val lowerPkg = pkg.lowercase()
        val lowerLabel = label.lowercase()

        return when {
            lowerPkg.contains("opera") || lowerPkg.contains("chrome") || lowerPkg.contains("browser") ||
                    lowerPkg.contains("firefox") || lowerPkg.contains("brave") || lowerPkg.contains("vivaldi") -> AppCategory.BROWSER

            lowerPkg.contains("whatsapp") || lowerPkg.contains("telegram") || lowerPkg.contains("signal") ||
                    lowerPkg.contains("mms") || lowerPkg.contains("messaging") || lowerLabel.contains("messages") -> AppCategory.MESSAGING

            lowerPkg.contains("youtube") || lowerPkg.contains("spotify") || lowerPkg.contains("music") ||
                    lowerPkg.contains("audio") || lowerPkg.contains("media") || lowerPkg.contains("wynk") || lowerPkg.contains("jiosaavn") -> AppCategory.MEDIA_PLAYER

            lowerPkg.contains("videoeditor") || lowerPkg.contains("inshot") || lowerPkg.contains("capcut") ||
                    lowerPkg.contains("kinemaster") || lowerPkg.contains("vn") || lowerLabel.contains("video editor") -> AppCategory.VIDEO_EDITOR

            lowerPkg.contains("termux") || lowerPkg.contains("acode") || lowerPkg.contains("github") ||
                    lowerPkg.contains("compiler") || lowerPkg.contains("code") || lowerLabel.contains("coding") -> AppCategory.CODING_DEV

            lowerPkg.contains("camera") || lowerLabel.contains("camera") -> AppCategory.CAMERA

            lowerPkg.contains("gallery") || lowerPkg.contains("photos") || lowerLabel.contains("gallery") || lowerLabel.contains("photos") -> AppCategory.GALLERY

            lowerPkg.contains("instagram") || lowerPkg.contains("twitter") || lowerPkg.contains("facebook") ||
                    lowerPkg.contains("reddit") || lowerPkg.contains("snapchat") || lowerPkg.contains("linkedin") -> AppCategory.SOCIAL

            lowerPkg.contains("maps") || lowerPkg.contains("navigation") || lowerLabel.contains("maps") -> AppCategory.NAVIGATION

            lowerPkg.contains("dialer") || lowerPkg.contains("phone") || lowerPkg.contains("contacts") || lowerLabel.contains("phone") -> AppCategory.COMMUNICATION

            lowerPkg.contains("calculator") || lowerPkg.contains("clock") || lowerPkg.contains("alarm") ||
                    lowerPkg.contains("recorder") || lowerPkg.contains("filemanager") || lowerPkg.contains("files") -> AppCategory.UTILITY

            lowerPkg.contains("settings") || lowerLabel.contains("settings") -> AppCategory.SYSTEM_SETTINGS

            else -> AppCategory.GENERIC
        }
    }

    private fun generateAliases(pkg: String, label: String, category: AppCategory): Set<String> {
        val aliases = mutableSetOf<String>()
        val lLabel = label.lowercase()
        val lPkg = pkg.lowercase()

        aliases.add(lLabel)
        aliases.add(lLabel.replace(" ", ""))

        // Package suffix
        val suffix = lPkg.substringAfterLast(".")
        if (suffix.isNotBlank()) aliases.add(suffix)

        // Common apps multilingual Hindi / Hinglish aliases
        when {
            lPkg.contains("opera") || lLabel.contains("opera") -> {
                aliases.addAll(listOf("opera", "ओपेरा", "opera browser", "browser", "net surfar", "ओपेरा ब्राउज़र"))
            }
            lPkg.contains("whatsapp") || lLabel.contains("whatsapp") -> {
                aliases.addAll(listOf("whatsapp", "व्हाट्सएप", "वॉटसएप", "wa", "whatsap", "व्हाट्सऐप"))
            }
            lPkg.contains("youtube") || lLabel.contains("youtube") -> {
                aliases.addAll(listOf("youtube", "यूट्यूब", "yt", "utube", "युट्यूब"))
            }
            lPkg.contains("chrome") || lLabel.contains("chrome") -> {
                aliases.addAll(listOf("chrome", "क्रोम", "google chrome", "गूगल क्रोम"))
            }
            category == AppCategory.CAMERA || lLabel.contains("camera") -> {
                aliases.addAll(listOf("camera", "कैमरा", "cam", "photo recorder"))
            }
            category == AppCategory.GALLERY || lLabel.contains("photos") || lLabel.contains("gallery") -> {
                aliases.addAll(listOf("gallery", "photos", "गैलरी", "फोटो", "फ़ोटो"))
            }
            category == AppCategory.UTILITY && (lLabel.contains("calc") || lPkg.contains("calc")) -> {
                aliases.addAll(listOf("calculator", "कैलकुलेटर", "calc", "hisaab", "हिसाब"))
            }
            category == AppCategory.SYSTEM_SETTINGS || lLabel.contains("settings") -> {
                aliases.addAll(listOf("settings", "सेटिंग्स", "setting", "phone settings", "फ़ोन सेटिंग्स"))
            }
            category == AppCategory.VIDEO_EDITOR || lLabel.contains("video editor") -> {
                aliases.addAll(listOf("video editor", "वीडियो एडिटर", "video editing app"))
            }
            category == AppCategory.CODING_DEV || lLabel.contains("coding") -> {
                aliases.addAll(listOf("coding", "code editor", "कोडिंग", "coding app"))
            }
        }

        return aliases
    }
}
