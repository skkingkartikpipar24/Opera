package ai.jarvis.app.gemini

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import java.io.ByteArrayOutputStream

data class GeminiMediaItem(
    val mimeType: String,
    val base64Data: String,
    val displayName: String = "Media"
)

object MediaHelper {
    private const val TAG = "MediaHelper"

    fun processUri(context: Context, uri: Uri): GeminiMediaItem? {
        return try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "image/jpeg"
            val displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Attachment"

            if (mimeType.startsWith("image/")) {
                resolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    if (bitmap != null) {
                        bitmapToGeminiMedia(bitmap, mimeType, displayName)
                    } else {
                        null
                    }
                }
            } else {
                // PDF or text document
                resolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    GeminiMediaItem(mimeType = mimeType, base64Data = base64, displayName = displayName)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing URI media: ${e.message}", e)
            null
        }
    }

    fun bitmapToGeminiMedia(bitmap: Bitmap, mimeType: String = "image/jpeg", displayName: String = "Photo.jpg"): GeminiMediaItem {
        val maxDim = 1024
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }
        val stream = ByteArrayOutputStream()
        val format = if (mimeType.contains("png", ignoreCase = true)) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        scaled.compress(format, 80, stream)
        val bytes = stream.toByteArray()
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return GeminiMediaItem(mimeType = mimeType, base64Data = base64, displayName = displayName)
    }
}
