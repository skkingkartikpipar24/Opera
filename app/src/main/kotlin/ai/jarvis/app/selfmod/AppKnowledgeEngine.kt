package ai.jarvis.app.selfmod

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import ai.jarvis.app.device.intelligence.AppResolutionResult
import ai.jarvis.app.device.intelligence.ApplicationResolutionEngine
import ai.jarvis.app.gemini.GeminiKeyRotationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class LearnedAppProfile(
    val id: String,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val isInstalled: Boolean,
    val summary: String,
    val latestUiLayout: String,
    val features: List<String>,
    val clickFlows: Map<String, List<String>>,
    val deepLinks: List<String>,
    val shareMimeTypes: List<String> = emptyList(),
    val updatedAtMillis: Long
)

data class AppLearnResult(
    val ok: Boolean,
    val profile: LearnedAppProfile? = null,
    val report: String
)

/**
 * Automated App Intelligence & UI Click-Map Learner.
 * 1. Checks app on device (package, version, exported activities, deep links)
 * 2. Searches online details + latest UI layout (Google Search Grounding + Play Store metadata)
 * 3. Analyzes all clicks/navigation flows & features
 * 4. Saves complete knowledge into opera_system/app_knowledge/<id>.json
 * 5. Injects learned knowledge into OPERA's prompt whenever using that app.
 */
class AppKnowledgeEngine private constructor(private val context: Context) {

    private val knowledgeDir: File by lazy {
        File(context.filesDir, "opera_system/app_knowledge").apply {
            if (!exists()) mkdirs()
        }
    }

    suspend fun learnApp(appNameQuery: String): AppLearnResult = withContext(Dispatchers.IO) {
        val cleanQuery = appNameQuery.trim()
        if (cleanQuery.isBlank()) {
            return@withContext AppLearnResult(false, report = "App name missing.")
        }

        // Step 1: Check app on device
        val resolver = ApplicationResolutionEngine.getInstance(context)
        val resolution = resolver.resolveRequestedApplication(cleanQuery)
        val resolvedPkg: String
        val resolvedDisplayName: String
        val isInstalled: Boolean

        when (resolution) {
            is AppResolutionResult.Resolved -> {
                resolvedPkg = resolution.app.packageName
                resolvedDisplayName = resolution.app.displayName
                isInstalled = true
            }
            is AppResolutionResult.Ambiguous -> {
                val first = resolution.candidates.firstOrNull()
                resolvedPkg = first?.packageName ?: ""
                resolvedDisplayName = first?.displayName ?: cleanQuery
                isInstalled = first != null
            }
            is AppResolutionResult.NotFound -> {
                resolvedPkg = ""
                resolvedDisplayName = cleanQuery
                isInstalled = false
            }
        }

        var versionName = "unknown"
        val discoveredActivities = mutableListOf<String>()
        val discoveredDeepLinks = mutableListOf<String>()

        if (isInstalled && resolvedPkg.isNotBlank()) {
            try {
                val pm = context.packageManager
                val pkgInfo = pm.getPackageInfo(resolvedPkg, PackageManager.GET_ACTIVITIES)
                versionName = pkgInfo.versionName ?: "unknown"
                pkgInfo.activities
                    ?.filter { it.exported }
                    ?.take(18)
                    ?.forEach { act ->
                        discoveredActivities.add(act.name.substringAfterLast("."))
                    }

                // Check common browsable/view intents supported by this package
                val probeSchemes = listOf("https://", "http://", "market://details?id=$resolvedPkg", "tel:", "mailto:", "geo:0,0")
                probeSchemes.forEach { uriStr ->
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply { setPackage(resolvedPkg) }
                        val handlers = pm.queryIntentActivities(intent, 0)
                        if (handlers.isNotEmpty()) {
                            discoveredDeepLinks.add(uriStr)
                        }
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                Log.w(TAG, "Package inspection partial failure: ${e.message}")
            }

            // Also ensure alias is saved so future launches never fail
            try {
                OperaSystemFileManager.getInstance(context).saveAppAlias(cleanQuery, resolvedPkg)
            } catch (_: Exception) {}
        }

        val discoveredShareTypes = if (isInstalled && resolvedPkg.isNotBlank()) {
            detectSupportedShareMimeTypes(resolvedPkg)
        } else emptyList()

        // Step 2: Fetch online Play Store page snippet (best-effort)
        val playStoreSnippet = if (resolvedPkg.isNotBlank()) {
            fetchPlayStoreSnippet(resolvedPkg)
        } else {
            ""
        }

        // Step 3 & 4: Search online details, latest UI layout, and analyze all click flows via Gemini + Google Search Grounding
        val analysisJson = analyzeAppOnlineWithGemini(
            appName = resolvedDisplayName,
            packageName = resolvedPkg,
            versionName = versionName,
            isInstalled = isInstalled,
            exportedActivities = discoveredActivities,
            discoveredDeepLinks = discoveredDeepLinks,
            playStoreSnippet = playStoreSnippet
        )

        if (analysisJson == null) {
            return@withContext AppLearnResult(
                ok = false,
                report = "Online analysis failed for '$resolvedDisplayName' (check Gemini API key / internet)."
            )
        }

        // Step 5: Parse & save into opera_system/app_knowledge/<slug>.json
        val slug = (resolvedPkg.ifBlank { resolvedDisplayName })
            .lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "_")
            .trim('_')
            .ifBlank { "app_${System.currentTimeMillis()}" }

        val features = mutableListOf<String>()
        analysisJson.optJSONArray("features")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) features.add(item)
            }
        }

        val clickFlows = linkedMapOf<String, List<String>>()
        analysisJson.optJSONObject("click_flows")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val steps = mutableListOf<String>()
                val arr = obj.optJSONArray(k)
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotBlank()) steps.add(s)
                    }
                }
                if (steps.isNotEmpty()) clickFlows[k] = steps
            }
        }

        val mergedDeepLinks = linkedSetOf<String>().apply {
            addAll(discoveredDeepLinks)
            analysisJson.optJSONArray("deep_links")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i).trim()
                    if (item.isNotBlank()) add(item)
                }
            }
        }.toList()

        val profile = LearnedAppProfile(
            id = slug,
            appName = analysisJson.optString("app_name", resolvedDisplayName).ifBlank { resolvedDisplayName },
            packageName = resolvedPkg.ifBlank { analysisJson.optString("package_name", "") },
            versionName = versionName,
            isInstalled = isInstalled,
            summary = analysisJson.optString("summary", ""),
            latestUiLayout = analysisJson.optString("latest_ui_layout", ""),
            features = features,
            clickFlows = clickFlows,
            deepLinks = mergedDeepLinks,
            shareMimeTypes = discoveredShareTypes,
            updatedAtMillis = System.currentTimeMillis()
        )

        saveProfile(profile)

        val report = buildString {
            appendLine("App learned and added to OPERA System (`opera_system/app_knowledge/$slug.json`):")
            appendLine("- App: ${profile.appName} (${profile.packageName.ifBlank { "not installed" }} | v${profile.versionName})")
            appendLine("- Summary: ${profile.summary}")
            appendLine("- Features (${profile.features.size}): ${profile.features.joinToString("; ")}")
            appendLine("- Latest UI: ${profile.latestUiLayout}")
            appendLine("- Click Flows (${profile.clickFlows.size}): ${profile.clickFlows.keys.joinToString(", ")}")
            if (profile.deepLinks.isNotEmpty()) {
                appendLine("- Deep Links: ${profile.deepLinks.joinToString(", ")}")
            }
        }.trim()

        AppLearnResult(ok = true, profile = profile, report = report)
    }

    private fun fetchPlayStoreSnippet(packageName: String): String {
        return try {
            val url = URL("https://play.google.com/store/apps/details?id=$packageName&hl=en&gl=US")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return ""
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val title = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.get(1)?.trim().orEmpty()
            val desc = Regex("""<meta\s+name="description"\s+content="([^"]+)"""")
                .find(html)?.groupValues?.get(1)?.trim().orEmpty()
            listOfNotNull(
                title.takeIf { it.isNotBlank() }?.let { "Title: $it" },
                desc.takeIf { it.isNotBlank() }?.let { "Meta: $it" }
            ).joinToString(" | ").take(900)
        } catch (_: Exception) {
            ""
        }
    }

    private fun analyzeAppOnlineWithGemini(
        appName: String,
        packageName: String,
        versionName: String,
        isInstalled: Boolean,
        exportedActivities: List<String>,
        discoveredDeepLinks: List<String>,
        playStoreSnippet: String
    ): JSONObject? {
        val keyManager = GeminiKeyRotationManager(context)
        val model = keyManager.getSelectedModel()

        val prompt = buildString {
            appendLine("Analyze this Android application completely so an AI Android automation agent can operate every screen, button, icon, and feature without getting stuck.")
            appendLine("App Name: $appName")
            appendLine("Package Name: ${packageName.ifBlank { "unknown" }}")
            appendLine("Installed On Device: $isInstalled (version: $versionName)")
            if (exportedActivities.isNotEmpty()) {
                appendLine("Exported Activities: ${exportedActivities.joinToString(", ")}")
            }
            if (discoveredDeepLinks.isNotEmpty()) {
                appendLine("Detected Deep Links: ${discoveredDeepLinks.joinToString(", ")}")
            }
            if (playStoreSnippet.isNotBlank()) {
                appendLine("Play Store Live Metadata: $playStoreSnippet")
            }
            appendLine()
            appendLine("Use Google Search to verify the app's LATEST Android UI layout (2025/2026), exact tab names, search bar location, icons, menus, and step-by-step click flows for all major features.")
            appendLine("Return ONLY a valid JSON object (no markdown fences) with this exact schema:")
            appendLine("""
                {
                  "app_name": "Official App Name",
                  "package_name": "com.example.app",
                  "summary": "2-sentence overview of what the app does",
                  "latest_ui_layout": "Exact description of top bar, search bar/icon, bottom navigation tabs, floating buttons, and profile/settings menu in the latest Android version",
                  "features": [
                    "Feature 1 description",
                    "Feature 2 description"
                  ],
                  "click_flows": {
                    "Search & Open Item": ["Step 1 exact click/tap", "Step 2 type query & submit", "Step 3 tap result card"],
                    "Primary Action (e.g. Download/Install/Send/Play)": ["Step 1", "Step 2"],
                    "Open Details / Settings / Profile": ["Step 1", "Step 2"]
                  },
                  "deep_links": ["market://details?id=...", "https://..."]
                }
            """.trimIndent())
        }

        // Try with google_search grounding first, fallback to plain generateContent if model rejects grounding
        val groundingModes = listOf(true, false)
        for (useGrounding in groundingModes) {
            val excludedKeys = mutableSetOf<String>()
            var attempts = 0
            while (attempts < 3) {
                val keyInfo = keyManager.getEligibleKey(excludedKeys) ?: break
                val key = keyInfo.key
                excludedKeys.add(key)
                attempts++
                try {
                    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
                    val payload = JSONObject().apply {
                        put("contents", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("parts", JSONArray().apply {
                                    put(JSONObject().apply { put("text", prompt) })
                                })
                            })
                        })
                        if (useGrounding) {
                            put("tools", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("google_search", JSONObject())
                                })
                            })
                        }
                        put("generationConfig", JSONObject().apply {
                            put("temperature", 0.2)
                            put("maxOutputTokens", 2048)
                        })
                    }

                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 40000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                    }
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                    val code = conn.responseCode
                    if (code in 200..299) {
                        val raw = conn.inputStream.bufferedReader().use { it.readText() }
                        conn.disconnect()
                        keyManager.recordSuccess(key)
                        val text = extractGeminiText(raw)
                        val parsed = parseJsonObjectFromText(text)
                        if (parsed != null) return parsed
                    } else {
                        val err = try { conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" }
                        conn.disconnect()
                        if (code == 429) keyManager.recordRateLimit(key)
                        else keyManager.recordFailure(key, "HTTP $code: ${err.take(120)}")
                        if (useGrounding && code == 400) break // retry without google_search grounding
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Gemini app analysis error: ${e.message}")
                }
            }
        }
        return null
    }

    private fun extractGeminiText(rawJson: String): String {
        return try {
            val root = JSONObject(rawJson)
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return ""
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text", "").orEmpty())
                }
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun parseJsonObjectFromText(text: String): JSONObject? {
        val trimmed = text.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            if (start >= 0 && end > start) {
                try {
                    JSONObject(trimmed.substring(start, end + 1))
                } catch (_: Exception) {
                    null
                }
            } else null
        }
    }

    private fun detectSupportedShareMimeTypes(packageName: String): List<String> {
        val pm = context.packageManager
        val types = listOf("text/plain", "image/*", "audio/*", "video/*", "application/pdf", "*/*")
        val supported = mutableListOf<String>()
        for (mime in types) {
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    setPackage(packageName)
                }
                if (pm.queryIntentActivities(intent, 0).isNotEmpty()) {
                    supported.add(mime)
                }
            } catch (_: Exception) {}
        }
        return supported
    }

    /**
     * Scans ALL launchable apps on the device and generates opera_system/app_knowledge/<pkg>.json
     * for every app (metadata, exported activities, deep links, share MIME types), then enriches
     * priority apps online in the background.
     */
    suspend fun learnAllInstalledApps(maxOnlineEnrich: Int = 6): String = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
            .distinctBy { it.activityInfo?.packageName }
            .filter { it.activityInfo?.packageName != context.packageName }

        var localCount = 0
        val needsOnline = mutableListOf<String>()

        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            val appName = ri.loadLabel(pm)?.toString()?.trim()?.ifBlank { pkg } ?: pkg
            val slug = pkg.lowercase().replace(Regex("[^a-z0-9._-]+"), "_").trim('_')
            val existingFile = File(knowledgeDir, "$slug.json")

            if (!existingFile.exists()) {
                var versionName = "unknown"
                val activities = mutableListOf<String>()
                val deepLinks = mutableListOf<String>()
                try {
                    val pkgInfo = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                    versionName = pkgInfo.versionName ?: "unknown"
                    pkgInfo.activities?.filter { it.exported }?.take(15)?.forEach {
                        activities.add(it.name.substringAfterLast("."))
                    }
                    listOf("https://", "http://", "market://details?id=$pkg", "tel:", "mailto:", "geo:0,0").forEach { u ->
                        val i = Intent(Intent.ACTION_VIEW, Uri.parse(u)).setPackage(pkg)
                        if (pm.queryIntentActivities(i, 0).isNotEmpty()) deepLinks.add(u)
                    }
                } catch (_: Exception) {}

                val shareTypes = detectSupportedShareMimeTypes(pkg)
                val autoFlows = linkedMapOf<String, List<String>>()
                autoFlows["Open App"] = listOf("open_application('$appName')")
                if (shareTypes.isNotEmpty()) {
                    autoFlows["Share/Send Content"] = listOf("Use share_media_to_app(app_name='$appName', file_query='...') supporting ${shareTypes.joinToString(", ")}")
                }
                if (activities.isNotEmpty()) {
                    autoFlows["Exported Screens"] = activities.take(6)
                }

                val profile = LearnedAppProfile(
                    id = slug,
                    appName = appName,
                    packageName = pkg,
                    versionName = versionName,
                    isInstalled = true,
                    summary = "$appName ($pkg v$versionName) installed on device.",
                    latestUiLayout = "Analyzed locally via PackageManager (${activities.size} exported activities). Use live screen @(x,y) coords or call learn_app('$appName') for full online UI.",
                    features = buildList {
                        add("Launch $appName ($pkg)")
                        if (shareTypes.isNotEmpty()) add("Direct Share/Send (${shareTypes.joinToString(", ")})")
                        if (deepLinks.isNotEmpty()) add("Deep Links (${deepLinks.joinToString(", ")})")
                        if (activities.isNotEmpty()) add("Activities: ${activities.take(5).joinToString(", ")}")
                    },
                    clickFlows = autoFlows,
                    deepLinks = deepLinks,
                    shareMimeTypes = shareTypes,
                    updatedAtMillis = System.currentTimeMillis()
                )
                saveProfile(profile)
                localCount++
                needsOnline.add(pkg)
            }
        }

        // Enrich top priority/newly added apps online (bounded to avoid API quota spike)
        var onlineEnriched = 0
        for (pkg in needsOnline.take(maxOnlineEnrich)) {
            try {
                val res = learnApp(pkg)
                if (res.ok) onlineEnriched++
            } catch (_: Exception) {}
        }

        "Scanned ${resolveInfos.size} installed apps: $localCount new app profiles created in opera_system/app_knowledge/, $onlineEnriched enriched online."
    }

    private fun saveProfile(profile: LearnedAppProfile) {
        val obj = JSONObject().apply {
            put("id", profile.id)
            put("app_name", profile.appName)
            put("package_name", profile.packageName)
            put("version_name", profile.versionName)
            put("is_installed", profile.isInstalled)
            put("summary", profile.summary)
            put("latest_ui_layout", profile.latestUiLayout)
            put("features", JSONArray(profile.features))
            put("click_flows", JSONObject().apply {
                profile.clickFlows.forEach { (k, v) -> put(k, JSONArray(v)) }
            })
            put("deep_links", JSONArray(profile.deepLinks))
            put("share_mime_types", JSONArray(profile.shareMimeTypes))
            put("updated_at", profile.updatedAtMillis)
        }
        File(knowledgeDir, "${profile.id}.json").writeText(obj.toString(2))
    }

    fun listLearnedApps(): List<LearnedAppProfile> {
        val files = knowledgeDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            try {
                val obj = JSONObject(file.readText())
                val features = mutableListOf<String>()
                obj.optJSONArray("features")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { features.add(it) }
                    }
                }
                val clickFlows = linkedMapOf<String, List<String>>()
                obj.optJSONObject("click_flows")?.let { cf ->
                    val keys = cf.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val steps = mutableListOf<String>()
                        cf.optJSONArray(k)?.let { arr ->
                            for (i in 0 until arr.length()) {
                                arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { steps.add(it) }
                            }
                        }
                        if (steps.isNotEmpty()) clickFlows[k] = steps
                    }
                }
                val deepLinks = mutableListOf<String>()
                obj.optJSONArray("deep_links")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { deepLinks.add(it) }
                    }
                }
                val shareTypes = mutableListOf<String>()
                obj.optJSONArray("share_mime_types")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { shareTypes.add(it) }
                    }
                }
                LearnedAppProfile(
                    id = obj.optString("id", file.nameWithoutExtension),
                    appName = obj.optString("app_name", file.nameWithoutExtension),
                    packageName = obj.optString("package_name", ""),
                    versionName = obj.optString("version_name", "unknown"),
                    isInstalled = obj.optBoolean("is_installed", false),
                    summary = obj.optString("summary", ""),
                    latestUiLayout = obj.optString("latest_ui_layout", ""),
                    features = features,
                    clickFlows = clickFlows,
                    deepLinks = deepLinks,
                    shareMimeTypes = shareTypes,
                    updatedAtMillis = obj.optLong("updated_at", 0L)
                )
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.updatedAtMillis }
    }

    fun findRelevantKnowledge(text: String): List<LearnedAppProfile> {
        val lower = text.lowercase()
        return listLearnedApps().filter { app ->
            lower.contains(app.appName.lowercase()) ||
                (app.packageName.isNotBlank() && lower.contains(app.packageName.lowercase()))
        }
    }

    fun formatPromptContext(profiles: List<LearnedAppProfile>): String {
        if (profiles.isEmpty()) return ""
        return buildString {
            profiles.take(2).forEach { p ->
                appendLine("[LEARNED APP KNOWLEDGE: ${p.appName} (${p.packageName.ifBlank { "uninstalled" }})]")
                if (p.latestUiLayout.isNotBlank()) appendLine("Latest UI: ${p.latestUiLayout}")
                if (p.features.isNotEmpty()) appendLine("Features: ${p.features.joinToString("; ")}")
                if (p.clickFlows.isNotEmpty()) {
                    appendLine("Exact Click Flows:")
                    p.clickFlows.forEach { (flowName, steps) ->
                        appendLine("  * $flowName: ${steps.joinToString(" -> ")}")
                    }
                }
                if (p.deepLinks.isNotEmpty()) {
                    appendLine("Deep Links: ${p.deepLinks.joinToString(", ")}")
                }
                if (p.shareMimeTypes.isNotEmpty()) {
                    appendLine("Direct Share Support: ${p.shareMimeTypes.joinToString(", ")} (use share_media_to_app)")
                }
            }
        }.trim()
    }

    companion object {
        private const val TAG = "AppKnowledgeEngine"
        @Volatile private var instance: AppKnowledgeEngine? = null

        fun getInstance(context: Context): AppKnowledgeEngine {
            return instance ?: synchronized(this) {
                instance ?: AppKnowledgeEngine(context.applicationContext).also { instance = it }
            }
        }
    }
}
