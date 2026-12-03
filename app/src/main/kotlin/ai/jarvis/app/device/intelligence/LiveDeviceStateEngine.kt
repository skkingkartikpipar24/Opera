package ai.jarvis.app.device.intelligence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log
import ai.jarvis.app.accessibility.AccessibilityStateRepository
import ai.jarvis.app.service.notification.JarvisNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * LiveDeviceStateEngine: Real-time event-driven tracker for active foreground application,
 * screen context, battery, charging and network connectivity.
 * Fulfills Section 7 of Step 13.11.
 */
class LiveDeviceStateEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "LiveDeviceStateEngine"

        @Volatile
        private var instance: LiveDeviceStateEngine? = null

        fun getInstance(context: Context): LiveDeviceStateEngine {
            return instance ?: synchronized(this) {
                instance ?: LiveDeviceStateEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val permissionEngine = DevicePermissionAwarenessEngine.getInstance(context)

    private val _liveState = MutableStateFlow(
        LiveDeviceState(
            currentForegroundPackage = AccessibilityStateRepository.currentAppPackage.value,
            currentActivityName = AccessibilityStateRepository.currentActivityName.value,
            isScreenOn = true,
            batteryPercentage = 100,
            isCharging = false,
            isNetworkConnected = true,
            networkType = "WIFI",
            isAccessibilityActive = AccessibilityStateRepository.isServiceConnected.value,
            isNotificationListenerActive = JarvisNotificationListenerService.isConnected.value,
            isOverlayPermissionGranted = permissionEngine.isOverlayPermissionActive(),
            isIgnoringBatteryOptimizations = permissionEngine.isIgnoringBatteryOptimizations()
        )
    )
    val liveState: StateFlow<LiveDeviceState> = _liveState.asStateFlow()

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                updateBatteryAndSystemState(intent)
            }
        }
    }

    init {
        try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val sticky = context.registerReceiver(batteryReceiver, filter)
            if (sticky != null) updateBatteryAndSystemState(sticky)
        } catch (e: Exception) {
            Log.w(TAG, "Error registering battery receiver", e)
        }
    }

    private fun updateBatteryAndSystemState(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 50
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isScreenOn = powerManager?.isInteractive ?: true

        val (isNetConnected, netType) = checkNetworkConnectivity()

        _liveState.value = _liveState.value.copy(
            currentForegroundPackage = AccessibilityStateRepository.currentAppPackage.value,
            currentActivityName = AccessibilityStateRepository.currentActivityName.value,
            isScreenOn = isScreenOn,
            batteryPercentage = pct,
            isCharging = isCharging,
            isNetworkConnected = isNetConnected,
            networkType = netType,
            isAccessibilityActive = AccessibilityStateRepository.isServiceConnected.value,
            isNotificationListenerActive = JarvisNotificationListenerService.isConnected.value,
            isOverlayPermissionGranted = permissionEngine.isOverlayPermissionActive(),
            isIgnoringBatteryOptimizations = permissionEngine.isIgnoringBatteryOptimizations(),
            timestamp = System.currentTimeMillis()
        )
    }

    private fun checkNetworkConnectivity(): Pair<Boolean, String> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return Pair(false, "NONE")
        val network = cm.activeNetwork ?: return Pair(false, "NONE")
        val caps = cm.getNetworkCapabilities(network) ?: return Pair(false, "NONE")

        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Pair(true, "WIFI")
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Pair(true, "CELLULAR")
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Pair(true, "ETHERNET")
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> Pair(true, "CONNECTED")
            else -> Pair(false, "NONE")
        }
    }

    /**
     * Checks whether an application is currently the active foreground app.
     */
    fun isAppInForeground(packageName: String): Boolean {
        val current = AccessibilityStateRepository.currentAppPackage.value
        return (current != null && current.equals(packageName, ignoreCase = true))
    }

    fun getCurrentForegroundPackage(): String? {
        return AccessibilityStateRepository.currentAppPackage.value
    }
}
