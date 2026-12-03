package ai.jarvis.app.device

import android.content.Context
import android.util.Log

enum class PreCheckDecision {
    PROCEED_EXECUTION,
    NO_ACTION_ALREADY_IN_STATE,
    UNSUPPORTED_OR_UNAVAILABLE,
    PERMISSION_MISSING
}

data class PreCheckResult(
    val decision: PreCheckDecision,
    val toolName: String,
    val requestedOutcome: String,
    val currentVerifiedState: Any?,
    val isRedundant: Boolean = false,
    val explanation: String = ""
)

/**
 * ActionPreChecker:
 * Inspects device hardware state before executing any tool.
 * Prevents redundant operations (e.g. turning on a flashlight that is already on),
 * validates prerequisites, and provides factual before/after context for natural Gemini replies.
 */
class ActionPreChecker(
    private val context: Context,
    private val deviceEngine: DeviceIntelligenceEngine = DeviceIntelligenceEngine.getInstance(context)
) {

    companion object {
        private const val TAG = "ActionPreChecker"
    }

    fun preCheckAction(toolName: String, arguments: Map<String, Any?>): PreCheckResult {
        return when (toolName) {
            "toggle_flashlight", "turn_on_flashlight" -> preCheckFlashlight(arguments)
            "toggle_bluetooth", "enable_bluetooth" -> preCheckBluetooth(arguments)
            "toggle_wifi", "enable_wifi" -> preCheckWifi(arguments)
            else -> PreCheckResult(
                decision = PreCheckDecision.PROCEED_EXECUTION,
                toolName = toolName,
                requestedOutcome = "EXECUTE",
                currentVerifiedState = null,
                isRedundant = false
            )
        }
    }

    private fun preCheckFlashlight(arguments: Map<String, Any?>): PreCheckResult {
        val requestedEnabled = arguments["enabled"]?.toString()?.toBooleanStrictOrNull()
            ?: (arguments["enabled"] as? Boolean)
            ?: true

        val currentTorch = deviceEngine.refreshTorchState()
        val isCurrentlyOn = currentTorch.value == true

        Log.d(TAG, "PreCheck Flashlight: requested=$requestedEnabled vs current=$isCurrentlyOn")

        return if (requestedEnabled && isCurrentlyOn) {
            PreCheckResult(
                decision = PreCheckDecision.NO_ACTION_ALREADY_IN_STATE,
                toolName = "toggle_flashlight",
                requestedOutcome = "Torch ON",
                currentVerifiedState = true,
                isRedundant = true,
                explanation = "Flashlight is already ON. No hardware state change needed."
            )
        } else if (!requestedEnabled && !isCurrentlyOn) {
            PreCheckResult(
                decision = PreCheckDecision.NO_ACTION_ALREADY_IN_STATE,
                toolName = "toggle_flashlight",
                requestedOutcome = "Torch OFF",
                currentVerifiedState = false,
                isRedundant = true,
                explanation = "Flashlight is already OFF. No hardware state change needed."
            )
        } else {
            PreCheckResult(
                decision = PreCheckDecision.PROCEED_EXECUTION,
                toolName = "toggle_flashlight",
                requestedOutcome = if (requestedEnabled) "Torch ON" else "Torch OFF",
                currentVerifiedState = isCurrentlyOn,
                isRedundant = false
            )
        }
    }

    private fun preCheckBluetooth(arguments: Map<String, Any?>): PreCheckResult {
        val requestedEnabled = arguments["enabled"]?.toString()?.toBooleanStrictOrNull()
            ?: (arguments["enabled"] as? Boolean)
            ?: true

        val btState = deviceEngine.refreshBluetoothState()
        if (btState.status == FeatureAvailabilityStatus.UNAVAILABLE) {
            return PreCheckResult(
                decision = PreCheckDecision.UNSUPPORTED_OR_UNAVAILABLE,
                toolName = "toggle_bluetooth",
                requestedOutcome = if (requestedEnabled) "Bluetooth ON" else "Bluetooth OFF",
                currentVerifiedState = null,
                isRedundant = false,
                explanation = "Bluetooth hardware is not available on this device."
            )
        }

        val isCurrentlyOn = btState.value == true
        return if (requestedEnabled && isCurrentlyOn) {
            PreCheckResult(
                decision = PreCheckDecision.NO_ACTION_ALREADY_IN_STATE,
                toolName = "toggle_bluetooth",
                requestedOutcome = "Bluetooth ON",
                currentVerifiedState = true,
                isRedundant = true,
                explanation = "Bluetooth is already enabled."
            )
        } else if (!requestedEnabled && !isCurrentlyOn) {
            PreCheckResult(
                decision = PreCheckDecision.NO_ACTION_ALREADY_IN_STATE,
                toolName = "toggle_bluetooth",
                requestedOutcome = "Bluetooth OFF",
                currentVerifiedState = false,
                isRedundant = true,
                explanation = "Bluetooth is already disabled."
            )
        } else {
            PreCheckResult(
                decision = PreCheckDecision.PROCEED_EXECUTION,
                toolName = "toggle_bluetooth",
                requestedOutcome = if (requestedEnabled) "Bluetooth ON" else "Bluetooth OFF",
                currentVerifiedState = isCurrentlyOn,
                isRedundant = false
            )
        }
    }

    private fun preCheckWifi(arguments: Map<String, Any?>): PreCheckResult {
        val requestedEnabled = arguments["enabled"]?.toString()?.toBooleanStrictOrNull()
            ?: (arguments["enabled"] as? Boolean)
            ?: true

        val wifiState = deviceEngine.refreshWifiState()
        val isCurrentlyOn = wifiState.value == true

        return if (requestedEnabled && isCurrentlyOn) {
            PreCheckResult(
                decision = PreCheckDecision.NO_ACTION_ALREADY_IN_STATE,
                toolName = "toggle_wifi",
                requestedOutcome = "Wi-Fi ON",
                currentVerifiedState = true,
                isRedundant = true,
                explanation = "Wi-Fi is already enabled."
            )
        } else if (!requestedEnabled && !isCurrentlyOn) {
            PreCheckResult(
                decision = PreCheckDecision.NO_ACTION_ALREADY_IN_STATE,
                toolName = "toggle_wifi",
                requestedOutcome = "Wi-Fi OFF",
                currentVerifiedState = false,
                isRedundant = true,
                explanation = "Wi-Fi is already disabled."
            )
        } else {
            PreCheckResult(
                decision = PreCheckDecision.PROCEED_EXECUTION,
                toolName = "toggle_wifi",
                requestedOutcome = if (requestedEnabled) "Wi-Fi ON" else "Wi-Fi OFF",
                currentVerifiedState = isCurrentlyOn,
                isRedundant = false
            )
        }
    }
}
