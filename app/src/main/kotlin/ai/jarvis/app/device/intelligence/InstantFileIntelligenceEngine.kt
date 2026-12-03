package ai.jarvis.app.device.intelligence

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MediaItem(
    val id: Long,
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val dateModifiedMs: Long,
    val mimeType: String,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
) {
    val formattedDate: String
        get() = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(dateModifiedMs))

    val formattedSize: String
        get() {
            val mb = sizeBytes.toDouble() / (1024 * 1024)
            return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
            else String.format(Locale.US, "%.1f KB", sizeBytes.toDouble() / 1024)
        }
}

data class MediaOverviewSummary(
    val totalPhotos: Int,
    val totalVideos: Int,
    val totalAudios: Int,
    val totalDocuments: Int,
    val recentPhotos: List<MediaItem>,
    val recentVideos: List<MediaItem>,
    val recentDocuments: List<MediaItem>
)

/**
 * InstantFileIntelligenceEngine: Scans, indexes, and inspects all device media and files
 * (Photos, Videos, MP3s, PDFs, Docs) within milliseconds using native ContentResolvers.
 */
class InstantFileIntelligenceEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "InstantFileIntel"

        @Volatile
        private var instance: InstantFileIntelligenceEngine? = null

        fun getInstance(context: Context): InstantFileIntelligenceEngine {
            return instance ?: synchronized(this) {
                instance ?: InstantFileIntelligenceEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    suspend fun getMediaOverview(): MediaOverviewSummary = withContext(Dispatchers.IO) {
        val photos = fetchPhotos(limit = 15)
        val videos = fetchVideos(limit = 10)
        val audios = fetchAudioCount()
        val docs = fetchDocuments(limit = 10)

        val totalPhotosCount = fetchCount(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        val totalVideosCount = fetchCount(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        val totalDocsCount = docs.size

        MediaOverviewSummary(
            totalPhotos = totalPhotosCount,
            totalVideos = totalVideosCount,
            totalAudios = audios,
            totalDocuments = totalDocsCount,
            recentPhotos = photos,
            recentVideos = videos,
            recentDocuments = docs
        )
    }

    suspend fun fetchPhotos(limit: Int = 20): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC LIMIT $limit"

        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    items.add(
                        MediaItem(
                            id = cursor.getLong(idCol),
                            name = cursor.getString(nameCol) ?: "Photo",
                            path = cursor.getString(dataCol) ?: "",
                            sizeBytes = cursor.getLong(sizeCol),
                            dateModifiedMs = cursor.getLong(dateCol) * 1000L,
                            mimeType = cursor.getString(mimeCol) ?: "image/jpeg",
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying photos: ${e.message}")
        }
        items
    }

    suspend fun fetchVideos(limit: Int = 15): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DURATION
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC LIMIT $limit"

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext()) {
                    items.add(
                        MediaItem(
                            id = cursor.getLong(idCol),
                            name = cursor.getString(nameCol) ?: "Video",
                            path = cursor.getString(dataCol) ?: "",
                            sizeBytes = cursor.getLong(sizeCol),
                            dateModifiedMs = cursor.getLong(dateCol) * 1000L,
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            durationMs = cursor.getLong(durationCol)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying videos: ${e.message}")
        }
        items
    }

    suspend fun fetchDocuments(limit: Int = 20): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val docDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)

        val targetDirs = listOf(downloadDir, docDir)
        for (dir in targetDirs) {
            if (dir != null && dir.exists() && dir.isDirectory) {
                dir.listFiles()?.filter { file ->
                    file.isFile && (file.extension.equals("pdf", ignoreCase = true) ||
                            file.extension.equals("txt", ignoreCase = true) ||
                            file.extension.equals("docx", ignoreCase = true) ||
                            file.extension.equals("mp3", ignoreCase = true) ||
                            file.extension.equals("apk", ignoreCase = true))
                }?.sortedByDescending { it.lastModified() }?.take(limit)?.forEach { file ->
                    items.add(
                        MediaItem(
                            id = file.hashCode().toLong(),
                            name = file.name,
                            path = file.absolutePath,
                            sizeBytes = file.length(),
                            dateModifiedMs = file.lastModified(),
                            mimeType = when (file.extension.lowercase()) {
                                "pdf" -> "application/pdf"
                                "mp3" -> "audio/mpeg"
                                "txt" -> "text/plain"
                                else -> "application/octet-stream"
                            }
                        )
                    )
                }
            }
        }
        items.distinctBy { it.path }.sortedByDescending { it.dateModifiedMs }.take(limit)
    }

    suspend fun inspectFileContent(fileNameOrPath: String): String = withContext(Dispatchers.IO) {
        val file = if (File(fileNameOrPath).isAbsolute) {
            File(fileNameOrPath)
        } else {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            File(downloadDir, fileNameOrPath)
        }

        if (!file.exists()) {
            return@withContext "File '$fileNameOrPath' nahi mili."
        }

        val sizeMb = file.length().toDouble() / (1024 * 1024)
        val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(file.lastModified()))

        if (file.extension.equals("txt", ignoreCase = true) || file.extension.equals("json", ignoreCase = true) || file.extension.equals("csv", ignoreCase = true)) {
            val preview = file.bufferedReader().useLines { lines -> lines.take(50).joinToString("\n") }
            return@withContext "📄 **${file.name}** (${String.format(Locale.US, "%.2f MB", sizeMb)}, $dateStr)\n\nContent:\n$preview"
        }

        return@withContext "📁 **${file.name}**\n- Type: ${file.extension.uppercase()}\n- Size: ${String.format(Locale.US, "%.2f MB", sizeMb)}\n- Path: ${file.absolutePath}\n- Last Modified: $dateStr\n(Complete binary content ready for operation) ✨"
    }

    fun getFormattedMediaSummary(overview: MediaOverviewSummary): String {
        val sb = StringBuilder()
        sb.append("Aapke phone me total **${overview.totalPhotos} photos**, **${overview.totalVideos} videos**, aur **${overview.totalAudios} audio tracks** hain! 🌸✨\n\n")

        if (overview.recentPhotos.isNotEmpty()) {
            sb.append("📸 **Recent Photos:**\n")
            for (p in overview.recentPhotos.take(5)) {
                sb.append("• ${p.name} (${p.formattedSize}, ${p.formattedDate})\n")
            }
            sb.append("\n")
        }

        if (overview.recentVideos.isNotEmpty()) {
            sb.append("🎥 **Recent Videos:**\n")
            for (v in overview.recentVideos.take(4)) {
                val durSec = v.durationMs / 1000
                val durationStr = if (durSec > 0) "${durSec / 60}m ${durSec % 60}s" else "clip"
                sb.append("• ${v.name} ($durationStr, ${v.formattedSize})\n")
            }
        }
        return sb.toString().trim()
    }

    private fun fetchCount(uri: Uri): Int {
        return try {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use {
                it.count
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    private fun fetchAudioCount(): Int {
        return fetchCount(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
    }
}
