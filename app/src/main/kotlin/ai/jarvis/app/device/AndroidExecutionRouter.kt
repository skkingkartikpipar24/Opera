package ai.jarvis.app.device

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import ai.jarvis.app.privileged.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class ExecutionLayerResult(
    val ok: Boolean,
    val layerUsed: String,
    val summary: String,
    val error: String? = null
)

/**
 * 6-Layer Android Execution Router:
 * 1. Android Intents (launch, share, system actions)
 * 2. App APIs / Deep Links (vnd.youtube:, wa.me, spotify:, geo:, tel:, mailto:, https:)
 * 3. Content Providers (Contacts, CallLog, SMS, MediaStore)
 * 4. Shizuku (authorized privileged operations when Shizuku is active)
 * 5. Authorized ADB / Local Shell (settings, am, pm, cmd, dumpsys)
 * 6. Accessibility Service (fallback UI automation when layers 1-5 cannot execute)
 */
class AndroidExecutionRouter(private val context: Context) {

    private val shizukuManager = ShizukuManager(context)

    fun openDeepLink(uriString: String, fallbackPackage: String? = null): ExecutionLayerResult {
        val cleanUri = uriString.trim()
        if (cleanUri.isBlank()) {
            return ExecutionLayerResult(false, "App APIs / Deep Links", "", "Missing URI / deep link.")
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (!fallbackPackage.isNullOrBlank()) {
                    setPackage(fallbackPackage.trim())
                }
            }
            context.startActivity(intent)
            ExecutionLayerResult(true, "App APIs / Deep Links", "Executed deep link: $cleanUri")
        } catch (e: Exception) {
            if (!fallbackPackage.isNullOrBlank()) {
                try {
                    val generic = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUri)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(generic)
                    return ExecutionLayerResult(true, "Android Intents", "Opened URI via chooser/default handler: $cleanUri")
                } catch (_: Exception) {}
            }
            ExecutionLayerResult(false, "App APIs / Deep Links", "", "No app handled deep link '$cleanUri': ${e.message}")
        }
    }

    fun shareContentIntent(text: String, title: String = "Share", targetPackage: String? = null): ExecutionLayerResult {
        if (text.isBlank()) {
            return ExecutionLayerResult(false, "Android Intents", "", "Missing text to share.")
        }
        return try {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                if (!targetPackage.isNullOrBlank()) {
                    setPackage(targetPackage.trim())
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = if (targetPackage.isNullOrBlank()) {
                Intent.createChooser(share, title).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            } else share
            context.startActivity(chooser)
            ExecutionLayerResult(true, "Android Intents", "Opened share intent for: ${text.take(60)}")
        } catch (e: Exception) {
            ExecutionLayerResult(false, "Android Intents", "", "Share intent failed: ${e.message}")
        }
    }

    suspend fun queryContentProvider(domain: String, search: String = "", limit: Int = 10): ExecutionLayerResult = withContext(Dispatchers.IO) {
        val d = domain.trim().lowercase()
        val maxItems = limit.coerceIn(1, 25)
        val q = search.trim().lowercase()

        when {
            d.contains("contact") -> {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    return@withContext ExecutionLayerResult(false, "Content Providers", "", "READ_CONTACTS permission is required to query Contacts.")
                }
                val rows = mutableListOf<String>()
                val cursor = context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )
                cursor?.use { c ->
                    val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (c.moveToNext() && rows.size < maxItems) {
                        val name = if (nameIdx >= 0) c.getString(nameIdx) ?: "" else ""
                        val num = if (numIdx >= 0) c.getString(numIdx) ?: "" else ""
                        if (q.isBlank() || name.lowercase().contains(q) || num.contains(q)) {
                            rows.add("$name: $num")
                        }
                    }
                }
                ExecutionLayerResult(true, "Content Providers (Contacts)", if (rows.isEmpty()) "No matching contacts found." else rows.joinToString("\n"))
            }

            d.contains("call") -> {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
                    return@withContext ExecutionLayerResult(false, "Content Providers", "", "READ_CALL_LOG permission is required.")
                }
                val rows = mutableListOf<String>()
                val cursor = context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE),
                    null, null, "${CallLog.Calls.DATE} DESC"
                )
                cursor?.use { c ->
                    val nIdx = c.getColumnIndex(CallLog.Calls.CACHED_NAME)
                    val numIdx = c.getColumnIndex(CallLog.Calls.NUMBER)
                    while (c.moveToNext() && rows.size < maxItems) {
                        val name = (if (nIdx >= 0) c.getString(nIdx) else null) ?: "Unknown"
                        val num = (if (numIdx >= 0) c.getString(numIdx) else null) ?: ""
                        if (q.isBlank() || name.lowercase().contains(q) || num.contains(q)) {
                            rows.add("$name ($num)")
                        }
                    }
                }
                ExecutionLayerResult(true, "Content Providers (CallLog)", if (rows.isEmpty()) "No call logs found." else rows.joinToString("\n"))
            }

            d.contains("sms") || d.contains("message") -> {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
                    return@withContext ExecutionLayerResult(false, "Content Providers", "", "READ_SMS permission is required.")
                }
                val rows = mutableListOf<String>()
                val cursor = context.contentResolver.query(
                    Uri.parse("content://sms/inbox"),
                    arrayOf("address", "body"),
                    null, null, "date DESC"
                )
                cursor?.use { c ->
                    val addrIdx = c.getColumnIndex("address")
                    val bodyIdx = c.getColumnIndex("body")
                    while (c.moveToNext() && rows.size < maxItems) {
                        val addr = if (addrIdx >= 0) c.getString(addrIdx) ?: "" else ""
                        val body = if (bodyIdx >= 0) c.getString(bodyIdx) ?: "" else ""
                        if (q.isBlank() || addr.lowercase().contains(q) || body.lowercase().contains(q)) {
                            rows.add("$addr: ${body.take(100)}")
                        }
                    }
                }
                ExecutionLayerResult(true, "Content Providers (SMS)", if (rows.isEmpty()) "No matching SMS messages found." else rows.joinToString("\n"))
            }

            else -> {
                val uri = when {
                    d.contains("audio") || d.contains("music") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    d.contains("video") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val rows = mutableListOf<String>()
                val cursor = context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC"
                )
                cursor?.use { c ->
                    val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    while (c.moveToNext() && rows.size < maxItems) {
                        val name = if (nameIdx >= 0) c.getString(nameIdx) ?: "" else ""
                        if (q.isBlank() || name.lowercase().contains(q)) {
                            rows.add(name)
                        }
                    }
                }
                ExecutionLayerResult(true, "Content Providers (MediaStore)", if (rows.isEmpty()) "No media items found (check storage permission)." else rows.joinToString("\n"))
            }
        }
    }

    suspend fun executePrivilegedShell(command: String): ExecutionLayerResult = withContext(Dispatchers.IO) {
        val cmd = command.trim()
        if (cmd.isBlank()) {
            return@withContext ExecutionLayerResult(false, "Shizuku / ADB Shell", "", "Empty shell command.")
        }
        val shizukuStatus = shizukuManager.checkStatus()
        val layerName = if (shizukuStatus.isServiceRunning && shizukuStatus.isPermissionGranted) {
            "Shizuku Privileged Shell"
        } else {
            "ADB / Local Shell"
        }

        return@withContext try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd))
            val stdout = BufferedReader(InputStreamReader(process.inputStream)).readText().trim()
            val stderr = BufferedReader(InputStreamReader(process.errorStream)).readText().trim()
            val exitCode = process.waitFor()
            if (exitCode == 0) {
                ExecutionLayerResult(true, layerName, stdout.ifBlank { "Command executed cleanly (exit 0)." })
            } else {
                val note = if (!shizukuStatus.isServiceRunning) " (Note: ${shizukuStatus.statusMessage})" else ""
                ExecutionLayerResult(false, layerName, stdout, "Exit $exitCode: ${stderr.ifBlank { "Permission denied or unsupported" }}$note")
            }
        } catch (e: Exception) {
            ExecutionLayerResult(false, layerName, "", "Shell execution failed: ${e.message}")
        }
    }
}
