package ai.jarvis.app.floating

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

enum class PoseMediaType { IMAGE, GIF, VIDEO }

data class FloatingPoseEntry(
    val feeling: String,
    val filePath: String,
    val mediaType: PoseMediaType,
    val removeBlackBg: Boolean = true
)

/**
 * Local Zero-Cloud Manager for OPERA's Free-Floating AI Character Poses.
 * Supports PNG/JPG (with automatic edge-connected black-background removal),
 * animated GIFs, and looping MP4 videos per emotion/state.
 */
class FloatingCharacterManager private constructor(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val posesDir = File(context.applicationContext.filesDir, "opera_poses").apply { mkdirs() }

    private val _activeFeeling = MutableStateFlow(prefs.getString(KEY_ACTIVE_FEELING, "idle") ?: "idle")
    val activeFeeling: StateFlow<String> = _activeFeeling.asStateFlow()

    private val _posesVersion = MutableStateFlow(0)
    val posesVersion: StateFlow<Int> = _posesVersion.asStateFlow()

    private val _openPoseStudioSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openPoseStudioSignal: SharedFlow<Unit> = _openPoseStudioSignal.asSharedFlow()

    fun requestOpenPoseStudio() {
        _openPoseStudioSignal.tryEmit(Unit)
    }

    fun normalizeFeeling(raw: String): String {
        val f = raw.trim().lowercase()
        return when {
            f.contains("blink") || f.contains("eye") || f.contains("japak") -> "blink"
            f.contains("happy") || f.contains("khush") || f.contains("smile") -> "happy"
            f.contains("sad") || f.contains("udas") || f.contains("dukhi") -> "sad"
            f.contains("angry") || f.contains("gussa") || f.contains("naraj") || f.contains("naraz") -> "angry"
            f.contains("sorry") || f.contains("maaf") -> "sorry"
            f.contains("work") || f.contains("kaam") || f.contains("think") -> "working"
            f.contains("speak") || f.contains("bol") || f.contains("talk") -> "speaking"
            f.contains("listen") || f.contains("sun") -> "listening"
            else -> "idle"
        }
    }

    fun setActiveFeeling(feeling: String) {
        val norm = normalizeFeeling(feeling)
        prefs.edit().putString(KEY_ACTIVE_FEELING, norm).apply()
        _activeFeeling.value = norm
        _posesVersion.value += 1
    }

    fun getPose(feeling: String): FloatingPoseEntry? {
        val norm = normalizeFeeling(feeling)
        val raw = prefs.getString("$KEY_POSE_PREFIX$norm", null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val path = obj.optString("filePath")
            if (path.isBlank() || !File(path).exists()) return null
            val type = PoseMediaType.valueOf(obj.optString("mediaType", "IMAGE"))
            FloatingPoseEntry(
                feeling = norm,
                filePath = path,
                mediaType = type,
                removeBlackBg = obj.optBoolean("removeBlackBg", true)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun getAllCustomPoses(): List<FloatingPoseEntry> {
        return ALL_FEELINGS.mapNotNull { getPose(it) }
    }

    fun clearPose(feeling: String) {
        val norm = normalizeFeeling(feeling)
        getPose(norm)?.let { entry ->
            try { File(entry.filePath).delete() } catch (_: Exception) {}
        }
        prefs.edit().remove("$KEY_POSE_PREFIX$norm").apply()
        _posesVersion.value += 1
    }

    fun savePoseEntry(entry: FloatingPoseEntry) {
        val obj = JSONObject().apply {
            put("feeling", entry.feeling)
            put("filePath", entry.filePath)
            put("mediaType", entry.mediaType.name)
            put("removeBlackBg", entry.removeBlackBg)
        }
        prefs.edit().putString("$KEY_POSE_PREFIX${entry.feeling}", obj.toString()).apply()
        _posesVersion.value += 1
    }

    /**
     * Imports an image, GIF, or video from a content Uri into app-private storage,
     * automatically stripping black backgrounds from static images when requested.
     */
    suspend fun importPoseFromUri(
        uri: Uri,
        feeling: String,
        autoRemoveBlackBg: Boolean,
        commitImmediately: Boolean = true
    ): FloatingPoseEntry? = withContext(Dispatchers.IO) {
        val norm = normalizeFeeling(feeling)
        val mime = context.contentResolver.getType(uri)?.lowercase() ?: ""
        val displayName = queryFileName(uri).lowercase()

        val mediaType = when {
            mime.contains("gif") || displayName.endsWith(".gif") -> PoseMediaType.GIF
            mime.startsWith("video/") || displayName.endsWith(".mp4") || displayName.endsWith(".webm") || displayName.endsWith(".mkv") -> PoseMediaType.VIDEO
            else -> PoseMediaType.IMAGE
        }

        val ext = when (mediaType) {
            PoseMediaType.GIF -> "gif"
            PoseMediaType.VIDEO -> if (displayName.endsWith(".webm")) "webm" else "mp4"
            PoseMediaType.IMAGE -> "png"
        }

        val prefix = if (commitImmediately) norm else "trial_$norm"
        val destFile = File(posesDir, "${prefix}.$ext")

        try {
            if (mediaType == PoseMediaType.IMAGE) {
                val rawBmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: return@withContext null

                val scaled = scaleDownIfHuge(rawBmp, maxHeight = 960)
                val processed = if (autoRemoveBlackBg) removeBlackBackground(scaled) else scaled
                FileOutputStream(destFile).use { fos ->
                    processed.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                if (scaled !== rawBmp) rawBmp.recycle()
                if (processed !== scaled) scaled.recycle()
                processed.recycle()
            } else {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
            }

            val entry = FloatingPoseEntry(
                feeling = norm,
                filePath = destFile.absolutePath,
                mediaType = mediaType,
                removeBlackBg = autoRemoveBlackBg
            )
            if (commitImmediately) {
                savePoseEntry(entry)
            }
            entry
        } catch (_: Exception) {
            null
        }
    }

    fun promoteTrialPose(trialEntry: FloatingPoseEntry): FloatingPoseEntry {
        val trialFile = File(trialEntry.filePath)
        val ext = trialFile.extension.ifBlank { "png" }
        val finalFile = File(posesDir, "${trialEntry.feeling}.$ext")
        if (trialFile.exists() && trialFile.absolutePath != finalFile.absolutePath) {
            trialFile.copyTo(finalFile, overwrite = true)
            trialFile.delete()
        }
        val committed = trialEntry.copy(filePath = finalFile.absolutePath)
        savePoseEntry(committed)
        setActiveFeeling(committed.feeling)
        return committed
    }

    private fun queryFileName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else ""
            } ?: ""
        } catch (_: Exception) {
            uri.lastPathSegment ?: ""
        }
    }

    private fun scaleDownIfHuge(src: Bitmap, maxHeight: Int): Bitmap {
        if (src.height <= maxHeight) return src
        val ratio = maxHeight.toFloat() / src.height.toFloat()
        val targetW = (src.width * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetW, maxHeight, true)
    }

    /**
     * Edge-connected flood-fill removal of near-black backgrounds so dark outfits/hair inside the character remain 100% intact.
     */
    private fun removeBlackBackground(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val visited = BooleanArray(w * h)
        val isBg = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun isNearBlack(pixel: Int): Boolean {
            val a = Color.alpha(pixel)
            if (a < 16) return true
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            return maxOf(r, g, b) <= 12
        }

        fun enqueueIfBg(x: Int, y: Int) {
            val idx = y * w + x
            if (!visited[idx]) {
                visited[idx] = true
                if (isNearBlack(pixels[idx])) {
                    isBg[idx] = true
                    queue[tail++] = idx
                }
            }
        }

        for (x in 0 until w) {
            enqueueIfBg(x, 0)
            enqueueIfBg(x, h - 1)
        }
        for (y in 0 until h) {
            enqueueIfBg(0, y)
            enqueueIfBg(w - 1, y)
        }

        while (head < tail) {
            val idx = queue[head++]
            val cx = idx % w
            val cy = idx / w
            if (cx > 0) enqueueIfBg(cx - 1, cy)
            if (cx + 1 < w) enqueueIfBg(cx + 1, cy)
            if (cy > 0) enqueueIfBg(cx, cy - 1)
            if (cy + 1 < h) enqueueIfBg(cx, cy + 1)
        }

        // Apply transparency + subtle 1px edge feathering
        for (i in pixels.indices) {
            if (isBg[i]) {
                pixels[i] = Color.TRANSPARENT
            } else {
                val cx = i % w
                val cy = i / w
                val touchesBg = (cx > 0 && isBg[i - 1]) ||
                    (cx + 1 < w && isBg[i + 1]) ||
                    (cy > 0 && isBg[i - w]) ||
                    (cy + 1 < h && isBg[i + w])
                if (touchesBg) {
                    val p = pixels[i]
                    val maxC = maxOf(Color.red(p), Color.green(p), Color.blue(p))
                    if (maxC < 28) {
                        val softA = ((maxC / 28f) * 200).toInt().coerceIn(40, 220)
                        pixels[i] = Color.argb(softA, Color.red(p), Color.green(p), Color.blue(p))
                    }
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    companion object {
        private const val PREFS_NAME = "jarvis_floating_char_prefs"
        private const val KEY_ACTIVE_FEELING = "active_feeling"
        private const val KEY_POSE_PREFIX = "pose_"

        val ALL_FEELINGS = listOf(
            "idle", "blink", "happy", "sad", "angry", "sorry", "working", "speaking", "listening"
        )

        @Volatile
        private var instance: FloatingCharacterManager? = null

        fun getInstance(context: Context): FloatingCharacterManager {
            return instance ?: synchronized(this) {
                instance ?: FloatingCharacterManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
