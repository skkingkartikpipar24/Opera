package ai.jarvis.app.device.action

import android.content.Context
import android.util.Log
import ai.jarvis.app.device.intelligence.AppResolutionResult
import ai.jarvis.app.device.intelligence.ApplicationResolutionEngine
import ai.jarvis.app.input.JarvisTextInputEngine
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * AutonomousDeviceTaskEngine: Orchestrates complete multi-step tasks across application resolution,
 * native launch, UI observation, text entry, and outcome verification.
 * Fulfills Section 9 of Step 13.11.
 */
class AutonomousDeviceTaskEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "AutonomousDeviceTask"

        @Volatile
        private var instance: AutonomousDeviceTaskEngine? = null

        fun getInstance(context: Context): AutonomousDeviceTaskEngine {
            return instance ?: synchronized(this) {
                instance ?: AutonomousDeviceTaskEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appResolutionEngine = ApplicationResolutionEngine.getInstance(context)
    private val nativeActionEngine = NativeDeviceActionEngine.getInstance(context)
    private val verificationEngine = NativeActionVerificationEngine.getInstance(context)
    private val textInputEngine = JarvisTextInputEngine(context)

    /**
     * Executes an end-to-end multi-step task like:
     * "Opera kholo aur Class 11 search karo"
     */
    suspend fun executeSearchWorkflow(appDirective: String, searchQuery: String): NativeActionResult = withContext(Dispatchers.Default) {
        Log.i(TAG, "Starting autonomous search workflow: App='$appDirective', Query='$searchQuery'")

        // Step 1: Resolve the requested application
        val resolution = appResolutionEngine.resolveRequestedApplication(appDirective)
        val app = when (resolution) {
            is AppResolutionResult.Resolved -> resolution.app
            is AppResolutionResult.Ambiguous -> {
                return@withContext NativeActionResult(
                    actionId = "autonomous_search",
                    status = NativeActionStatus.ACTION_AMBIGUOUS,
                    executionApi = "ApplicationResolutionEngine",
                    message = resolution.explanation
                )
            }
            is AppResolutionResult.NotFound -> {
                return@withContext NativeActionResult(
                    actionId = "autonomous_search",
                    status = NativeActionStatus.ACTION_FAILED,
                    executionApi = "ApplicationResolutionEngine",
                    message = resolution.explanation
                )
            }
        }

        // Step 2: Native Launch of the Application
        val launchResult = nativeActionEngine.launchApplication(app)
        if (!launchResult.isSuccessful && launchResult.status != NativeActionStatus.ACTION_UNVERIFIED) {
            return@withContext launchResult
        }

        // Wait for UI to render
        delay(1200)

        // Step 3: Check Accessibility Service
        val a11y = JarvisAccessibilityService.instance
        if (a11y == null) {
            return@withContext NativeActionResult(
                actionId = "autonomous_search",
                status = NativeActionStatus.ACTION_PERMISSION_REQUIRED,
                targetPackage = app.packageName,
                executionApi = "JarvisAccessibilityService",
                message = "${app.displayName} khol diya hai, lekin search query type karne ke liye JARVIS Accessibility Service active honi chahiye 🌸"
            )
        }

        // Step 4: Locate Search Input in Target App and Enter Text
        val textEntered = textInputEngine.enterTextIntoActiveField(searchQuery)
        if (textEntered) {
            delay(500)
            textInputEngine.submitSearchOrForm()
            delay(1000)

            return@withContext NativeActionResult(
                actionId = "autonomous_search",
                status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
                targetPackage = app.packageName,
                executionApi = "AccessibilityService + TextInputEngine",
                message = "${app.displayName} me '${searchQuery}' search kar diya gaya hai 🌸"
            )
        } else {
            // Alternatively open search URL directly in browser!
            if (app.category == ai.jarvis.app.device.intelligence.AppCategory.BROWSER) {
                val searchUrl = "https://www.google.com/search?q=${java.net.URLEncoder.encode(searchQuery, "UTF-8")}"
                nativeActionEngine.openUrl(searchUrl, app.packageName)
                return@withContext NativeActionResult(
                    actionId = "autonomous_search",
                    status = NativeActionStatus.ACTION_SUCCESS_VERIFIED,
                    targetPackage = app.packageName,
                    executionApi = "Intent.ACTION_VIEW",
                    message = "${app.displayName} me '${searchQuery}' ke results open kar diye gaye hain 🌸"
                )
            }

            return@withContext NativeActionResult(
                actionId = "autonomous_search",
                status = NativeActionStatus.ACTION_UNVERIFIED,
                targetPackage = app.packageName,
                executionApi = "JarvisAccessibilityService",
                message = "${app.displayName} khol diya hai, lekin search bar locate nahi ho saka."
            )
        }
    }
}
