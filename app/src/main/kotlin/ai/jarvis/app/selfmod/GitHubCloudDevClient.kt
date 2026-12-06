package ai.jarvis.app.selfmod

import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.core.content.FileProvider
import ai.jarvis.app.floating.LiveCaptionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GitHubCloudConfig(
    val owner: String = "",
    val repo: String = "",
    val branch: String = "main",
    val token: String = ""
) {
    val isReady: Boolean get() = owner.isNotBlank() && repo.isNotBlank() && token.isNotBlank()
}

data class GitHubApiResult(
    val ok: Boolean,
    val body: String = "",
    val json: JSONObject? = null,
    val error: String? = null
)

/**
 * Zero-PC Cloud Software Developer Client backed by GitHub REST API + GitHub Actions.
 * Credentials are stored strictly locally in SharedPreferences (never in the repository).
 */
class GitHubCloudDevClient private constructor(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    @Volatile private var lastCommittedSha: String = ""

    fun getConfig(): GitHubCloudConfig = GitHubCloudConfig(
        owner = prefs.getString(KEY_OWNER, "")?.trim() ?: "",
        repo = prefs.getString(KEY_REPO, "")?.trim() ?: "",
        branch = prefs.getString(KEY_BRANCH, "main")?.trim()?.ifBlank { "main" } ?: "main",
        token = prefs.getString(KEY_TOKEN, "")?.trim() ?: ""
    )

    fun configure(owner: String, repo: String, token: String, branch: String = "main"): GitHubCloudConfig {
        val cleanOwner = owner.trim().trim('/')
        val cleanRepo = repo.trim().removeSuffix(".git").trim('/').let {
            if (it.contains("/")) it.substringAfterLast("/") else it
        }
        val cleanToken = token.trim()
        val cleanBranch = branch.trim().ifBlank { "main" }
        prefs.edit()
            .putString(KEY_OWNER, cleanOwner)
            .putString(KEY_REPO, cleanRepo)
            .putString(KEY_TOKEN, cleanToken)
            .putString(KEY_BRANCH, cleanBranch)
            .apply()
        return getConfig()
    }

    suspend fun getStatus(): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) {
            return@withContext GitHubApiResult(
                ok = false,
                error = "GitHub Cloud Dev abhi configured nahi hai. Settings -> GitHub Cloud Self-Build me Owner, Repo, aur GitHub Token daalein (ya 'configure_github_cloud' bolein)."
            )
        }
        val repoRes = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}", cfg)
        if (!repoRes.ok) return@withContext repoRes
        val runsRes = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/actions/runs?per_page=3", cfg)
        val out = JSONObject().apply {
            put("repo", "${cfg.owner}/${cfg.repo}")
            put("branch", cfg.branch)
            put("private", repoRes.json?.optBoolean("private", false) ?: false)
            put("defaultBranch", repoRes.json?.optString("default_branch", cfg.branch))
            put("recentRuns", runsRes.json?.optJSONArray("workflow_runs") ?: JSONArray())
        }
        GitHubApiResult(ok = true, body = out.toString(2), json = out)
    }

    suspend fun listFiles(subdir: String = "", query: String = ""): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) return@withContext missingConfigError()
        val res = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/git/trees/${cfg.branch}?recursive=1", cfg)
        if (!res.ok) return@withContext res
        val tree = res.json?.optJSONArray("tree") ?: JSONArray()
        val prefix = subdir.trim().replace("\\", "/").trim('/')
        val q = query.trim().lowercase()
        val files = mutableListOf<String>()
        for (i in 0 until tree.length()) {
            val item = tree.optJSONObject(i) ?: continue
            if (item.optString("type") != "blob") continue
            val p = item.optString("path")
            if (prefix.isNotBlank() && !p.startsWith(prefix)) continue
            if (q.isNotBlank() && !p.lowercase().contains(q)) continue
            files.add(p)
            if (files.size >= 150) break
        }
        val out = JSONObject().put("files", JSONArray(files)).put("count", files.size)
        GitHubApiResult(ok = true, body = files.joinToString("\n"), json = out)
    }

    suspend fun searchCode(query: String, subdir: String = ""): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) return@withContext missingConfigError()
        val q = query.trim()
        if (q.isBlank()) return@withContext GitHubApiResult(ok = false, error = "Missing search query.")

        val treeRes = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/git/trees/${cfg.branch}?recursive=1", cfg)
        if (!treeRes.ok) return@withContext treeRes
        val tree = treeRes.json?.optJSONArray("tree") ?: JSONArray()
        val prefix = subdir.trim().replace("\\", "/").trim('/')
        val candidatePaths = mutableListOf<String>()
        for (i in 0 until tree.length()) {
            val item = tree.optJSONObject(i) ?: continue
            if (item.optString("type") != "blob") continue
            val p = item.optString("path")
            if (prefix.isNotBlank() && !p.startsWith(prefix)) continue
            if (p.endsWith(".kt") || p.endsWith(".xml") || p.endsWith(".kts") || p.endsWith(".yml") || p.endsWith(".json") || p.endsWith(".pro") || p.endsWith(".properties")) {
                candidatePaths.add(p)
            }
        }
        // Prioritize UI screens & core files first so common UI/feature searches return in <2s
        val prioritized = candidatePaths.sortedBy { p ->
            when {
                p.contains("/ui/screens/") -> 0
                p.endsWith("MainActivity.kt") -> 1
                p.contains("/ui/") -> 2
                p.contains("/agent/") -> 3
                p.contains("/selfmod/") -> 4
                else -> 5
            }
        }

        val matches = mutableListOf<String>()
        val qLower = q.lowercase()
        val branchEncoded = URLEncoder.encode(cfg.branch, "UTF-8")
        coroutineScope {
            for (batch in prioritized.chunked(15)) {
                if (matches.size >= 25) break
                val batchResults = batch.map { p ->
                    async(Dispatchers.IO) {
                        val fileRes = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/contents/$p?ref=$branchEncoded", cfg)
                        if (!fileRes.ok) return@async emptyList<String>()
                        val b64 = fileRes.json?.optString("content", "")?.replace("\n", "") ?: return@async emptyList<String>()
                        val decoded = try { String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8) } catch (_: Exception) { return@async emptyList<String>() }
                        val hits = mutableListOf<String>()
                        decoded.lines().forEachIndexed { idx, lineText ->
                            if (lineText.lowercase().contains(qLower)) {
                                hits.add("$p:${idx + 1}: ${lineText.trim()}")
                            }
                        }
                        hits
                    }
                }.awaitAll()
                for (hits in batchResults) {
                    for (h in hits) {
                        matches.add(h)
                        if (matches.size >= 25) break
                    }
                    if (matches.size >= 25) break
                }
            }
        }

        if (matches.isEmpty()) {
            GitHubApiResult(ok = true, body = "No code matches found for '$q' under '$prefix'.")
        } else {
            GitHubApiResult(ok = true, body = "Code matches for '$q' (${matches.size}):\n${matches.joinToString("\n")}")
        }
    }

    suspend fun readFile(path: String, startLine: Int = 1, endLine: Int = 150): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) return@withContext missingConfigError()
        val cleanPath = path.trim().replace("\\", "/").trimStart('/')
        val res = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/contents/$cleanPath?ref=${URLEncoder.encode(cfg.branch, "UTF-8")}", cfg)
        if (!res.ok) return@withContext res
        val b64 = res.json?.optString("content", "")?.replace("\n", "") ?: ""
        val decoded = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
        val lines = decoded.lines()
        val s = startLine.coerceAtLeast(1)
        val e = endLine.coerceIn(s, (s + 220).coerceAtMost(lines.size.coerceAtLeast(s)))
        val numbered = (s..e.coerceAtMost(lines.size)).joinToString("\n") { idx -> "$idx: ${lines[idx - 1]}" }
        val out = JSONObject().apply {
            put("path", cleanPath)
            put("sha", res.json?.optString("sha", ""))
            put("totalLines", lines.size)
            put("content", numbered)
        }
        GitHubApiResult(ok = true, body = "File $cleanPath (lines $s..${e.coerceAtMost(lines.size)} of ${lines.size}):\n$numbered", json = out)
    }

    suspend fun writeFile(path: String, newContent: String, commitMessage: String): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) return@withContext missingConfigError()
        val cleanPath = path.trim().replace("\\", "/").trimStart('/')
        LiveCaptionManager.onProgress(35, "Committing $cleanPath to GitHub...")

        val existing = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/contents/$cleanPath?ref=${URLEncoder.encode(cfg.branch, "UTF-8")}", cfg)
        val sha = if (existing.ok) existing.json?.optString("sha")?.takeIf { it.isNotBlank() } else null

        if (cleanPath.endsWith(".kt")) {
            validateKotlinCode(cleanPath, newContent)?.let { err ->
                return@withContext GitHubApiResult(ok = false, error = "Pre-commit code test FAILED (not pushed): $err")
            }
        }

        val encoded = Base64.encodeToString(newContent.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val payload = JSONObject().apply {
            put("message", commitMessage.ifBlank { "OPERA Cloud Self-Edit: update $cleanPath" })
            put("content", encoded)
            put("branch", cfg.branch)
            if (sha != null) put("sha", sha)
        }
        val putRes = apiRequest("PUT", "/repos/${cfg.owner}/${cfg.repo}/contents/$cleanPath", cfg, payload)
        if (putRes.ok) {
            val fullSha = putRes.json?.optJSONObject("commit")?.optString("sha") ?: ""
            if (fullSha.isNotBlank()) lastCommittedSha = fullSha
            val commitSha = fullSha.take(7)
            LiveCaptionManager.onProgress(60, "Committed ($commitSha). Cloud build triggered!")
            GitHubApiResult(ok = true, body = "Committed $cleanPath to ${cfg.owner}/${cfg.repo}@${cfg.branch} ($commitSha). GitHub Actions APK build triggered!", json = putRes.json)
        } else {
            putRes
        }
    }

    suspend fun editFile(
        path: String,
        target: String,
        replacement: String,
        commitMessage: String,
        replaceAll: Boolean = false
    ): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) return@withContext missingConfigError()
        val cleanPath = path.trim().replace("\\", "/").trimStart('/')
        val existing = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/contents/$cleanPath?ref=${URLEncoder.encode(cfg.branch, "UTF-8")}", cfg)
        if (!existing.ok) return@withContext existing
        val b64 = existing.json?.optString("content", "")?.replace("\n", "") ?: ""
        val decodedRaw = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
        val useCrlf = decodedRaw.contains("\r\n")
        val decoded = decodedRaw.replace("\r\n", "\n")
        val sha = existing.json?.optString("sha", "") ?: ""

        fun stripLinePrefixes(block: String): String {
            val rawLines = block.replace("\r\n", "\n").lines()
            val nonBlank = rawLines.filter { it.isNotBlank() }
            val linePrefixRegex = Regex("""^\d+:\s?""")
            return if (nonBlank.isNotEmpty() && nonBlank.all { linePrefixRegex.containsMatchIn(it) }) {
                rawLines.joinToString("\n") { it.replaceFirst(linePrefixRegex, "") }
            } else {
                block.replace("\r\n", "\n")
            }
        }

        val cleanTarget = stripLinePrefixes(target)
        val cleanReplacement = stripLinePrefixes(replacement)

        val count = decoded.split(cleanTarget).size - 1
        val updatedNorm = when {
            count == 1 -> decoded.replaceFirst(cleanTarget, cleanReplacement)
            count > 1 && replaceAll -> decoded.replace(cleanTarget, cleanReplacement)
            count > 1 -> return@withContext GitHubApiResult(ok = false, error = "Target matched $count times in $cleanPath; provide more surrounding lines.")
            else -> {
                // Fallback: trimmed line-by-line match (tolerates minor indentation differences from LLM)
                val fileLines = decoded.lines()
                val targetLines = cleanTarget.lines().let { tl ->
                    var s = 0
                    var e = tl.size
                    while (s < e && tl[s].isBlank()) s++
                    while (e > s && tl[e - 1].isBlank()) e--
                    tl.subList(s, e)
                }
                if (targetLines.isEmpty()) {
                    return@withContext GitHubApiResult(ok = false, error = "Target block is empty.")
                }
                val matchStarts = mutableListOf<Int>()
                for (i in 0..(fileLines.size - targetLines.size)) {
                    var allMatch = true
                    for (j in targetLines.indices) {
                        if (fileLines[i + j].trim() != targetLines[j].trim()) {
                            allMatch = false
                            break
                        }
                    }
                    if (allMatch) matchStarts.add(i)
                }
                if (matchStarts.isEmpty()) {
                    return@withContext GitHubApiResult(ok = false, error = "Target block not found in $cleanPath. Read the exact lines first.")
                }
                if (matchStarts.size > 1 && !replaceAll) {
                    return@withContext GitHubApiResult(ok = false, error = "Target matched ${matchStarts.size} times in $cleanPath; provide more surrounding lines.")
                }
                val repLines = cleanReplacement.lines()
                val mutable = fileLines.toMutableList()
                val targetsToApply = if (replaceAll) matchStarts.reversed() else listOf(matchStarts.first())
                for (startIdx in targetsToApply) {
                    repeat(targetLines.size) { mutable.removeAt(startIdx) }
                    mutable.addAll(startIdx, repLines)
                }
                mutable.joinToString("\n")
            }
        }
        val updated = if (useCrlf) updatedNorm.replace("\n", "\r\n") else updatedNorm
        if (cleanPath.endsWith(".kt")) {
            validateKotlinCode(cleanPath, updatedNorm)?.let { err ->
                return@withContext GitHubApiResult(ok = false, error = "Pre-commit code test FAILED (not pushed): $err")
            }
        }
        val encoded = Base64.encodeToString(updated.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val payload = JSONObject().apply {
            put("message", commitMessage.ifBlank { "OPERA Cloud Self-Edit: patch $cleanPath" })
            put("content", encoded)
            put("branch", cfg.branch)
            put("sha", sha)
        }
        LiveCaptionManager.onProgress(45, "Pushing edit to GitHub...")
        val putRes = apiRequest("PUT", "/repos/${cfg.owner}/${cfg.repo}/contents/$cleanPath", cfg, payload)
        if (putRes.ok) {
            val fullSha = putRes.json?.optJSONObject("commit")?.optString("sha") ?: ""
            if (fullSha.isNotBlank()) lastCommittedSha = fullSha
            val commitSha = fullSha.take(7)
            LiveCaptionManager.onProgress(65, "Committed ($commitSha). Cloud build started!")
            GitHubApiResult(ok = true, body = "Edited & committed $cleanPath ($commitSha). GitHub Actions APK build is starting!", json = putRes.json)
        } else putRes
    }

    suspend fun checkBuildStatus(waitForFinish: Boolean = false): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) return@withContext missingConfigError()

        val maxPolls = if (waitForFinish) 36 else 1 // up to ~6 min if waiting
        for (attempt in 0 until maxPolls) {
            val runsRes = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/actions/runs?per_page=1", cfg)
            if (!runsRes.ok) return@withContext runsRes
            val runs = runsRes.json?.optJSONArray("workflow_runs")
            if (runs == null || runs.length() == 0) {
                return@withContext GitHubApiResult(ok = false, error = "No GitHub Actions runs found yet for ${cfg.owner}/${cfg.repo}.")
            }
            val latest = runs.getJSONObject(0)
            val runId = latest.optLong("id")
            val headSha = latest.optString("head_sha")
            val status = latest.optString("status")
            val conclusion = latest.optString("conclusion")
            val htmlUrl = latest.optString("html_url")

            // If we just committed a change, wait briefly for GitHub Actions to spin up the run for our new SHA
            if (waitForFinish && lastCommittedSha.isNotBlank() && headSha != lastCommittedSha && attempt < 4) {
                LiveCaptionManager.onProgress(32, "Waiting for GitHub Actions to start...")
                delay(5_000L)
                continue
            }

            if (status == "completed") {
                if (conclusion == "success") {
                    LiveCaptionManager.onProgress(90, "Cloud APK build succeeded!")
                    return@withContext GitHubApiResult(
                        ok = true,
                        body = "GitHub Cloud Build #$runId SUCCEEDED! Ready to install via `cloud_download_and_install_apk`. ($htmlUrl)",
                        json = latest
                    )
                } else {
                    val errLog = fetchFailureLogSnippet(cfg, runId)
                    return@withContext GitHubApiResult(
                        ok = false,
                        error = "GitHub Cloud Build #$runId FAILED ($conclusion).\n$errLog",
                        json = latest
                    )
                }
            }

            if (!waitForFinish) {
                return@withContext GitHubApiResult(
                    ok = true,
                    body = "GitHub Cloud Build #$runId is currently '$status'. ($htmlUrl)",
                    json = latest
                )
            }

            val pct = (30 + (attempt * 2)).coerceAtMost(85)
            LiveCaptionManager.onProgress(pct, "Cloud building APK ($status, ${attempt * 10}s)...")
            delay(10_000L)
        }
        GitHubApiResult(ok = false, error = "Timed out waiting for GitHub Actions build. Check `cloud_build_status` again shortly.")
    }

    suspend fun downloadAndLaunchInstaller(waitIfRunning: Boolean = true): GitHubApiResult = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        if (!cfg.isReady) return@withContext missingConfigError()

        if (waitIfRunning) {
            val buildCheck = checkBuildStatus(waitForFinish = true)
            if (!buildCheck.ok) return@withContext buildCheck
        }

        LiveCaptionManager.onProgress(88, "Fetching latest Cloud APK...")
        val relRes = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/releases/tags/opera-latest", cfg)
        if (!relRes.ok) {
            return@withContext GitHubApiResult(
                ok = false,
                error = "Could not find 'opera-latest' release APK (${relRes.error}). Ensure `.github/workflows/opera-self-build.yml` ran successfully."
            )
        }
        val assets = relRes.json?.optJSONArray("assets") ?: JSONArray()
        var assetApiUrl: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            if (a.optString("name").endsWith(".apk")) {
                assetApiUrl = a.optString("url")
                break
            }
        }
        if (assetApiUrl.isNullOrBlank()) {
            return@withContext GitHubApiResult(ok = false, error = "No .apk asset found in release 'opera-latest'.")
        }

        val apkFile = File(context.cacheDir, "opera_cloud_update.apk")
        try {
            var currentUrl = assetApiUrl
            var useAuth = true
            var conn: HttpURLConnection? = null
            for (hop in 0..4) {
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 90_000
                    instanceFollowRedirects = false
                    if (useAuth) {
                        setRequestProperty("Authorization", "Bearer ${cfg.token}")
                        setRequestProperty("Accept", "application/octet-stream")
                    }
                    setRequestProperty("User-Agent", "OPERA-Android-SelfDev")
                }
                val code = c.responseCode
                if (code in 301..308) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) {
                        return@withContext GitHubApiResult(ok = false, error = "APK redirect missing Location header (HTTP $code)")
                    }
                    currentUrl = loc
                    useAuth = false // Never forward GitHub Bearer token to S3 / objects.githubusercontent.com
                    continue
                }
                conn = c
                break
            }
            val finalConn = conn ?: return@withContext GitHubApiResult(ok = false, error = "Too many redirects downloading APK.")
            val code = finalConn.responseCode
            if (code !in 200..299) {
                finalConn.disconnect()
                return@withContext GitHubApiResult(ok = false, error = "Failed to download APK asset (HTTP $code)")
            }
            finalConn.inputStream.use { input ->
                apkFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            finalConn.disconnect()
            if (apkFile.length() < 1_000_000L) {
                return@withContext GitHubApiResult(ok = false, error = "Downloaded APK is incomplete (${apkFile.length()} bytes). Please retry.")
            }
        } catch (e: Exception) {
            return@withContext GitHubApiResult(ok = false, error = "APK download error: ${e.message}")
        }

        LiveCaptionManager.onProgress(100, "Launching Android APK Installer...")
        val apkUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)

        GitHubApiResult(
            ok = true,
            body = "Cloud APK downloaded (${apkFile.length() / (1024 * 1024)} MB) and Android 1-Tap Installer opened! Tap 'Update' to apply your new self-built app."
        )
    }

    private fun fetchFailureLogSnippet(cfg: GitHubCloudConfig, runId: Long): String {
        return try {
            val jobsRes = apiRequest("GET", "/repos/${cfg.owner}/${cfg.repo}/actions/runs/$runId/jobs", cfg)
            val jobs = jobsRes.json?.optJSONArray("jobs") ?: return "Check build logs on GitHub."
            val failedJob = (0 until jobs.length()).map { jobs.getJSONObject(it) }
                .firstOrNull { it.optString("conclusion") == "failure" } ?: jobs.optJSONObject(0)
            val jobId = failedJob?.optLong("id") ?: return "Check build logs on GitHub."
            val logUrl = "https://api.github.com/repos/${cfg.owner}/${cfg.repo}/actions/jobs/$jobId/logs"
            val conn = (URL(logUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 20000
                instanceFollowRedirects = true
                setRequestProperty("Authorization", "Bearer ${cfg.token}")
                setRequestProperty("User-Agent", "OPERA-Android-SelfDev")
            }
            val rawLog = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val errLines = rawLog.lines().filter {
                it.contains("e: file://") || it.contains("FAILURE:") || it.contains("error:")
            }
            (if (errLines.isNotEmpty()) errLines.takeLast(15) else rawLog.lines().takeLast(20)).joinToString("\n")
        } catch (_: Exception) {
            "Could not fetch job logs automatically."
        }
    }

    private fun apiRequest(
        method: String,
        pathAndQuery: String,
        cfg: GitHubCloudConfig,
        body: JSONObject? = null
    ): GitHubApiResult {
        return try {
            val conn = (URL("https://api.github.com$pathAndQuery").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 8000
                readTimeout = 20000
                setRequestProperty("Authorization", "Bearer ${cfg.token}")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "OPERA-Android-SelfDev")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = try { JSONObject(raw) } catch (_: Exception) { null }
            val ok = code in 200..299
            android.util.Log.i("GitHubCloudDev", "$method $pathAndQuery -> HTTP $code")
            val errMsg = if (ok) null else {
                val baseMsg = json?.optString("message")?.ifBlank { "HTTP $code" } ?: "HTTP $code"
                if (code == 404) {
                    "$baseMsg (HTTP 404 on ${cfg.owner}/${cfg.repo}@${cfg.branch}). Verify Owner, Repo, Branch in Settings and make sure your PAT has Contents + Actions Read/Write access to this repo."
                } else {
                    baseMsg
                }
            }
            GitHubApiResult(
                ok = ok,
                body = raw,
                json = json,
                error = errMsg
            )
        } catch (e: Exception) {
            GitHubApiResult(ok = false, error = "GitHub API error: ${e.message}")
        }
    }

    /**
     * Fast pre-commit Kotlin/Compose static validator (runs locally before pushing to GitHub).
     * Catches unbalanced brackets/braces, duplicate imports, and common missing imports in ~5ms.
     */
    private fun validateKotlinCode(path: String, code: String): String? {
        val lines = code.lines()
        val seenImports = mutableSetOf<String>()
        var parenDepth = 0
        var braceDepth = 0
        var bracketDepth = 0
        var inBlockComment = false

        for ((idx, rawLine) in lines.withIndex()) {
            val lineNum = idx + 1
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("import ")) {
                if (!seenImports.add(trimmed)) {
                    return "$path:$lineNum Duplicate import '$trimmed'."
                }
            }

            var i = 0
            var inString = false
            var inChar = false
            var escaped = false
            while (i < rawLine.length) {
                val c = rawLine[i]
                val next = if (i + 1 < rawLine.length) rawLine[i + 1] else '\u0000'
                if (inBlockComment) {
                    if (c == '*' && next == '/') {
                        inBlockComment = false
                        i += 2
                        continue
                    }
                    i++
                    continue
                }
                if (!inString && !inChar) {
                    if (c == '/' && next == '/') break
                    if (c == '/' && next == '*') {
                        inBlockComment = true
                        i += 2
                        continue
                    }
                    if (c == '"') {
                        inString = true
                        i++
                        continue
                    }
                    if (c == '\'') {
                        inChar = true
                        i++
                        continue
                    }
                    when (c) {
                        '(' -> parenDepth++
                        ')' -> parenDepth--
                        '{' -> braceDepth++
                        '}' -> braceDepth--
                        '[' -> bracketDepth++
                        ']' -> bracketDepth--
                    }
                    if (parenDepth < 0) return "$path:$lineNum Extra closing ')'."
                    if (braceDepth < 0) return "$path:$lineNum Extra closing '}'."
                    if (bracketDepth < 0) return "$path:$lineNum Extra closing ']'."
                } else {
                    if (escaped) {
                        escaped = false
                    } else if (c == '\\') {
                        escaped = true
                    } else if (inString && c == '"') {
                        inString = false
                    } else if (inChar && c == '\'') {
                        inChar = false
                    }
                }
                i++
            }
        }
        if (parenDepth != 0) return "$path: Unbalanced parentheses '(' vs ')' (diff=$parenDepth)."
        if (braceDepth != 0) return "$path: Unbalanced braces '{' vs '}' (diff=$braceDepth)."
        if (bracketDepth != 0) return "$path: Unbalanced brackets '[' vs ']' (diff=$bracketDepth)."

        if (code.contains("HorizontalDivider(") && !code.contains("import androidx.compose.material3.HorizontalDivider")) {
            return "$path: HorizontalDivider used without import (use Box divider or import androidx.compose.material3.HorizontalDivider)."
        }
        if (code.contains("MaterialTheme.") && !code.contains("import androidx.compose.material3.MaterialTheme")) {
            return "$path: MaterialTheme used without import androidx.compose.material3.MaterialTheme."
        }
        if (code.contains("BitmapFactory.") && !code.contains("import android.graphics.BitmapFactory")) {
            return "$path: BitmapFactory used without import android.graphics.BitmapFactory."
        }
        if (code.contains("Toast.") && !code.contains("import android.widget.Toast")) {
            return "$path: Toast used without import android.widget.Toast."
        }
        return null
    }

    private fun missingConfigError() = GitHubApiResult(
        ok = false,
        error = "GitHub Cloud Dev is not configured yet. Call configure_github_cloud(owner, repo, token, branch) or set it in Settings."
    )

    companion object {
        private const val PREFS_NAME = "jarvis_github_cloud_prefs"
        private const val KEY_OWNER = "gh_owner"
        private const val KEY_REPO = "gh_repo"
        private const val KEY_BRANCH = "gh_branch"
        private const val KEY_TOKEN = "gh_token"

        @Volatile
        private var instance: GitHubCloudDevClient? = null

        fun getInstance(context: Context): GitHubCloudDevClient {
            return instance ?: synchronized(this) {
                instance ?: GitHubCloudDevClient(context.applicationContext).also { instance = it }
            }
        }
    }
}
