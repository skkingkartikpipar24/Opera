package ai.jarvis.app.device

enum class FeatureAvailabilityStatus {
    ENABLED,
    DISABLED,
    UNAVAILABLE,
    PERMISSION_REQUIRED,
    UNKNOWN
}

data class DeviceFeatureState<T>(
    val featureName: String,
    val value: T?,
    val status: FeatureAvailabilityStatus,
    val lastVerifiedTimestamp: Long,
    val source: String,
    val confidence: Float = 1.0f,
    val humanReadableSummary: String = ""
)

data class BatteryDetails(
    val levelPercentage: Int,
    val isCharging: Boolean,
    val plugType: String, // "AC", "USB", "WIRELESS", "BATTERY"
    val temperatureCelsius: Float,
    val health: String
)

data class RingerDetails(
    val mode: String, // "NORMAL", "VIBRATE", "SILENT"
    val ringVolume: Int,
    val maxRingVolume: Int,
    val mediaVolume: Int,
    val maxMediaVolume: Int,
    val alarmVolume: Int,
    val maxAlarmVolume: Int
)

data class NetworkDetails(
    val isConnected: Boolean,
    val transportType: String, // "WIFI", "CELLULAR", "VPN", "NONE"
    val isInternetValidated: Boolean,
    val wifiSsid: String? = null
)
