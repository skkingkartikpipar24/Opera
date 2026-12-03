package ai.jarvis.app.selfmod

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class DevBridgeResponse(
    val ok: Boolean,
    val json: JSONObject,
    val error: String? = null
)

/**
 * Connects OPERA to her PC-side Full-Repo Software Developer Bridge (`tools/opera_dev_bridge.py`).
 * Supports `http://127.0.0.1:8765` (via `adb reverse tcp:8765 tcp:8765`) or any configured PC LAN URL.
 */
class DevBridgeClient private constructor(private val context: Context) {

    private val configFile = File(
        File(context.applicationContext.filesDir, "opera_system").apply { mkdirs() },
        "dev_bridge.json"
    )

    fun getBridgeUrl(): String {
        return try {
            if (configFile.exists()) {
                val obj = JSONObject(configFile.readText())
                obj.optString("url", DEFAULT_URL).trim().trimEnd('/').ifBlank { DEFAULT_URL }
            } else {
                DEFAULT_URL
            }
        } catch (_: Exception) {
            DEFAULT_URL
        }
    }

    fun setBridgeUrl(url: String): String {
        val clean = url.trim().trimEnd('/').let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
        }
        val obj = JSONObject().put("url", clean)
        configFile.writeText(obj.toString(2))
        return clean
    }

    suspend fun getStatus(): DevBridgeResponse = request("GET", "/status", null, timeoutMs = 4000)

    suspend fun listSourceFiles(subdir: String = "app/src/main", ext: String = "", query: String = ""): DevBridgeResponse {
        val body = JSONObject().apply {
            put("subdir", subdir)
            put("ext", ext)
            put("query", query)
        }
        return request("POST", "/list", body, timeoutMs = 8000)
    }

    suspend fun searchSourceCode(query: String, subdir: String = "app/src/main"): DevBridgeResponse {
        val body = JSONObject().apply {
            put("query", query)
            put("subdir", subdir)
        }
        return request("POST", "/search", body, timeoutMs = 10000)
    }

    suspend fun readSourceFile(path: String, startLine: Int = 1, endLine: Int = 150): DevBridgeResponse {
        val body = JSONObject().apply {
            put("path", path)
            put("startLine", startLine)
            put("endLine", endLine)
        }
        return request("POST", "/read", body, timeoutMs = 8000)
    }

    suspend fun writeSourceFile(path: String, content: String): DevBridgeResponse {
        val body = JSONObject().apply {
            put("path", path)
            put("content", content)
        }
        return request("POST", "/write", body, timeoutMs = 10000)
    }

    suspend fun editSourceFile(path: String, target: String, replacement: String, replaceAll: Boolean = false): DevBridgeResponse {
        val body = JSONObject().apply {
            put("path", path)
            put("target", target)
            put("replacement", replacement)
            put("replaceAll", replaceAll)
        }
        return request("POST", "/edit", body, timeoutMs = 10000)
    }

    suspend fun rollbackSourceFile(path: String): DevBridgeResponse {
        val body = JSONObject().apply {
            put("path", path)
        }
        return request("POST", "/rollback", body, timeoutMs = 8000)
    }

    suspend fun buildAndDeploy(install: Boolean = true): DevBridgeResponse {
        val body = JSONObject().apply {
            put("install", install)
        }
        return request("POST", "/build", body, timeoutMs = 240_000)
    }

    private suspend fun request(
        method: String,
        endpoint: String,
        body: JSONObject?,
        timeoutMs: Int
    ): DevBridgeResponse = withContext(Dispatchers.IO) {
        val baseUrl = getBridgeUrl()
        try {
            val conn = (URL("$baseUrl$endpoint").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 4000
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = try {
                JSONObject(raw)
            } catch (_: Exception) {
                JSONObject().put("raw", raw)
            }
            val ok = (code in 200..299) && parsed.optBoolean("ok", true)
            DevBridgeResponse(
                ok = ok,
                json = parsed,
                error = if (ok) null else parsed.optString("error").ifBlank { parsed.optString("errors").ifBlank { "HTTP $code" } }
            )
        } catch (e: Exception) {
            DevBridgeResponse(
                ok = false,
                json = JSONObject(),
                error = "PC Dev Bridge unreachable at $baseUrl (${e.message}). Start `python tools/opera_dev_bridge.py` on PC (with `adb reverse tcp:8765 tcp:8765` or PC LAN URL via configure_dev_bridge)."
            )
        }
    }

    companion object {
        const val DEFAULT_URL = "http://127.0.0.1:8765"

        @Volatile
        private var instance: DevBridgeClient? = null

        fun getInstance(context: Context): DevBridgeClient {
            return instance ?: synchronized(this) {
                instance ?: DevBridgeClient(context.applicationContext).also { instance = it }
            }
        }
    }
}
