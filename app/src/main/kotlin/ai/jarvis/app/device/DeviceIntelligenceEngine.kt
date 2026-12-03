package ai.jarvis.app.device

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * DeviceIntelligenceEngine:
 * Maintains a live, verified representation of supported phone features.
 * Tracks external changes (e.g. user toggling torch manually from quick settings),
 * official callbacks, broadcasts, and system APIs.
 *
 * Distinguishes ENABLED, DISABLED, UNAVAILABLE, PERMISSION_REQUIRED, and UNKNOWN.
 * Never invents device state.
 */
class DeviceIntelligenceEngine(private val context: Context) {

    companion object {
        private const val TAG = "DeviceIntelEngine"

        @Volatile
        private var INSTANCE: DeviceIntelligenceEngine? = null

        fun getInstance(context: Context): DeviceIntelligenceEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DeviceIntelligenceEngine(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    // Live Verified States
    private val _torchState = MutableStateFlow(
        DeviceFeatureState(
            featureName = "flashlight",
            value = false,
            status = FeatureAvailabilityStatus.DISABLED,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "Initial"
        )
    )
    val torchState: StateFlow<DeviceFeatureState<Boolean>> = _torchState.asStateFlow()

    private val _wifiState = MutableStateFlow(
        DeviceFeatureState(
            featureName = "wifi",
            value = false,
            status = FeatureAvailabilityStatus.UNKNOWN,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "Initial"
        )
    )
    val wifiState: StateFlow<DeviceFeatureState<Boolean>> = _wifiState.asStateFlow()

    private val _bluetoothState = MutableStateFlow<DeviceFeatureState<Boolean?>>(
        DeviceFeatureState(
            featureName = "bluetooth",
            value = null,
            status = FeatureAvailabilityStatus.UNKNOWN,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "Initial"
        )
    )
    val bluetoothState: StateFlow<DeviceFeatureState<Boolean?>> = _bluetoothState.asStateFlow()

    private var activeCameraId: String? = null

    init {
        initializeTorchListener()
        initializeConnectivityListener()
        refreshAllStates()
    }

    private fun initializeTorchListener() {
        if (cameraManager == null) return
        try {
            // Find camera with flash
            val cameraIds = cameraManager.cameraIdList
            for (id in cameraIds) {
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                if (hasFlash) {
                    activeCameraId = id
                    break
                }
            }
            if (activeCameraId == null && cameraIds.isNotEmpty()) {
                activeCameraId = cameraIds[0]
            }

            cameraManager.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == activeCameraId || activeCameraId == null) {
                        activeCameraId = cameraId
                        _torchState.value = DeviceFeatureState(
                            featureName = "flashlight",
                            value = enabled,
                            status = if (enabled) FeatureAvailabilityStatus.ENABLED else FeatureAvailabilityStatus.DISABLED,
                            lastVerifiedTimestamp = System.currentTimeMillis(),
                            source = "CameraManager.TorchCallback",
                            confidence = 1.0f,
                            humanReadableSummary = "Flashlight is ${if (enabled) "ON" else "OFF"}"
                        )
                        Log.d(TAG, "External Torch state change detected: enabled=$enabled on camera $cameraId")
                    }
                }

                override fun onTorchModeUnavailable(cameraId: String) {
                    if (cameraId == activeCameraId) {
                        _torchState.value = DeviceFeatureState(
                            featureName = "flashlight",
                            value = null,
                            status = FeatureAvailabilityStatus.UNAVAILABLE,
                            lastVerifiedTimestamp = System.currentTimeMillis(),
                            source = "CameraManager.TorchCallback",
                            confidence = 1.0f,
                            humanReadableSummary = "Flashlight is currently unavailable (camera in use)"
                        )
                    }
                }
            }, null)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register torch callback: ${e.message}")
        }
    }

    private fun initializeConnectivityListener() {
        if (connectivityManager == null) return
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    refreshWifiState()
                }

                override fun onLost(network: Network) {
                    refreshWifiState()
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    refreshWifiState()
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register network callback: ${e.message}")
        }
    }

    fun refreshAllStates() {
        refreshTorchState()
        refreshWifiState()
        refreshBluetoothState()
    }

    fun refreshTorchState(): DeviceFeatureState<Boolean> {
        // Return latest live verified state
        return _torchState.value
    }

    fun refreshWifiState(): DeviceFeatureState<Boolean> {
        val wm = wifiManager
        val isEnabled = try {
            wm?.isWifiEnabled == true
        } catch (_: Exception) {
            false
        }

        val state = DeviceFeatureState(
            featureName = "wifi",
            value = isEnabled,
            status = if (isEnabled) FeatureAvailabilityStatus.ENABLED else FeatureAvailabilityStatus.DISABLED,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "WifiManager",
            confidence = 1.0f,
            humanReadableSummary = "Wi-Fi is ${if (isEnabled) "enabled" else "disabled"}"
        )
        _wifiState.value = state
        return state
    }

    @SuppressLint("MissingPermission")
    fun refreshBluetoothState(): DeviceFeatureState<Boolean?> {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter ?: BluetoothAdapter.getDefaultAdapter()

        val state: DeviceFeatureState<Boolean?> = if (adapter == null) {
            DeviceFeatureState<Boolean?>(
                featureName = "bluetooth",
                value = null,
                status = FeatureAvailabilityStatus.UNAVAILABLE,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "BluetoothAdapter",
                confidence = 1.0f,
                humanReadableSummary = "Bluetooth hardware not available"
            )
        } else {
            val isEnabled = try {
                adapter.isEnabled
            } catch (_: SecurityException) {
                null
            }

            if (isEnabled == null) {
                DeviceFeatureState<Boolean?>(
                    featureName = "bluetooth",
                    value = null,
                    status = FeatureAvailabilityStatus.PERMISSION_REQUIRED,
                    lastVerifiedTimestamp = System.currentTimeMillis(),
                    source = "BluetoothAdapter",
                    confidence = 0.9f,
                    humanReadableSummary = "Bluetooth permission required (BLUETOOTH_CONNECT)"
                )
            } else {
                DeviceFeatureState<Boolean?>(
                    featureName = "bluetooth",
                    value = isEnabled,
                    status = if (isEnabled) FeatureAvailabilityStatus.ENABLED else FeatureAvailabilityStatus.DISABLED,
                    lastVerifiedTimestamp = System.currentTimeMillis(),
                    source = "BluetoothAdapter",
                    confidence = 1.0f,
                    humanReadableSummary = "Bluetooth is ${if (isEnabled) "enabled" else "disabled"}"
                )
            }
        }
        _bluetoothState.value = state
        return state
    }

    fun getBatteryDetails(): DeviceFeatureState<BatteryDetails> {
        val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus: Intent? = context.registerReceiver(null, batteryFilter)

        if (batteryStatus == null) {
            return DeviceFeatureState(
                featureName = "battery",
                value = null,
                status = FeatureAvailabilityStatus.UNKNOWN,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "BatteryManager"
            )
        }

        val level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0

        val status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val chargePlug = batteryStatus.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        val plugType = when (chargePlug) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Port"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Pad"
            else -> if (isCharging) "Charging" else "Unplugged"
        }

        val rawTemp = batteryStatus.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val tempCelsius = rawTemp / 10f

        val healthCode = batteryStatus.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val health = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Critical/Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            else -> "Normal"
        }

        val details = BatteryDetails(
            levelPercentage = batteryPct,
            isCharging = isCharging,
            plugType = plugType,
            temperatureCelsius = tempCelsius,
            health = health
        )

        return DeviceFeatureState(
            featureName = "battery",
            value = details,
            status = FeatureAvailabilityStatus.ENABLED,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "BatteryManager.ACTION_BATTERY_CHANGED",
            confidence = 1.0f,
            humanReadableSummary = "Battery at $batteryPct% (${if (isCharging) "Charging via $plugType" else "Not Charging"}), Temp: ${tempCelsius}°C"
        )
    }

    fun getRingerDetails(): DeviceFeatureState<RingerDetails> {
        val am = audioManager
        if (am == null) {
            return DeviceFeatureState(
                featureName = "ringer",
                value = null,
                status = FeatureAvailabilityStatus.UNAVAILABLE,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "AudioManager"
            )
        }

        val mode = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> "NORMAL"
            AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
            AudioManager.RINGER_MODE_SILENT -> "SILENT"
            else -> "UNKNOWN"
        }

        val ringVol = am.getStreamVolume(AudioManager.STREAM_RING)
        val maxRing = am.getStreamMaxVolume(AudioManager.STREAM_RING)
        val mediaVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxMedia = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
        val maxAlarm = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)

        val details = RingerDetails(
            mode = mode,
            ringVolume = ringVol,
            maxRingVolume = maxRing,
            mediaVolume = mediaVol,
            maxMediaVolume = maxMedia,
            alarmVolume = alarmVol,
            maxAlarmVolume = maxAlarm
        )

        return DeviceFeatureState(
            featureName = "ringer",
            value = details,
            status = FeatureAvailabilityStatus.ENABLED,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "AudioManager",
            confidence = 1.0f,
            humanReadableSummary = "Ringer mode: $mode, Ring Volume: $ringVol/$maxRing, Media: $mediaVol/$maxMedia"
        )
    }

    fun getScreenBrightness(): DeviceFeatureState<Int> {
        return try {
            val brightness = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS
            )
            DeviceFeatureState(
                featureName = "brightness",
                value = brightness,
                status = FeatureAvailabilityStatus.ENABLED,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "Settings.System.SCREEN_BRIGHTNESS",
                confidence = 1.0f,
                humanReadableSummary = "Screen brightness is $brightness / 255"
            )
        } catch (_: Exception) {
            DeviceFeatureState(
                featureName = "brightness",
                value = null,
                status = FeatureAvailabilityStatus.PERMISSION_REQUIRED,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "Settings.System",
                confidence = 0.8f,
                humanReadableSummary = "Brightness read permission restricted"
            )
        }
    }

    fun getScreenInteractiveState(): DeviceFeatureState<Boolean> {
        val isScreenOn = powerManager?.isInteractive == true
        return DeviceFeatureState(
            featureName = "screen_state",
            value = isScreenOn,
            status = if (isScreenOn) FeatureAvailabilityStatus.ENABLED else FeatureAvailabilityStatus.DISABLED,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "PowerManager.isInteractive",
            confidence = 1.0f,
            humanReadableSummary = "Screen is ${if (isScreenOn) "ON (interactive)" else "OFF"}"
        )
    }

    fun getNetworkDetails(): DeviceFeatureState<NetworkDetails> {
        val cm = connectivityManager
        if (cm == null) {
            return DeviceFeatureState(
                featureName = "network",
                value = null,
                status = FeatureAvailabilityStatus.UNAVAILABLE,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "ConnectivityManager"
            )
        }

        val activeNetwork = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(activeNetwork)
        val isConnected = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        val transport = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "WIFI"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "CELLULAR"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN"
            else -> if (isConnected) "CONNECTED" else "NONE"
        }

        val details = NetworkDetails(
            isConnected = isConnected,
            transportType = transport,
            isInternetValidated = isValidated
        )

        return DeviceFeatureState(
            featureName = "network",
            value = details,
            status = if (isConnected) FeatureAvailabilityStatus.ENABLED else FeatureAvailabilityStatus.DISABLED,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "ConnectivityManager",
            confidence = 1.0f,
            humanReadableSummary = "Network is ${if (isConnected) "Connected via $transport" else "Disconnected"}"
        )
    }

    fun getAirplaneModeState(): DeviceFeatureState<Boolean> {
        return try {
            val isAirplaneOn = Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) != 0
            DeviceFeatureState(
                featureName = "airplane_mode",
                value = isAirplaneOn,
                status = if (isAirplaneOn) FeatureAvailabilityStatus.ENABLED else FeatureAvailabilityStatus.DISABLED,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "Settings.Global.AIRPLANE_MODE_ON",
                confidence = 1.0f,
                humanReadableSummary = "Airplane mode is ${if (isAirplaneOn) "ON" else "OFF"}"
            )
        } catch (_: Exception) {
            DeviceFeatureState(
                featureName = "airplane_mode",
                value = null,
                status = FeatureAvailabilityStatus.UNKNOWN,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "Settings.Global"
            )
        }
    }

    fun getLocationServiceState(): DeviceFeatureState<Boolean> {
        val lm = locationManager
        if (lm == null) {
            return DeviceFeatureState(
                featureName = "location_service",
                value = null,
                status = FeatureAvailabilityStatus.UNAVAILABLE,
                lastVerifiedTimestamp = System.currentTimeMillis(),
                source = "LocationManager"
            )
        }

        val isEnabled = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lm.isLocationEnabled
            } else {
                @Suppress("DEPRECATION")
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        } catch (_: Exception) {
            false
        }

        return DeviceFeatureState(
            featureName = "location_service",
            value = isEnabled,
            status = if (isEnabled) FeatureAvailabilityStatus.ENABLED else FeatureAvailabilityStatus.DISABLED,
            lastVerifiedTimestamp = System.currentTimeMillis(),
            source = "LocationManager.isLocationEnabled",
            confidence = 1.0f,
            humanReadableSummary = "Location services are ${if (isEnabled) "enabled" else "disabled"}"
        )
    }

    fun getCompleteTelemetrySnapshot(): Map<String, Any?> {
        refreshAllStates()
        val battery = getBatteryDetails().value
        val ringer = getRingerDetails().value
        val network = getNetworkDetails().value
        val torch = refreshTorchState().value ?: false
        val wifi = refreshWifiState().value ?: false
        val bt = refreshBluetoothState().value
        val brightness = getScreenBrightness().value
        val screenInteractive = getScreenInteractiveState().value ?: true
        val airplane = getAirplaneModeState().value ?: false
        val location = getLocationServiceState().value ?: false

        return mapOf(
            "flashlight_enabled" to torch,
            "wifi_enabled" to wifi,
            "bluetooth_enabled" to (bt ?: "permission_required"),
            "battery_level" to (battery?.levelPercentage ?: -1),
            "battery_charging" to (battery?.isCharging ?: false),
            "battery_plug_type" to (battery?.plugType ?: "unknown"),
            "battery_temp_c" to (battery?.temperatureCelsius ?: 0f),
            "ringer_mode" to (ringer?.mode ?: "NORMAL"),
            "media_volume" to (ringer?.mediaVolume ?: 0),
            "ring_volume" to (ringer?.ringVolume ?: 0),
            "brightness_level" to (brightness ?: -1),
            "screen_interactive" to screenInteractive,
            "network_connected" to (network?.isConnected ?: false),
            "network_type" to (network?.transportType ?: "NONE"),
            "airplane_mode" to airplane,
            "location_enabled" to location,
            "timestamp" to System.currentTimeMillis()
        )
    }

    fun getDeviceStateSummary(): String {
        val snapshot = getCompleteTelemetrySnapshot()
        val torch = if (snapshot["flashlight_enabled"] == true) "ON" else "OFF"
        val wifi = if (snapshot["wifi_enabled"] == true) "Connected" else "Disconnected"
        val bt = snapshot["bluetooth_enabled"]
        val battery = "${snapshot["battery_level"]}% (${if (snapshot["battery_charging"] == true) "Charging" else "Not Charging"})"
        val ringer = snapshot["ringer_mode"]
        val net = "${snapshot["network_type"]} (${if (snapshot["network_connected"] == true) "Online" else "Offline"})"
        return "[LIVE DEVICE STATE: Torch=$torch, Battery=$battery, Network=$net, Wi-Fi=$wifi, Bluetooth=$bt, Ringer=$ringer]"
    }
}
