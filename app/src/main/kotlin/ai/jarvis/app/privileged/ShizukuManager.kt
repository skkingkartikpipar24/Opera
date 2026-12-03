package ai.jarvis.app.privileged

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri

class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SHIZUKU_PROVIDER = "moe.shizuku.privileged.api.provider"
    }

    data class ShizukuStatus(
        val isInstalled: Boolean,
        val isServiceRunning: Boolean,
        val isPermissionGranted: Boolean,
        val apiVersion: Int,
        val statusMessage: String
    )

    fun checkStatus(): ShizukuStatus {
        val isInstalled = try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

        if (!isInstalled) {
            return ShizukuStatus(
                isInstalled = false,
                isServiceRunning = false,
                isPermissionGranted = false,
                apiVersion = 0,
                statusMessage = "Shizuku is not installed on this device."
            )
        }

        var isRunning = false
        var isGranted = false
        var apiVersion = 0

        try {
            val uri = Uri.parse("content://$SHIZUKU_PROVIDER")
            val bundle = context.contentResolver.call(uri, "getVersion", null, null)
            if (bundle != null) {
                apiVersion = bundle.getInt("version", 0)
                isRunning = apiVersion > 0
            }
        } catch (_: Exception) {
            isRunning = false
        }

        // Check if JARVIS holds the Shizuku permission
        try {
            val perm = "moe.shizuku.manager.permission.API_V23"
            val res = context.checkCallingOrSelfPermission(perm)
            isGranted = (res == PackageManager.PERMISSION_GRANTED)
        } catch (_: Exception) {
            isGranted = false
        }

        val msg = when {
            !isRunning -> "Shizuku app installed, but Shizuku service is not running."
            !isGranted -> "Shizuku service is running, but JARVIS is not authorized."
            else -> "Shizuku v$apiVersion active and authorized for privileged operations."
        }

        return ShizukuStatus(
            isInstalled = true,
            isServiceRunning = isRunning,
            isPermissionGranted = isGranted,
            apiVersion = apiVersion,
            statusMessage = msg
        )
    }
}
