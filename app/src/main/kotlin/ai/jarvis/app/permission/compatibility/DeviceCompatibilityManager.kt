package ai.jarvis.app.permission.compatibility

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import ai.jarvis.app.permission.model.DeviceSystemInfo

object DeviceCompatibilityManager {

    private fun getSystemProperty(propName: String): String? {
        return try {
            val classType = Class.forName("android.os.SystemProperties")
            val getMethod = classType.getDeclaredMethod("get", String::class.java)
            val result = getMethod.invoke(null, propName) as? String
            if (result.isNullOrBlank()) null else result
        } catch (_: Exception) {
            null
        }
    }

    fun getDeviceSystemInfo(): DeviceSystemInfo {
        val oppoRom = getSystemProperty("ro.build.version.opporom")
        val colorOs = getSystemProperty("ro.build.version.coloros")
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val isColorOs = !oppoRom.isNullOrBlank() || !colorOs.isNullOrBlank() ||
                manufacturer.equals("OPPO", ignoreCase = true) ||
                manufacturer.equals("Realme", ignoreCase = true) ||
                manufacturer.equals("OnePlus", ignoreCase = true)

        val resolvedColorOs = colorOs ?: oppoRom ?: if (isColorOs) "ColorOS (Detected)" else null

        return DeviceSystemInfo(
            deviceModel = "${Build.MANUFACTURER.uppercase()} ${Build.MODEL}",
            manufacturer = Build.MANUFACTURER,
            androidRelease = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            colorOsVersion = resolvedColorOs,
            isColorOs = isColorOs,
            buildId = Build.DISPLAY ?: Build.ID
        )
    }

    /**
     * Safely launches an Intent with fallback strategies.
     */
    fun launchIntentSafely(context: Context, primaryIntent: Intent, fallbackIntent: Intent? = null): Boolean {
        return try {
            primaryIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(primaryIntent)
            true
        } catch (_: Exception) {
            fallbackIntent?.let {
                try {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(it)
                    true
                } catch (_: Exception) {
                    openApplicationDetailsSettings(context)
                }
            } ?: openApplicationDetailsSettings(context)
        }
    }

    fun openApplicationDetailsSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        // Standard Android battery optimization intent
        val primary = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

        return launchIntentSafely(context, primary, fallback)
    }

    fun openAppNotificationSettings(context: Context): Boolean {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent("android.settings.APP_NOTIFICATION_SETTINGS").apply {
                putExtra("app_package", context.packageName)
                putExtra("app_uid", context.applicationInfo.uid)
            }
        }
        return launchIntentSafely(context, intent)
    }

    /**
     * Attempts to navigate to OPPO / ColorOS Autostart / Background Run settings
     * with graceful fallback to standard App Details.
     */
    fun openOppoAutostartSettings(context: Context): Boolean {
        val oppoIntents = listOf(
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.oplus.battery", "com.oplus.battery.AppListActivity")),
            Intent().setComponent(ComponentName("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity"))
        )

        for (intent in oppoIntents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next ColorOS component
            }
        }

        // Fallback to standard Application Details
        return openApplicationDetailsSettings(context)
    }
}
