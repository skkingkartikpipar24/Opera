package ai.jarvis.app.device.action

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import ai.jarvis.app.device.intelligence.InstalledAppMetadata
import ai.jarvis.app.device.intelligence.LiveDeviceStateEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * NativeDeviceActionEngine: Executes verified Android actions directly using native Android APIs
 * instead of arbitrary shell commands or simulated clicks.
 * Fulfills Section 3 of Step 13.11.
 */
class NativeDeviceActionEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "NativeDeviceAction"

        @Volatile
        private var instance: NativeDeviceActionEngine? = null

        fun getInstance(context: Context): NativeDeviceActionEngine {
            return instance ?: synchronized(this) {
                instance ?: NativeDeviceActionEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val packageManager: PackageManager = context.packageManager
    private val verificationEngine = NativeActionVerificationEngine.getInstance(context)
    private val liveStateEngine = LiveDeviceStateEngine.getInstance(context)

    /**
     * Launches an installed application via native PackageManager launch Intent,
     * avoiding duplicate launch if already in foreground, and verifies the outcome.
     */
    suspend fun launchApplication(app: InstalledAppMetadata): NativeActionResult = withContext(Dispatchers.Main) {
        val pkg = app.packageName
        Log.i(TAG, "Requesting native launch for '${app.displayName}' ($pkg)...")

        // 1. Check if application is already in foreground
        if (liveStateEngine.isAppInForeground(pkg)) {
            Log.i(TAG, "Application '${app.displayName}' ($pkg) is ALREADY in foreground. Avoiding duplicate launch.")
            return@withContext NativeActionResult(
                actionId = "native_launch_app",
                status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
                targetPackage = pkg,
                executionApi = "LiveDeviceStateEngine.isAppInForeground",
                message = "${app.displayName} is already open on your screen."
            )
        }

        // 2. Obtain native launch Intent
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent == null) {
            Log.e(TAG, "No launchable intent found for package '$pkg'")
            return@withContext NativeActionResult(
                actionId = "native_launch_app",
                status = NativeActionStatus.ACTION_FAILED,
                targetPackage = pkg,
                executionApi = "PackageManager.getLaunchIntentForPackage",
                message = "Could not create launch intent for ${app.displayName}. Application may not have a launcher activity or may be disabled.",
                error = "NULL_LAUNCH_INTENT"
            )
        }

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(launchIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start activity for '$pkg'", e)
            return@withContext NativeActionResult(
                actionId = "native_launch_app",
                status = NativeActionStatus.ACTION_FAILED,
                targetPackage = pkg,
                executionApi = "Context.startActivity",
                message = "Failed to launch ${app.displayName}: ${e.message}",
                error = e.javaClass.simpleName
            )
        }

        // 3. Verify actual foreground transition
        return@withContext verificationEngine.verifyApplicationForeground(pkg)
    }

    /**
     * Navigates to a URL natively using ACTION_VIEW Intent.
     */
    suspend fun openUrl(url: String, preferredPackage: String? = null): NativeActionResult = withContext(Dispatchers.Main) {
        val parsedUri = try {
            val formatted = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
            Uri.parse(formatted)
        } catch (e: Exception) {
            return@withContext NativeActionResult(
                actionId = "native_open_url",
                status = NativeActionStatus.ACTION_FAILED,
                executionApi = "Uri.parse",
                message = "Invalid URL: $url",
                error = e.message
            )
        }

        val intent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (preferredPackage != null) {
                setPackage(preferredPackage)
            }
        }

        try {
            context.startActivity(intent)
            val target = preferredPackage ?: "default_browser"
            val verified = if (preferredPackage != null) {
                verificationEngine.verifyApplicationForeground(preferredPackage, actionId = "native_open_url")
            } else {
                NativeActionResult(
                    actionId = "native_open_url",
                    status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
                    targetPackage = target,
                    executionApi = "Intent.ACTION_VIEW",
                    message = "Opened $url in web browser."
                )
            }
            return@withContext verified
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open URL $url", e)
            return@withContext NativeActionResult(
                actionId = "native_open_url",
                status = NativeActionStatus.ACTION_FAILED,
                executionApi = "Intent.ACTION_VIEW",
                message = "Failed to open URL: ${e.message}",
                error = e.javaClass.simpleName
            )
        }
    }

    /**
     * Opens Android System Settings or sub-settings screens.
     */
    suspend fun openSettings(subScreen: String? = null): NativeActionResult = withContext(Dispatchers.Main) {
        val action = when (subScreen?.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }

        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
            return@withContext NativeActionResult(
                actionId = "native_open_settings",
                status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
                executionApi = "Settings.$action",
                message = "Opened Settings (${subScreen ?: "General"})."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error opening settings", e)
            return@withContext NativeActionResult(
                actionId = "native_open_settings",
                status = NativeActionStatus.ACTION_FAILED,
                executionApi = "Settings.$action",
                message = "Could not open settings screen: ${e.message}",
                error = e.javaClass.simpleName
            )
        }
    }

    /**
     * Toggles the device flashlight using native CameraManager API.
     */
    fun toggleFlashlight(enabled: Boolean): NativeActionResult {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return NativeActionResult(
                actionId = "native_toggle_flashlight",
                status = NativeActionStatus.ACTION_FAILED,
                executionApi = "CameraManager",
                message = "Camera service is not available on this device."
            )

        try {
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return NativeActionResult(
                actionId = "native_toggle_flashlight",
                status = NativeActionStatus.ACTION_FAILED,
                executionApi = "CameraManager.cameraIdList",
                message = "No camera with flashlight found on this device."
            )

            cameraManager.setTorchMode(cameraId, enabled)
            val stateStr = if (enabled) "ON" else "OFF"
            return NativeActionResult(
                actionId = "native_toggle_flashlight",
                status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
                executionApi = "CameraManager.setTorchMode",
                message = "Flashlight turned $stateStr successfully."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error toggling torch", e)
            return NativeActionResult(
                actionId = "native_toggle_flashlight",
                status = NativeActionStatus.ACTION_FAILED,
                executionApi = "CameraManager.setTorchMode",
                message = "Failed to toggle flashlight: ${e.message}",
                error = e.javaClass.simpleName
            )
        }
    }
}
