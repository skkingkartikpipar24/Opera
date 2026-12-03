package ai.jarvis.app.agent.policy

import android.content.Context
import android.content.pm.PackageManager
import ai.jarvis.app.agent.tool.ToolCategory
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.service.notification.JarvisNotificationListenerService
import ai.jarvis.app.privileged.ShizukuManager

enum class CapabilityState {
    AVAILABLE,
    PERMISSION_REQUIRED,
    USER_SETUP_REQUIRED,
    TEMPORARILY_UNAVAILABLE,
    UNSUPPORTED,
    DISABLED_BY_USER,
    ERROR
}

class CapabilityRegistry(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val shizukuManager = ShizukuManager(context)

    fun hasCamera(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    fun hasFlashlight(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    fun hasTelephony(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    fun hasSms(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING)
    fun hasGps(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
    fun hasLocation(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION)
    fun hasBluetooth(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
    fun hasMicrophone(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    fun isAccessibilityServiceRunning(): Boolean {
        return JarvisAccessibilityService.isRunning.value
    }

    fun isNotificationListenerRunning(): Boolean {
        return JarvisNotificationListenerService.isConnected.value
    }

    fun isShizukuAvailable(): Boolean {
        return shizukuManager.checkStatus().isPermissionGranted
    }

    fun isCategorySupported(category: ToolCategory): Boolean {
        return when (category) {
            ToolCategory.CAMERA -> hasCamera()
            ToolCategory.PHONE -> hasTelephony()
            ToolCategory.MESSAGES -> hasSms()
            ToolCategory.LOCATION -> hasLocation()
            ToolCategory.SYSTEM -> true
            ToolCategory.APPLICATIONS -> true
            ToolCategory.NOTIFICATIONS -> true
            ToolCategory.CONTACTS -> true
            ToolCategory.FILES -> true
            ToolCategory.CALENDAR -> true
            ToolCategory.ACCESSIBILITY -> true
        }
    }

    fun getCapabilityState(toolName: String): CapabilityState {
        return when (toolName) {
            "toggle_flashlight" -> if (hasFlashlight()) CapabilityState.AVAILABLE else CapabilityState.UNSUPPORTED
            "toggle_bluetooth" -> if (hasBluetooth()) CapabilityState.AVAILABLE else CapabilityState.UNSUPPORTED
            "take_photo" -> if (hasCamera()) CapabilityState.AVAILABLE else CapabilityState.UNSUPPORTED
            "read_notifications" -> if (isNotificationListenerRunning()) CapabilityState.AVAILABLE else CapabilityState.USER_SETUP_REQUIRED
            "perform_global_action",
            "inspect_screen",
            "click_screen_element",
            "enter_screen_text",
            "submit_screen_input",
            "scroll_screen",
            "execute_autonomous_task" -> {
                if (isAccessibilityServiceRunning()) CapabilityState.AVAILABLE else CapabilityState.USER_SETUP_REQUIRED
            }
            else -> CapabilityState.AVAILABLE
        }
    }

    fun getDeviceCapabilitiesSummary(): Map<String, Boolean> {
        return mapOf(
            "Camera" to hasCamera(),
            "Flashlight" to hasFlashlight(),
            "Telephony" to hasTelephony(),
            "SMS" to hasSms(),
            "Location/GPS" to hasGps(),
            "Bluetooth" to hasBluetooth(),
            "Microphone" to hasMicrophone(),
            "Accessibility Automation" to isAccessibilityServiceRunning(),
            "Notification Listener" to isNotificationListenerRunning(),
            "Shizuku Privileged Bridge" to isShizukuAvailable()
        )
    }
}
