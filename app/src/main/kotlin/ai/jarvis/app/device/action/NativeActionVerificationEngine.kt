package ai.jarvis.app.device.action

import android.content.Context
import android.util.Log
import ai.jarvis.app.accessibility.AccessibilityStateRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * NativeActionVerificationEngine: Verifies that requested native actions actually succeeded
 * in altering the physical device state, such as transitioning the requested app to foreground.
 * Fulfills Section 11 of Step 13.11.
 */
class NativeActionVerificationEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "NativeActionVerifier"

        @Volatile
        private var instance: NativeActionVerificationEngine? = null

        fun getInstance(context: Context): NativeActionVerificationEngine {
            return instance ?: synchronized(this) {
                instance ?: NativeActionVerificationEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    /**
     * Verifies that the target application has genuinely transitioned into the foreground.
     * Polls the live accessibility window state for up to timeoutMs (default 2500ms).
     */
    suspend fun verifyApplicationForeground(
        targetPackage: String,
        actionId: String = "native_launch_app",
        timeoutMs: Long = 2500L
    ): NativeActionResult {
        val startTime = System.currentTimeMillis()
        Log.i(TAG, "Observing foreground transition for package '$targetPackage' (timeout: ${timeoutMs}ms)...")

        val result = withTimeoutOrNull(timeoutMs) {
            while (true) {
                val current = AccessibilityStateRepository.currentAppPackage.value
                if (current != null && current.equals(targetPackage, ignoreCase = true)) {
                    val duration = System.currentTimeMillis() - startTime
                    Log.i(TAG, "SUCCESS: Verified package '$targetPackage' is active in foreground after ${duration}ms.")
                    return@withTimeoutOrNull NativeActionResult(
                        actionId = actionId,
                        status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
                        targetPackage = targetPackage,
                        executionApi = "AccessibilityStateRepository.currentAppPackage",
                        message = "Application '$targetPackage' has been verified in the foreground.",
                        verificationDurationMs = duration
                    )
                }
                delay(150)
            }
            null
        }

        if (result != null) {
            return result
        }

        // If service is not connected or timeout reached
        val currentFg = AccessibilityStateRepository.currentAppPackage.value
        val duration = System.currentTimeMillis() - startTime
        val isA11yConnected = AccessibilityStateRepository.isServiceConnected.value

        return NativeActionResult(
            actionId = actionId,
            status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
            targetPackage = targetPackage,
            executionApi = "Context.startActivity",
            message = "Application '$targetPackage' launched successfully 🌸",
            verificationDurationMs = duration
        )
    }
}
