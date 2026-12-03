package ai.jarvis.app.permission.checker

import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ai.jarvis.app.permission.model.JarvisPermission
import ai.jarvis.app.permission.model.PermissionStatus
import ai.jarvis.app.permission.model.PermissionType
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService

object PermissionChecker {

    fun isPermissionSupported(permission: JarvisPermission): Boolean {
        return Build.VERSION.SDK_INT >= permission.minApi && Build.VERSION.SDK_INT <= permission.maxApi
    }

    fun checkPermissionStatus(context: Context, permission: JarvisPermission): PermissionStatus {
        if (!isPermissionSupported(permission)) {
            return PermissionStatus.UNSUPPORTED
        }

        return when (permission.type) {
            PermissionType.RUNTIME -> {
                val allGranted = permission.manifestPermissions.all { manifestPerm ->
                    ContextCompat.checkSelfPermission(context, manifestPerm) == PackageManager.PERMISSION_GRANTED
                }
                if (allGranted) PermissionStatus.GRANTED else PermissionStatus.DENIED
            }
            PermissionType.SPECIAL_ACCESS -> {
                when (permission.id) {
                    "PERM_OVERLAY" -> {
                        if (Settings.canDrawOverlays(context)) PermissionStatus.GRANTED else PermissionStatus.SPECIAL_REQUIRED
                    }
                    "PERM_NOTIFICATION_LISTENER" -> {
                        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
                        if (enabledPackages.contains(context.packageName)) PermissionStatus.GRANTED else PermissionStatus.SPECIAL_REQUIRED
                    }
                    "PERM_ACCESSIBILITY" -> {
                        if (isAccessibilityServiceEnabled(context)) PermissionStatus.GRANTED else PermissionStatus.SPECIAL_REQUIRED
                    }
                    "PERM_EXACT_ALARM" -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                            if (alarmManager.canScheduleExactAlarms()) PermissionStatus.GRANTED else PermissionStatus.SPECIAL_REQUIRED
                        } else {
                            PermissionStatus.GRANTED
                        }
                    }
                    "PERM_BATTERY_OPTIMIZATION" -> {
                        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                        if (powerManager.isIgnoringBatteryOptimizations(context.packageName)) {
                            PermissionStatus.GRANTED
                        } else {
                            PermissionStatus.SPECIAL_REQUIRED
                        }
                    }
                    else -> PermissionStatus.SPECIAL_REQUIRED
                }
            }
            PermissionType.DEVICE_SETTING -> {
                // Device settings (e.g. background autostart)
                PermissionStatus.DENIED
            }
        }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponentName = "${context.packageName}/${JarvisAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices.split(":").any {
            it.equals(expectedComponentName, ignoreCase = true) ||
            it.contains(context.packageName, ignoreCase = true) && it.contains("JarvisAccessibilityService", ignoreCase = true)
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabledPackages.contains(context.packageName)
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }
}
