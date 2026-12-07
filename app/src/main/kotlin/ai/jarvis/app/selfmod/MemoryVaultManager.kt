package ai.jarvis.app.selfmod

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class MemoryEntry(
    val id: String,
    val title: String,
    val content: String,
    val addedBy: String, // "USER" or "AI"
    val createdAtMillis: Long,
    val mediaFilePath: String? = null,
    val mediaFileName: String? = null,
    val mediaMimeType: String? = null
)

/**
 * Persistent Memory Bar Vault shared across ALL chats and app restarts.
 * Both User and AI can add text notes + any media file (image/audio/video/doc/file),
 * view all saved memories in Memory Bar, and delete items anytime.
 */
class MemoryVaultManager private constructor(private val context: Context) {

    private val systemDir: File by lazy {
        File(context.filesDir, "opera_system").apply { if (!exists()) mkdirs() }
    }
    private val mediaDir: File by lazy {
        File(systemDir, "memory_media").apply { if (!exists()) mkdirs() }
    }
    private val vaultFile: File by lazy {
        File(systemDir, "memory_vault.json")
    }

    private val _memories = MutableStateFlow<List<MemoryEntry>>(emptyList())
    val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    init {
        reloadFromDisk()
    }

    @Synchronized
    fun reloadFromDisk(): List<MemoryEntry> {
        val list = if (!vaultFile.exists()) {
            emptyList()
        } else {
            try {
                val arr = JSONArray(vaultFile.readText())
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(
                            MemoryEntry(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                title = obj.optString("title", "Memory"),
                                content = obj.optString("content", ""),
                                addedBy = obj.optString("added_by", "USER"),
                                createdAtMillis = obj.optLong("created_at", 0L),
                                mediaFilePath = obj.optString("media_path", "").takeIf { it.isNotBlank() },
                                mediaFileName = obj.optString("media_name", "").takeIf { it.isNotBlank() },
                                mediaMimeType = obj.optString("media_mime", "").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }.sortedByDescending { it.createdAtMillis }
            } catch (_: Exception) {
                emptyList()
            }
        }
        _memories.value = list
        return list
    }

    @Synchronized
    private fun persist(list: List<MemoryEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("content", item.content)
                    put("added_by", item.addedBy)
                    put("created_at", item.createdAtMillis)
                    put("media_path", item.mediaFilePath ?: "")
                    put("media_name", item.mediaFileName ?: "")
                    put("media_mime", item.mediaMimeType ?: "")
                }
            )
        }
        vaultFile.writeText(arr.toString(2))
        _memories.value = list
    }

    @Synchronized
    fun addMemory(
        title: String,
        content: String,
        addedBy: String = "USER",
        attachedUri: Uri? = null
    ): MemoryEntry {
        val id = UUID.randomUUID().toString().take(8)
        var savedPath: String? = null
        var savedName: String? = null
        var savedMime: String? = null

        if (attachedUri != null) {
            try {
                savedMime = context.contentResolver.getType(attachedUri) ?: "application/octet-stream"
                savedName = resolveDisplayName(attachedUri) ?: "file_$id"
                val safeName = "${id}_${savedName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                val dest = File(mediaDir, safeName)
                context.contentResolver.openInputStream(attachedUri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                if (dest.exists() && dest.length() > 0L) {
                    savedPath = dest.absolutePath
                }
            } catch (_: Exception) {}
        }

        val entry = MemoryEntry(
            id = id,
            title = title.trim().ifBlank { savedName ?: "Saved Note" },
            content = content.trim(),
            addedBy = if (addedBy.equals("AI", ignoreCase = true)) "AI" else "USER",
            createdAtMillis = System.currentTimeMillis(),
            mediaFilePath = savedPath,
            mediaFileName = savedName,
            mediaMimeType = savedMime
        )
        val updated = listOf(entry) + _memories.value
        persist(updated)
        return entry
    }

    @Synchronized
    fun deleteMemory(idOrTitle: String): Boolean {
        val q = idOrTitle.trim()
        val current = _memories.value
        val target = current.firstOrNull { it.id.equals(q, ignoreCase = true) }
            ?: current.firstOrNull { it.title.equals(q, ignoreCase = true) }
            ?: current.firstOrNull { it.title.contains(q, ignoreCase = true) }
            ?: return false

        target.mediaFilePath?.let { path ->
            try { File(path).delete() } catch (_: Exception) {}
        }
        persist(current.filterNot { it.id == target.id })
        return true
    }

    fun formatMemoriesForPrompt(): String {
        val list = _memories.value
        if (list.isEmpty()) return ""
        return buildString {
            appendLine("PERSISTENT MEMORY BAR (USER & AI SAVED MEMORIES ACROSS ALL CHATS):")
            list.take(25).forEach { m ->
                val mediaTag = if (!m.mediaFileName.isNullOrBlank()) {
                    " [Attached ${m.mediaMimeType ?: "file"}: ${m.mediaFileName} @ ${m.mediaFilePath}]"
                } else ""
                appendLine("- [${m.addedBy}] ${m.title}: ${m.content}$mediaTag")
            }
        }.trim()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    companion object {
        @Volatile private var instance: MemoryVaultManager? = null

        fun getInstance(context: Context): MemoryVaultManager {
            return instance ?: synchronized(this) {
                instance ?: MemoryVaultManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
