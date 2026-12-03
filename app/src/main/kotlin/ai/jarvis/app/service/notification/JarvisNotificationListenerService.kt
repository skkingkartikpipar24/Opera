package ai.jarvis.app.service.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import ai.jarvis.app.permission.notification.NotificationAccessManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class JarvisNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "JarvisNotifService"
        var instance: JarvisNotificationListenerService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activeNotificationCount = MutableStateFlow(0)
        val activeNotificationCount: StateFlow<Int> = _activeNotificationCount.asStateFlow()

        fun getActiveNotificationsList(): List<String> {
            val service = instance ?: return emptyList()
            return try {
                service.activeNotifications?.map { sbn ->
                    val pkg = sbn.packageName
                    val title = sbn.notification.extras?.getCharSequence("android.title")?.toString() ?: ""
                    val text = sbn.notification.extras?.getCharSequence("android.text")?.toString() ?: ""
                    "[$pkg] $title: $text".trim()
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    private lateinit var privacyManager: NotificationAccessManager

    override fun onCreate() {
        super.onCreate()
        instance = this
        privacyManager = NotificationAccessManager(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        try {
            val count = activeNotifications?.size ?: 0
            _activeNotificationCount.value = count
        } catch (_: Exception) {}
        Log.i(TAG, "JARVIS Notification Intelligence listener connected.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        Log.i(TAG, "JARVIS Notification Intelligence listener disconnected.")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        val packageName = sbn.packageName ?: return

        // Honor user privacy exclusion list
        if (privacyManager.isPackageExcluded(packageName)) {
            Log.d(TAG, "Skipping notification from excluded package: $packageName")
            return
        }

        // Maintain count of non-excluded notifications
        try {
            _activeNotificationCount.value = activeNotifications?.count {
                !privacyManager.isPackageExcluded(it.packageName)
            } ?: 0
        } catch (_: Exception) {}

        // Forward to NotificationAwarenessEngine
        ai.jarvis.app.notification.NotificationAwarenessEngine.instance.onNotificationPosted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        try {
            _activeNotificationCount.value = activeNotifications?.count {
                !privacyManager.isPackageExcluded(it.packageName)
            } ?: 0
        } catch (_: Exception) {}
    }
}
