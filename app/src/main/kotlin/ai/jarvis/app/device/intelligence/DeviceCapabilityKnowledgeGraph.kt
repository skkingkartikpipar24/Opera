package ai.jarvis.app.device.intelligence

import android.content.Context
import android.util.Log

/**
 * DeviceCapabilityKnowledgeGraph: Models semantic relationships between installed applications,
 * device capabilities, supported intents, permissions, and native execution methods.
 * Fulfills Section 5 of Step 13.11.
 */
class DeviceCapabilityKnowledgeGraph private constructor(private val context: Context) {

    companion object {
        private const val TAG = "DeviceCapabilityGraph"

        @Volatile
        private var instance: DeviceCapabilityKnowledgeGraph? = null

        fun getInstance(context: Context): DeviceCapabilityKnowledgeGraph {
            return instance ?: synchronized(this) {
                instance ?: DeviceCapabilityKnowledgeGraph(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appRegistry = DynamicApplicationRegistry.getInstance(context)
    private val capabilityNodes = mutableMapOf<String, DeviceCapabilityNode>()

    init {
        buildKnowledgeGraph()
    }

    fun buildKnowledgeGraph() {
        val apps = appRegistry.installedApps.value
        capabilityNodes.clear()

        // 1. Web Browsing & Search Capability
        val browserPackages = apps.filter { it.category == AppCategory.BROWSER }.map { it.packageName }
        capabilityNodes["web_browsing"] = DeviceCapabilityNode(
            capabilityId = "web_browsing",
            name = "Web Browsing & Search",
            description = "Navigate websites, view URLs, execute search queries on internet",
            category = AppCategory.BROWSER,
            supportingPackages = browserPackages,
            supportedIntents = listOf("android.intent.action.VIEW"),
            requiredPermissions = emptyList(),
            nativeExecutionMethod = "Intent(Intent.ACTION_VIEW, Uri.parse(url))"
        )

        // 2. Messaging & Chat Capability
        val messagingPackages = apps.filter { it.category == AppCategory.MESSAGING }.map { it.packageName }
        capabilityNodes["messaging"] = DeviceCapabilityNode(
            capabilityId = "messaging",
            name = "Instant Messaging & SMS",
            description = "Send messages, WhatsApp chats, text messages",
            category = AppCategory.MESSAGING,
            supportingPackages = messagingPackages,
            supportedIntents = listOf("android.intent.action.SENDTO", "android.intent.action.VIEW"),
            requiredPermissions = listOf("android.permission.READ_CONTACTS"),
            nativeExecutionMethod = "Accessibility UI Automation + Intent"
        )

        // 3. Media & Video Playback Capability
        val mediaPackages = apps.filter { it.category == AppCategory.MEDIA_PLAYER }.map { it.packageName }
        capabilityNodes["media_playback"] = DeviceCapabilityNode(
            capabilityId = "media_playback",
            name = "Media & Video Playback",
            description = "Stream music, search and play YouTube videos",
            category = AppCategory.MEDIA_PLAYER,
            supportingPackages = mediaPackages,
            supportedIntents = listOf("android.intent.action.VIEW", "android.media.action.MEDIA_PLAY_FROM_SEARCH"),
            requiredPermissions = emptyList(),
            nativeExecutionMethod = "Intent.ACTION_VIEW + Accessibility UI Navigation"
        )

        // 4. Video Editing & Content Creation
        val editorPackages = apps.filter { it.category == AppCategory.VIDEO_EDITOR }.map { it.packageName }
        capabilityNodes["video_editing"] = DeviceCapabilityNode(
            capabilityId = "video_editing",
            name = "Video & Media Editing",
            description = "Edit clips, trim videos, create content",
            category = AppCategory.VIDEO_EDITOR,
            supportingPackages = editorPackages,
            supportedIntents = listOf("android.intent.action.EDIT", "android.intent.action.VIEW"),
            requiredPermissions = listOf("android.permission.READ_MEDIA_VIDEO"),
            nativeExecutionMethod = "PackageManager.getLaunchIntentForPackage"
        )

        // 5. Coding & Terminal Development
        val codingPackages = apps.filter { it.category == AppCategory.CODING_DEV }.map { it.packageName }
        capabilityNodes["coding_development"] = DeviceCapabilityNode(
            capabilityId = "coding_development",
            name = "Coding & Development",
            description = "Programming, command-line terminal, code editing",
            category = AppCategory.CODING_DEV,
            supportingPackages = codingPackages,
            supportedIntents = emptyList(),
            requiredPermissions = emptyList(),
            nativeExecutionMethod = "PackageManager.getLaunchIntentForPackage"
        )

        // 6. Camera & Flashlight
        val cameraPackages = apps.filter { it.category == AppCategory.CAMERA }.map { it.packageName }
        capabilityNodes["camera_capture"] = DeviceCapabilityNode(
            capabilityId = "camera_capture",
            name = "Camera & Capture",
            description = "Take photos, record video, toggle flashlight",
            category = AppCategory.CAMERA,
            supportingPackages = cameraPackages,
            supportedIntents = listOf("android.media.action.IMAGE_CAPTURE", "android.media.action.VIDEO_CAPTURE"),
            requiredPermissions = listOf("android.permission.CAMERA"),
            nativeExecutionMethod = "CameraManager.setTorchMode / Intent.ACTION_IMAGE_CAPTURE"
        )

        // 7. System Settings
        capabilityNodes["system_settings"] = DeviceCapabilityNode(
            capabilityId = "system_settings",
            name = "Device & Network Settings",
            description = "Configure WiFi, Bluetooth, Sound, Display and App Details",
            category = AppCategory.SYSTEM_SETTINGS,
            supportingPackages = listOf("com.android.settings"),
            supportedIntents = listOf("android.settings.SETTINGS", "android.settings.WIFI_SETTINGS", "android.settings.BLUETOOTH_SETTINGS"),
            requiredPermissions = emptyList(),
            nativeExecutionMethod = "Intent(Settings.ACTION_*)"
        )

        Log.i(TAG, "DeviceCapabilityKnowledgeGraph initialized with ${capabilityNodes.size} capability nodes.")
    }

    fun getCapability(capabilityId: String): DeviceCapabilityNode? {
        return capabilityNodes[capabilityId]
    }

    fun getAllCapabilities(): List<DeviceCapabilityNode> {
        return capabilityNodes.values.toList()
    }

    fun findSupportingCapability(category: AppCategory): DeviceCapabilityNode? {
        return capabilityNodes.values.firstOrNull { it.category == category }
    }
}
