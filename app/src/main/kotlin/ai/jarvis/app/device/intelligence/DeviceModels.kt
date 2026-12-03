package ai.jarvis.app.device.intelligence

/**
 * Standard categories for installed applications.
 */
enum class AppCategory(val displayName: String, val description: String) {
    BROWSER("Web Browser", "Internet and web browsing applications (Opera, Chrome, Brave, Firefox)"),
    MESSAGING("Messaging & Chat", "Text, chat and messaging applications (WhatsApp, Telegram, SMS, Messages)"),
    MEDIA_PLAYER("Media & Entertainment", "Video and music playback (YouTube, Spotify, Music Player)"),
    VIDEO_EDITOR("Video & Photo Editing", "Video creation, cutting, editing (CapCut, VN, InShot, KineMaster)"),
    CODING_DEV("Coding & Development", "Programming, terminals, code editors (Termux, Acode, GitHub)"),
    CAMERA("Camera & Capture", "Photo and video recording applications"),
    GALLERY("Gallery & Photos", "Photo and video management viewers"),
    SOCIAL("Social Media", "Social networking platforms (Instagram, Twitter/X, Facebook, Reddit)"),
    NAVIGATION("Maps & Navigation", "GPS and route guidance (Google Maps, Mappls)"),
    COMMUNICATION("Phone & Dialer", "Phone dialer and contacts calls"),
    UTILITY("Tools & Utilities", "Calculators, Clocks, File Managers, Voice Recorders"),
    SYSTEM_SETTINGS("System Settings", "Android and OEM device configuration"),
    GENERIC("Application", "General Android application")
}

/**
 * Metadata representation of an installed Android application.
 */
data class InstalledAppMetadata(
    val displayName: String,
    val packageName: String,
    val launchActivity: String?,
    val isSystemApp: Boolean,
    val isEnabled: Boolean,
    val versionName: String?,
    val versionCode: Long,
    val targetSdk: Int,
    val category: AppCategory,
    val aliases: Set<String>,
    val requestedPermissions: List<String>,
    var lastLaunchTimestamp: Long = 0L,
    var launchCount: Int = 0
)

/**
 * Result of resolving an application from user natural query.
 */
sealed class AppResolutionResult {
    data class Resolved(
        val app: InstalledAppMetadata,
        val matchedAlias: String,
        val confidence: Float,
        val isAlreadyForeground: Boolean = false
    ) : AppResolutionResult()

    data class Ambiguous(
        val query: String,
        val candidates: List<InstalledAppMetadata>,
        val explanation: String
    ) : AppResolutionResult()

    data class NotFound(
        val query: String,
        val explanation: String,
        val suggestedAlternatives: List<InstalledAppMetadata> = emptyList()
    ) : AppResolutionResult()
}

/**
 * Device hardware and operating system profile.
 */
data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val deviceName: String,
    val product: String,
    val androidVersion: String,
    val apiLevel: Int,
    val colorOsVersion: String?,
    val buildId: String,
    val isColorOs: Boolean,
    val totalMemoryBytes: Long,
    val availableMemoryBytes: Long,
    val internalStorageTotalBytes: Long,
    val internalStorageAvailableBytes: Long,
    val displayWidthPixels: Int,
    val displayHeightPixels: Int,
    val displayDensityDpi: Int,
    val supportedHardwareFeatures: List<String>,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Live dynamic state of the device.
 */
data class LiveDeviceState(
    val currentForegroundPackage: String?,
    val currentActivityName: String?,
    val isScreenOn: Boolean,
    val batteryPercentage: Int,
    val isCharging: Boolean,
    val isNetworkConnected: Boolean,
    val networkType: String,
    val isAccessibilityActive: Boolean,
    val isNotificationListenerActive: Boolean,
    val isOverlayPermissionGranted: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Device capability node in the knowledge graph.
 */
data class DeviceCapabilityNode(
    val capabilityId: String,
    val name: String,
    val description: String,
    val category: AppCategory,
    val supportingPackages: List<String>,
    val supportedIntents: List<String>,
    val requiredPermissions: List<String>,
    val nativeExecutionMethod: String
)
