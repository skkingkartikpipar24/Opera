package ai.jarvis.app.device.action

/**
 * NativeActionRegistry: Central registry of modular, testable native Android actions.
 * Fulfills Section 8 of Step 13.11.
 */
object NativeActionRegistry {

    private val actionDefinitions = mutableMapOf<String, NativeActionDefinition>()

    init {
        registerDefaultActions()
    }

    private fun registerDefaultActions() {
        register(
            NativeActionDefinition(
                actionId = "native_launch_app",
                displayName = "Launch Application",
                description = "Launches an installed application using PackageManager launch intent.",
                requiredInputs = listOf("package_name"),
                requiredPermissions = emptyList(),
                executionApi = "PackageManager.getLaunchIntentForPackage + Context.startActivity",
                riskClassification = "LOW",
                expectedOutput = "Target application foregrounded and active",
                verificationMethod = "AccessibilityStateRepository foreground package transition observation",
                failureHandling = "Report uninstalled or disabled package state to user"
            )
        )

        register(
            NativeActionDefinition(
                actionId = "native_open_url",
                displayName = "Open Web URL",
                description = "Navigates to an HTTP/HTTPS URL in the default or specified web browser.",
                requiredInputs = listOf("url"),
                requiredPermissions = emptyList(),
                executionApi = "Intent(Intent.ACTION_VIEW, Uri.parse(url))",
                riskClassification = "LOW",
                expectedOutput = "Browser opened displaying requested web destination",
                verificationMethod = "Browser foreground package verification",
                failureHandling = "Fallback to generic web browser launcher"
            )
        )

        register(
            NativeActionDefinition(
                actionId = "native_share_content",
                displayName = "Share Content",
                description = "Shares text or media via Android native system Sharesheet.",
                requiredInputs = listOf("content"),
                requiredPermissions = emptyList(),
                executionApi = "Intent(Intent.ACTION_SEND) + Intent.createChooser",
                riskClassification = "LOW",
                expectedOutput = "Android Sharesheet displayed to user",
                verificationMethod = "Activity start confirmation",
                failureHandling = "Notify user of missing share target"
            )
        )

        register(
            NativeActionDefinition(
                actionId = "native_open_settings",
                displayName = "Open Android Settings",
                description = "Opens the Android system settings or granular configuration screens.",
                requiredInputs = emptyList(),
                requiredPermissions = emptyList(),
                executionApi = "Intent(Settings.ACTION_SETTINGS) or granular Settings actions",
                riskClassification = "LOW",
                expectedOutput = "Settings screen opened",
                verificationMethod = "Foreground package verification",
                failureHandling = "Fallback to main system settings screen"
            )
        )

        register(
            NativeActionDefinition(
                actionId = "native_toggle_flashlight",
                displayName = "Toggle Flashlight",
                description = "Directly turns device camera torch ON or OFF via CameraManager.",
                requiredInputs = listOf("enabled"),
                requiredPermissions = listOf("android.permission.CAMERA"),
                executionApi = "CameraManager.setTorchMode",
                riskClassification = "LOW",
                expectedOutput = "Torch hardware state toggled",
                verificationMethod = "TorchCallback state inspection",
                failureHandling = "Verify camera hardware availability and permission"
            )
        )

        register(
            NativeActionDefinition(
                actionId = "native_uninstall_app",
                displayName = "Uninstall Application",
                description = "Uninstalls an Android application package via ACTION_DELETE intent.",
                requiredInputs = listOf("package_name"),
                requiredPermissions = emptyList(),
                executionApi = "Intent(Intent.ACTION_DELETE, Uri.parse('package:' + packageName))",
                riskClassification = "MODERATE",
                expectedOutput = "Android system uninstall confirmation dialog displayed",
                verificationMethod = "Intent resolution confirmation",
                failureHandling = "Report invalid package name to user"
            )
        )
    }

    fun register(definition: NativeActionDefinition) {
        actionDefinitions[definition.actionId] = definition
    }

    fun getAction(actionId: String): NativeActionDefinition? {
        return actionDefinitions[actionId]
    }

    fun getAllActions(): List<NativeActionDefinition> {
        return actionDefinitions.values.toList()
    }
}
