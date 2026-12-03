package ai.jarvis.app.permission.repository

import android.Manifest
import android.os.Build
import ai.jarvis.app.permission.model.JarvisFeature
import ai.jarvis.app.permission.model.JarvisPermission
import ai.jarvis.app.permission.model.PermissionCategory
import ai.jarvis.app.permission.model.PermissionType

object PermissionRepository {

    fun getAllPermissions(): List<JarvisPermission> = listOf(
        // A. Voice & Audio
        JarvisPermission(
            id = "PERM_AUDIO",
            title = "Record Audio",
            subtitle = "Microphone hardware capture",
            rationale = "Allows JARVIS to listen to voice instructions, speech dictation, and conversational dialogue when activated.",
            category = PermissionCategory.VOICE_AUDIO,
            type = PermissionType.RUNTIME,
            manifestPermissions = listOf(Manifest.permission.RECORD_AUDIO),
            isMandatoryForFeature = true
        ),
        JarvisPermission(
            id = "PERM_FG_MIC",
            title = "Foreground Audio Service",
            subtitle = "Active voice service execution",
            rationale = "Required by Android 14+ to maintain the voice interface while running in the foreground with user notice.",
            category = PermissionCategory.VOICE_AUDIO,
            type = PermissionType.RUNTIME,
            minApi = 34,
            manifestPermissions = if (Build.VERSION.SDK_INT >= 34) {
                listOf(Manifest.permission.FOREGROUND_SERVICE_MICROPHONE)
            } else emptyList()
        ),

        // B. Notifications
        JarvisPermission(
            id = "PERM_POST_NOTIFICATIONS",
            title = "Post Notifications",
            subtitle = "System alerts & status indicators",
            rationale = "Enables JARVIS to display the persistent voice status bar and deliver priority system telemetry.",
            category = PermissionCategory.NOTIFICATIONS,
            type = PermissionType.RUNTIME,
            minApi = 33,
            manifestPermissions = if (Build.VERSION.SDK_INT >= 33) {
                listOf(Manifest.permission.POST_NOTIFICATIONS)
            } else emptyList(),
            isMandatoryForFeature = true
        ),
        JarvisPermission(
            id = "PERM_NOTIFICATION_LISTENER",
            title = "Notification Listener",
            subtitle = "Contextual notification intelligence",
            rationale = "Permits JARVIS to summarize incoming notifications, announce critical messages, and automate responses on your command.",
            category = PermissionCategory.NOTIFICATIONS,
            type = PermissionType.SPECIAL_ACCESS,
            settingsAction = "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
        ),

        // C. Device Interaction
        JarvisPermission(
            id = "PERM_ACCESSIBILITY",
            title = "Accessibility Automation",
            subtitle = "Assistive UI navigation & interaction",
            rationale = "Enables hands-free assistive actions across third-party applications on your explicit instruction.",
            category = PermissionCategory.DEVICE_INTERACTION,
            type = PermissionType.SPECIAL_ACCESS,
            settingsAction = "android.settings.ACCESSIBILITY_SETTINGS",
            isMandatoryForFeature = true
        ),
        JarvisPermission(
            id = "PERM_OVERLAY",
            title = "Display Over Other Apps",
            subtitle = "Floating HUD & conversational overlay",
            rationale = "Allows JARVIS to render a floating voice bubble or control overlay without leaving your active app.",
            category = PermissionCategory.DEVICE_INTERACTION,
            type = PermissionType.SPECIAL_ACCESS,
            settingsAction = "android.settings.action.MANAGE_OVERLAY_PERMISSION"
        ),

        // D. Communication
        JarvisPermission(
            id = "PERM_CONTACTS",
            title = "Read Contacts",
            subtitle = "Contact identification & lookup",
            rationale = "Enables resolving names when you instruct JARVIS to 'Call John' or check contact details.",
            category = PermissionCategory.COMMUNICATION,
            type = PermissionType.RUNTIME,
            manifestPermissions = listOf(Manifest.permission.READ_CONTACTS)
        ),
        JarvisPermission(
            id = "PERM_CALL_PHONE",
            title = "Phone Calls",
            subtitle = "Direct voice-dialing initiation",
            rationale = "Enables JARVIS to directly trigger outbound calls to approved contacts upon your voice confirmation.",
            category = PermissionCategory.COMMUNICATION,
            type = PermissionType.RUNTIME,
            manifestPermissions = listOf(Manifest.permission.CALL_PHONE)
        ),

        // E. Files & Media
        JarvisPermission(
            id = "PERM_MEDIA_IMAGES",
            title = "Read Media Images",
            subtitle = "Visual photo inspection",
            rationale = "Enables JARVIS to analyze local photos and screenshots upon request.",
            category = PermissionCategory.FILES_MEDIA,
            type = PermissionType.RUNTIME,
            minApi = 33,
            manifestPermissions = if (Build.VERSION.SDK_INT >= 33) {
                listOf(Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        ),
        JarvisPermission(
            id = "PERM_MEDIA_VIDEO",
            title = "Read Media Video",
            subtitle = "Video asset indexing",
            rationale = "Enables JARVIS to locate video files and multimedia assets when prompted.",
            category = PermissionCategory.FILES_MEDIA,
            type = PermissionType.RUNTIME,
            minApi = 33,
            manifestPermissions = if (Build.VERSION.SDK_INT >= 33) {
                listOf(Manifest.permission.READ_MEDIA_VIDEO)
            } else emptyList()
        ),
        JarvisPermission(
            id = "PERM_MEDIA_AUDIO",
            title = "Read Media Audio",
            subtitle = "Audio & voice memo library",
            rationale = "Enables JARVIS to index recorded audio notes and audio files.",
            category = PermissionCategory.FILES_MEDIA,
            type = PermissionType.RUNTIME,
            minApi = 33,
            manifestPermissions = if (Build.VERSION.SDK_INT >= 33) {
                listOf(Manifest.permission.READ_MEDIA_AUDIO)
            } else emptyList()
        ),

        // F. Location
        JarvisPermission(
            id = "PERM_LOCATION",
            title = "Device Location",
            subtitle = "Contextual weather & local queries",
            rationale = "Used to provide localized weather, navigation distance estimates, and geofenced reminders.",
            category = PermissionCategory.LOCATION,
            type = PermissionType.RUNTIME,
            manifestPermissions = listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        ),

        // G. Camera
        JarvisPermission(
            id = "PERM_CAMERA",
            title = "Camera Vision",
            subtitle = "Real-time visual processing",
            rationale = "Enables visual identification, document scanning, and QR / barcode recognition.",
            category = PermissionCategory.CAMERA,
            type = PermissionType.RUNTIME,
            manifestPermissions = listOf(Manifest.permission.CAMERA)
        ),

        // H. Calendar
        JarvisPermission(
            id = "PERM_CALENDAR",
            title = "Calendar Read & Write",
            subtitle = "Schedule & meeting orchestration",
            rationale = "Allows JARVIS to check agenda conflicts, create appointments, and notify you of upcoming meetings.",
            category = PermissionCategory.CALENDAR,
            type = PermissionType.RUNTIME,
            manifestPermissions = listOf(
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR
            )
        ),

        // I. Connectivity
        JarvisPermission(
            id = "PERM_BLUETOOTH",
            title = "Bluetooth Devices",
            subtitle = "Earphone & peripheral integration",
            rationale = "Detects connected Bluetooth headsets for hands-free audio routing.",
            category = PermissionCategory.CONNECTIVITY,
            type = PermissionType.RUNTIME,
            minApi = 31,
            manifestPermissions = if (Build.VERSION.SDK_INT >= 31) {
                listOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            } else emptyList()
        ),
        JarvisPermission(
            id = "PERM_NEARBY_WIFI",
            title = "Nearby Wi-Fi Devices",
            subtitle = "Local peer discovery",
            rationale = "Enables discovering local smart home devices on your local wireless network.",
            category = PermissionCategory.CONNECTIVITY,
            type = PermissionType.RUNTIME,
            minApi = 33,
            manifestPermissions = if (Build.VERSION.SDK_INT >= 33) {
                listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
            } else emptyList()
        ),

        // J. Background Operations
        JarvisPermission(
            id = "PERM_BATTERY_OPTIMIZATION",
            title = "Ignore Battery Optimization",
            subtitle = "Continuous background readiness",
            rationale = "Prevents ColorOS battery management from aggressively killing JARVIS background services.",
            category = PermissionCategory.BACKGROUND_OPERATIONS,
            type = PermissionType.SPECIAL_ACCESS,
            settingsAction = "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"
        ),

        // K. Alarms
        JarvisPermission(
            id = "PERM_EXACT_ALARM",
            title = "Schedule Exact Alarms",
            subtitle = "Precision timers and reminders",
            rationale = "Allows scheduling exact-second alarms and reminders without system drift.",
            category = PermissionCategory.ALARMS,
            type = PermissionType.SPECIAL_ACCESS,
            minApi = 31,
            settingsAction = "android.settings.REQUEST_SCHEDULE_EXACT_ALARM"
        )
    )

    fun getPlannedFeatures(): List<JarvisFeature> = listOf(
        JarvisFeature(
            id = "FEAT_VOICE_ASSISTANT",
            name = "Voice Core & Dictation",
            description = "Natural speech interaction and real-time audio analysis",
            requiredPermissionIds = listOf("PERM_AUDIO", "PERM_POST_NOTIFICATIONS"),
            optionalPermissionIds = listOf("PERM_BLUETOOTH", "PERM_FG_MIC")
        ),
        JarvisFeature(
            id = "FEAT_NOTIF_INTEL",
            name = "Notification Intelligence",
            description = "Smart notification summarization and critical alerts",
            requiredPermissionIds = listOf("PERM_NOTIFICATION_LISTENER", "PERM_POST_NOTIFICATIONS")
        ),
        JarvisFeature(
            id = "FEAT_UI_AUTOMATION",
            name = "Assistive UI Automation",
            description = "Hands-free on-screen actions and floating HUD interface",
            requiredPermissionIds = listOf("PERM_ACCESSIBILITY"),
            optionalPermissionIds = listOf("PERM_OVERLAY")
        ),
        JarvisFeature(
            id = "FEAT_COMMUNICATION",
            name = "Communication Suite",
            description = "Contact lookup and voice-assisted dialing",
            requiredPermissionIds = listOf("PERM_CONTACTS"),
            optionalPermissionIds = listOf("PERM_CALL_PHONE")
        ),
        JarvisFeature(
            id = "FEAT_MEDIA_TOOLS",
            name = "Media & Visual Intelligence",
            description = "Image processing, camera inspection, and media indexing",
            requiredPermissionIds = listOf("PERM_CAMERA", "PERM_MEDIA_IMAGES")
        ),
        JarvisFeature(
            id = "FEAT_LOCATION_AWARE",
            name = "Location-Aware Radar",
            description = "Geofenced reminders, navigation telemetry, and local weather",
            requiredPermissionIds = listOf("PERM_LOCATION")
        ),
        JarvisFeature(
            id = "FEAT_SCHEDULE_MASTER",
            name = "Schedule & Alarm Orchestration",
            description = "Exact timer scheduling and calendar event synchronization",
            requiredPermissionIds = listOf("PERM_CALENDAR", "PERM_EXACT_ALARM")
        ),
        JarvisFeature(
            id = "FEAT_BACKGROUND_RELIABILITY",
            name = "ColorOS Persistence",
            description = "Prevents aggressive task killing on OPPO / ColorOS",
            requiredPermissionIds = listOf("PERM_BATTERY_OPTIMIZATION")
        )
    )
}
