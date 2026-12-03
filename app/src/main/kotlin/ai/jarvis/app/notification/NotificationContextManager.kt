package ai.jarvis.app.notification

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log

data class IncomingMessageItem(
    val id: String,
    val packageName: String,
    val sender: String,
    val text: String,
    val timestamp: Long,
    val quickReplyAction: Notification.Action?
)

class NotificationContextManager {

    companion object {
        private const val TAG = "NotifContextMgr"
        private const val MAX_MESSAGES = 15
        val instance = NotificationContextManager()
    }

    private val messageQueue = mutableListOf<IncomingMessageItem>()

    @Synchronized
    fun addNotification(sbn: StatusBarNotification): IncomingMessageItem? {
        val pkg = sbn.packageName ?: return null
        val extras = sbn.notification.extras ?: return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""

        if (title.isBlank() && text.isBlank()) return null

        // Look for inline reply action (RemoteInput)
        var replyAction: Notification.Action? = null
        sbn.notification.actions?.forEach { action ->
            if (action.remoteInputs != null && action.remoteInputs.isNotEmpty()) {
                replyAction = action
            }
        }

        val item = IncomingMessageItem(
            id = "${sbn.key}_${System.currentTimeMillis()}",
            packageName = pkg,
            sender = title.ifBlank { "Unknown Sender" },
            text = text,
            timestamp = sbn.postTime,
            quickReplyAction = replyAction
        )

        messageQueue.add(0, item)
        if (messageQueue.size > MAX_MESSAGES) {
            messageQueue.removeAt(messageQueue.size - 1)
        }

        Log.d(TAG, "Captured notification from $pkg [$title]: $text (HasReplyAction: ${replyAction != null})")
        return item
    }

    @Synchronized
    fun getLatestMessage(): IncomingMessageItem? = messageQueue.firstOrNull()

    @Synchronized
    fun getRecentMessages(): List<IncomingMessageItem> = messageQueue.toList()

    @Synchronized
    fun clear() {
        messageQueue.clear()
    }
}
