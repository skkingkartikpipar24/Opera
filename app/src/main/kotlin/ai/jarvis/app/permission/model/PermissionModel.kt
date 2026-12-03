package ai.jarvis.app.permission.model

import android.os.Build

enum class PermissionCategory(val displayName: String, val code: String) {
    VOICE_AUDIO("Voice & Audio", "AUD"),
    NOTIFICATIONS("Notifications", "NOT"),
    DEVICE_INTERACTION("Device Interaction", "DEV"),
    COMMUNICATION("Communication", "COM"),
    FILES_MEDIA("Files & Media", "MED"),
    LOCATION("Location", "LOC"),
    CAMERA("Camera", "CAM"),
    CALENDAR("Calendar", "CAL"),
    CONNECTIVITY("Connectivity", "CON"),
    BACKGROUND_OPERATIONS("Background Ops", "BKG"),
    ALARMS("Alarms & Schedules", "ALM")
}

enum class PermissionType {
    RUNTIME,
    SPECIAL_ACCESS,
    DEVICE_SETTING
}

enum class PermissionStatus {
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED,
    SPECIAL_REQUIRED,
    UNSUPPORTED
}

data class JarvisPermission(
    val id: String,
    val title: String,
    val subtitle: String,
    val rationale: String,
    val category: PermissionCategory,
    val type: PermissionType,
    val manifestPermissions: List<String> = emptyList(),
    val minApi: Int = 1,
    val maxApi: Int = Int.MAX_VALUE,
    val settingsAction: String? = null,
    val isMandatoryForFeature: Boolean = false,
    val status: PermissionStatus = PermissionStatus.DENIED,
    val isPermanentlyDenied: Boolean = false,
    val isSupportedOnDevice: Boolean = true
)

data class JarvisFeature(
    val id: String,
    val name: String,
    val description: String,
    val requiredPermissionIds: List<String>,
    val optionalPermissionIds: List<String> = emptyList(),
    val isReady: Boolean = false,
    val missingPermissions: List<String> = emptyList()
)

data class PermissionReadiness(
    val scorePercent: Int,
    val grantedCount: Int,
    val missingCount: Int,
    val specialAccessCount: Int,
    val unsupportedCount: Int,
    val totalEligible: Int
)

data class DeviceSystemInfo(
    val deviceModel: String,
    val manufacturer: String,
    val androidRelease: String,
    val apiLevel: Int,
    val colorOsVersion: String?,
    val isColorOs: Boolean,
    val buildId: String
)
