package ai.jarvis.app.permission.special

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import ai.jarvis.app.permission.compatibility.DeviceCompatibilityManager

object SpecialAccessManager {

    fun openOverlaySettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return DeviceCompatibilityManager.launchIntentSafely(
            context,
            intent,
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        )
    }

    fun openNotificationListenerSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return DeviceCompatibilityManager.launchIntentSafely(context, intent)
    }

    fun openAccessibilitySettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return DeviceCompatibilityManager.launchIntentSafely(context, intent)
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return DeviceCompatibilityManager.launchIntentSafely(context, intent)
        }
        return true
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        return DeviceCompatibilityManager.openBatteryOptimizationSettings(context)
    }

    fun openAppSettings(context: Context): Boolean {
        return DeviceCompatibilityManager.openApplicationDetailsSettings(context)
    }
}
