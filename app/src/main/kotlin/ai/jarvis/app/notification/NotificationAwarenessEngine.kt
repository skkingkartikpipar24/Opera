package ai.jarvis.app.notification

import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class NotificationAwarenessEngine(
    val contextManager: NotificationContextManager = NotificationContextManager.instance,
    val understandingEngine: MessageUnderstandingEngine = MessageUnderstandingEngine()
) {

    companion object {
        private const val TAG = "NotifAwarenessEngine"
        val instance = NotificationAwarenessEngine()

        val SUPPORTED_MESSAGING_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "com.google.android.apps.messaging",
            "com.android.mms"
        )
    }

    private val _messageAlerts = MutableSharedFlow<IncomingMessageItem>(extraBufferCapacity = 5)
    val messageAlerts: SharedFlow<IncomingMessageItem> = _messageAlerts.asSharedFlow()

    fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (!SUPPORTED_MESSAGING_PACKAGES.contains(pkg)) return

        val item = contextManager.addNotification(sbn) ?: return
        val analysis = understandingEngine.analyzeMessage(item.text)

        Log.i(TAG, "New message notification from ${item.sender}: ${item.text.take(30)} (Needs reply: ${analysis.needsReply})")

        if (analysis.needsReply) {
            _messageAlerts.tryEmit(item)
        }
    }
}
