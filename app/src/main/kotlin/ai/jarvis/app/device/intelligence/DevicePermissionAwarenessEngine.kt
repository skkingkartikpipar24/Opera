package ai.jarvis.app.device.intelligence

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import ai.jarvis.app.accessibility.AccessibilityStateRepository
import ai.jarvis.app.service.notification.JarvisNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * DevicePermissionAwarenessEngine: Maintains real-time visibility into runtime permissions
 * and Android special access privileges without compromising security.
 * Fulfills Section 10 of Step 13.11.
 */
class DevicePermissionAwarenessEngine private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var instance: DevicePermissionAwarenessEngine? = null

        fun getInstance(context: Context): DevicePermissionAwarenessEngine {
            return instance ?: synchronized(this) {
                instance ?: DevicePermissionAwarenessEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val _grantedPermissions = MutableStateFlow<Set<String>>(emptySet())
    val grantedPermissions: StateFlow<Set<String>> = _grantedPermissions.asStateFlow()

    private val _deniedPermissions = MutableStateFlow<Set<String>>(emptySet())
    val deniedPermissions: StateFlow<Set<String>> = _deniedPermissions.asStateFlow()

    init {
        auditPermissions()
    }

    fun auditPermissions() {
        val criticalPermissions = listOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        val mediaPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val allToCheck = criticalPermissions + mediaPermissions
        val granted = mutableSetOf<String>()
        val denied = mutableSetOf<String>()

        for (perm in allToCheck) {
            if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
                granted.add(perm)
            } else {
                denied.add(perm)
            }
        }

        _grantedPermissions.value = granted
        _deniedPermissions.value = denied
    }

    fun isPermissionGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun isAccessibilityServiceActive(): Boolean {
        return AccessibilityStateRepository.isServiceConnected.value
    }

    fun isNotificationAccessActive(): Boolean {
        return JarvisNotificationListenerService.isConnected.value
    }

    fun isOverlayPermissionActive(): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun getSpecialAccessSummary(): Map<String, Boolean> {
        return mapOf(
            "Accessibility Service" to isAccessibilityServiceActive(),
            "Notification Listener" to isNotificationAccessActive(),
            "System Alert Window (Overlay)" to isOverlayPermissionActive(),
            "Ignore Battery Optimizations" to isIgnoringBatteryOptimizations()
        )
    }
}
