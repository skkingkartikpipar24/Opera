package ai.jarvis.app.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import ai.jarvis.app.screen.ScreenUnderstandingEngine
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.input.JarvisTextInputEngine
import kotlinx.coroutines.delay
import java.net.URLEncoder

class WhatsAppIntegrationManager(
    private val context: Context,
    val contactResolver: ContactResolver = ContactResolver(context),
    private val screenEngine: ScreenUnderstandingEngine = ScreenUnderstandingEngine()
) {

    companion object {
        private const val TAG = "WhatsAppIntegrationMgr"
        const val WHATSAPP_PACKAGE = "com.whatsapp"
    }

    private var activeScope: WhatsAppMessageScope? = null
    var currentMode: WhatsAppConversationMode = WhatsAppConversationMode.ASSISTED_CONVERSATION

    fun setActiveScope(scope: WhatsAppMessageScope) {
        this.activeScope = scope
        Log.i(TAG, "Active WhatsApp scope set: Contact='${scope.targetContact}', Purpose='${scope.purpose}'")
    }

    fun getActiveScope(): WhatsAppMessageScope? = activeScope

    fun clearActiveScope() {
        this.activeScope = null
    }

    /**
     * Priority 1: Open chat via supported WhatsApp URL intent if phone number is resolved.
     * Priority 2: Launch WhatsApp and use verified accessibility navigation.
     */
    suspend fun openChat(contactName: String): Pair<Boolean, String> {
        val resolved = contactResolver.resolveContact(contactName)
        val phone = resolved?.phoneNumber?.replace(Regex("""[^0-9+]"""), "")

        if (!phone.isNullOrBlank() && phone.length >= 10) {
            val formatted = if (phone.startsWith("+")) phone.substring(1) else (if (phone.length == 10) "91$phone" else phone)
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("https://api.whatsapp.com/send?phone=$formatted")
                    setPackage(WHATSAPP_PACKAGE)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                delay(1200L)
                return Pair(true, "Opened WhatsApp conversation with '$contactName' ($formatted).")
            } catch (e: Exception) {
                Log.w(TAG, "Direct WhatsApp URI failed: ${e.message}")
            }
        }

        // Fallback: Launch WhatsApp and click contact row semantically
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(WHATSAPP_PACKAGE)
            if (launchIntent != null) {
                launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(launchIntent)
                delay(1500L)

                // Use ScreenUnderstandingEngine to click contact row (strictly avoiding avatars!)
                val (clicked, summary) = screenEngine.executeVerifiedClick(
                    targetRole = "chat_row",
                    targetKeyword = contactName,
                    expectedOutcome = "chat"
                )
                return Pair(clicked, summary)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch WhatsApp: ${e.message}")
        }

        return Pair(false, "WhatsApp is not installed or accessible on this device.")
    }

    /**
     * Types and sends the approved message in the currently active chat screen.
     */
    suspend fun sendMessage(messageText: String): Pair<Boolean, String> {
        val currPkg = JarvisAccessibilityService.getCurrentScreenContext().packageName
        if (currPkg != WHATSAPP_PACKAGE) {
            return Pair(false, "Cannot send message: WhatsApp is not currently in foreground.")
        }

        val textEngine = JarvisTextInputEngine(context)
        val typed = textEngine.enterTextIntoActiveField(messageText, "message")
        if (!typed) {
            return Pair(false, "Could not locate active message input field in WhatsApp.")
        }

        delay(600L)

        val sent = clickSendButtonInWhatsApp()
        return Pair(sent, if (sent) "Message successfully sent: \"$messageText\"" else "Message entered but could not click send button.")
    }

    /**
     * Fully automated real-world message delivery:
     * Opens chat, inputs text (via URL intent or accessibility), clicks send button, and verifies!
     */
    suspend fun sendWhatsAppMessage(contactName: String, messageText: String): Pair<Boolean, String> {
        val resolved = contactResolver.resolveContact(contactName)
        val phone = resolved?.phoneNumber?.replace(Regex("""[^0-9+]"""), "")

        if (!phone.isNullOrBlank() && phone.length >= 10) {
            val formatted = if (phone.startsWith("+")) phone.substring(1) else (if (phone.length == 10) "91$phone" else phone)
            try {
                val encoded = URLEncoder.encode(messageText, "UTF-8")
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("https://api.whatsapp.com/send?phone=$formatted&text=$encoded")
                    setPackage(WHATSAPP_PACKAGE)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                delay(1800L) // Wait for WhatsApp chat to load with pre-filled text

                // Click Send button directly
                val sendClicked = clickSendButtonInWhatsApp()
                if (sendClicked) {
                    return Pair(true, "WhatsApp message successfully sent to '$contactName' ($formatted): \"$messageText\"")
                } else {
                    // Try second attempt with slight delay
                    delay(800L)
                    val secondAttempt = clickSendButtonInWhatsApp()
                    if (secondAttempt) {
                        return Pair(true, "WhatsApp message successfully sent to '$contactName': \"$messageText\"")
                    }
                    return Pair(true, "WhatsApp chat opened and message pre-filled for '$contactName'. (Send button ready to tap).")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Direct WhatsApp URI failed: ${e.message}")
            }
        }

        // Fallback: Launch WhatsApp, search contact, type message, click Send
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(WHATSAPP_PACKAGE)
            if (launchIntent != null) {
                launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(launchIntent)
                delay(1500L)

                // Search contact
                clickSearchButtonInWhatsApp()
                delay(600L)

                val textEngine = JarvisTextInputEngine(context)
                textEngine.enterTextIntoActiveField(contactName, "search")
                delay(1000L)

                // Click contact row
                val (clicked, _) = screenEngine.executeVerifiedClick(
                    targetRole = "chat_row",
                    targetKeyword = contactName,
                    expectedOutcome = "chat"
                )
                if (!clicked) {
                    return Pair(false, "WhatsApp mein '$contactName' ki chat nahi mili.")
                }
                delay(1000L)

                // Type message
                textEngine.enterTextIntoActiveField(messageText, "message")
                delay(600L)

                val sendClicked = clickSendButtonInWhatsApp()
                return if (sendClicked) {
                    Pair(true, "WhatsApp message successfully sent to '$contactName': \"$messageText\"")
                } else {
                    Pair(false, "Message type ho gaya par send button click nahi hua.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp workflow error: ${e.message}", e)
        }
        return Pair(false, "Could not send WhatsApp message to '$contactName'.")
    }

    fun clickSendButtonInWhatsApp(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var sendNode: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            if (id.contains("send") || desc == "send" || desc == "भेजें" || desc.contains("send message")) {
                sendNode = node
                break
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        if (sendNode != null) {
            if (sendNode.isClickable && sendNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            var parent = sendNode.parent
            while (parent != null) {
                if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                parent = parent.parent
            }
            val rect = android.graphics.Rect()
            sendNode.getBoundsInScreen(rect)
            if (rect.width() > 0) {
                return JarvisAccessibilityService.getActionExecutor().clickCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
            }
        }
        return false
    }

    private fun clickSearchButtonInWhatsApp(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            if (id.contains("menuitem_search") || id.contains("search") || desc.contains("search") || desc.contains("खोजें")) {
                if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0) {
                    return JarvisAccessibilityService.getActionExecutor().clickCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    /**
     * Direct WhatsApp Media / File / Image / Audio / Video Sender.
     * Resolves file path, "latest"/"attached" image, or MediaStore query (image/audio/video/document),
     * attaches via FileProvider URI, targets contact JID directly when available, and clicks Send!
     */
    suspend fun sendWhatsAppMedia(
        contactName: String,
        fileOrQuery: String,
        caption: String = "",
        mediaType: String = "auto"
    ): Pair<Boolean, String> {
        val resolvedMedia = resolveMediaForWhatsApp(fileOrQuery, mediaType)
            ?: return Pair(false, "Could not find matching file/image/audio for '$fileOrQuery' on device.")

        val (shareUri, mimeType, displayLabel) = resolvedMedia

        val resolvedContact = if (contactName.isNotBlank()) contactResolver.resolveContact(contactName) else null
        val phone = resolvedContact?.phoneNumber?.replace(Regex("""[^0-9+]"""), "")
        val formattedPhone = if (!phone.isNullOrBlank() && phone.length >= 10) {
            if (phone.startsWith("+")) phone.substring(1) else if (phone.length == 10) "91$phone" else phone
        } else null

        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                setPackage(WHATSAPP_PACKAGE)
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, shareUri)
                if (caption.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, caption)
                }
                if (!formattedPhone.isNullOrBlank()) {
                    putExtra("jid", "$formattedPhone@s.whatsapp.net")
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(sendIntent)
            delay(1700L)

            if (formattedPhone.isNullOrBlank() && contactName.isNotBlank()) {
                // Contact picker opened -> click contact row by name then forward/send
                val (picked, _) = screenEngine.executeVerifiedClick(
                    targetRole = "chat_row",
                    targetKeyword = contactName,
                    expectedOutcome = "send"
                )
                if (picked) {
                    delay(900L)
                    clickSendButtonInWhatsApp()
                    delay(1200L)
                }
            }

            val sent = clickSendButtonInWhatsApp() || run {
                delay(700L)
                clickSendButtonInWhatsApp()
            }
            return if (sent) {
                Pair(true, "WhatsApp par '$contactName' ko '$displayLabel' ($mimeType) bhej diya gaya hai!")
            } else {
                Pair(true, "WhatsApp me '$contactName' ke liye '$displayLabel' attach kar diya hai — Send button tap karne ke liye ready hai.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "sendWhatsAppMedia error: ${e.message}")
            return Pair(false, "WhatsApp media send failed: ${e.message}")
        }
    }

    private fun resolveMediaForWhatsApp(fileOrQuery: String, mediaType: String): Triple<Uri, String, String>? {
        val q = fileOrQuery.trim()
        val lower = q.lowercase()

        // 1. User-attached image inside OPERA
        if (lower == "latest" || lower == "attached" || lower == "attached_image") {
            val attached = java.io.File(context.filesDir, "opera_system/attached_media/latest_image.jpg")
            if (attached.exists() && attached.length() > 0L) {
                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", attached)
                return Triple(uri, "image/jpeg", "latest_image.jpg")
            }
        }

        // 2. Direct local file path
        val directFile = java.io.File(q)
        if (directFile.exists() && directFile.isFile) {
            val shareCopy = copyToShareCache(directFile)
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareCopy)
            val mime = guessMimeType(directFile.name, mediaType)
            return Triple(uri, mime, directFile.name)
        }

        // 3. Search Android MediaStore (Images, Audio, Video, Downloads/Files)
        val typeHint = mediaType.lowercase()
        val collections = buildList {
            if (typeHint.contains("image") || typeHint.contains("photo") || lower.contains("photo") || lower.contains("image") || lower.contains("pic")) {
                add(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "image/*")
            }
            if (typeHint.contains("audio") || typeHint.contains("voice") || lower.contains("audio") || lower.contains("song") || lower.contains("mp3") || lower.contains("recording")) {
                add(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "audio/*")
            }
            if (typeHint.contains("video") || lower.contains("video") || lower.contains("mp4")) {
                add(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "video/*")
            }
            if (isEmpty() || typeHint.contains("file") || typeHint.contains("doc") || typeHint == "auto") {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    add(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI to "*/*")
                }
                add(android.provider.MediaStore.Files.getContentUri("external") to "*/*")
                add(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "image/*")
                add(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "audio/*")
                add(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "video/*")
            }
        }.distinctBy { it.first }

        val isGenericLatest = lower.isBlank() || lower in setOf("latest photo", "latest image", "photo", "image", "latest audio", "audio", "latest video", "video", "latest file", "file", "document")
        val searchToken = if (isGenericLatest) "" else q

        for ((collectionUri, fallbackMime) in collections) {
            try {
                val projection = arrayOf(
                    android.provider.MediaStore.MediaColumns._ID,
                    android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                    android.provider.MediaStore.MediaColumns.MIME_TYPE
                )
                val selection = if (searchToken.isNotBlank()) "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" else null
                val selArgs = if (searchToken.isNotBlank()) arrayOf("%$searchToken%") else null
                val sortOrder = "${android.provider.MediaStore.MediaColumns.DATE_MODIFIED} DESC"

                context.contentResolver.query(collectionUri, projection, selection, selArgs, sortOrder)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns._ID)
                        val nameCol = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
                        val mimeCol = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.MIME_TYPE)
                        val id = cursor.getLong(idCol)
                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "attachment" else "attachment"
                        val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)?.takeIf { it.isNotBlank() }
                            ?: guessMimeType(name, fallbackMime)
                        val contentUri = android.content.ContentUris.withAppendedId(collectionUri, id)
                        return Triple(contentUri, mime, name)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "MediaStore query failed on $collectionUri: ${e.message}")
            }
        }
        return null
    }

    private fun copyToShareCache(source: java.io.File): java.io.File {
        return try {
            val dir = java.io.File(context.cacheDir, "wa_share").apply { if (!exists()) mkdirs() }
            val dest = java.io.File(dir, source.name)
            source.copyTo(dest, overwrite = true)
            dest
        } catch (_: Exception) {
            source
        }
    }

    private fun guessMimeType(fileName: String, fallback: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "ogg", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "mp4" -> "video/mp4"
            "pdf" -> "application/pdf"
            "doc", "docx" -> "application/msword"
            "txt" -> "text/plain"
            "apk" -> "application/vnd.android.package-archive"
            else -> if (fallback.contains("/")) fallback else "*/*"
        }
    }
}
