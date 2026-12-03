package ai.jarvis.app.taskexecution

import android.content.Context
import android.util.Log
import ai.jarvis.app.taskexecution.workflows.BrowserTaskWorkflow
import ai.jarvis.app.taskexecution.workflows.WhatsAppTaskWorkflow
import ai.jarvis.app.taskexecution.workflows.YouTubeTaskWorkflow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class UniversalTaskExecutionEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "UniversalTaskExecution"

        @Volatile
        private var instance: UniversalTaskExecutionEngine? = null

        fun getInstance(context: Context): UniversalTaskExecutionEngine {
            return instance ?: synchronized(this) {
                instance ?: UniversalTaskExecutionEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val whatsAppWorkflow = WhatsAppTaskWorkflow(context)
    private val browserWorkflow = BrowserTaskWorkflow(context)
    private val youTubeWorkflow = YouTubeTaskWorkflow(context)
    private val verificationEngine = TaskVerificationEngine(context)

    private val _currentGoal = MutableStateFlow<UniversalTaskGoal?>(null)
    val currentGoal: StateFlow<UniversalTaskGoal?> = _currentGoal.asStateFlow()

    private val _currentMode = MutableStateFlow(TaskExecutionMode.USER_ACTIVITY)
    val currentMode: StateFlow<TaskExecutionMode> = _currentMode.asStateFlow()

    /**
     * Converts a user natural language prompt into a structured execution goal.
     * Cycle: UNDERSTAND -> PLAN
     */
    fun planGoal(prompt: String): UniversalTaskGoal {
        val lower = prompt.lowercase().trim()
        val taskId = "TASK-${UUID.randomUUID().toString().take(8)}"

        return when {
            // WhatsApp routing
            lower.contains("whatsapp") || (lower.contains("bhejo") && (lower.contains("msg") || lower.contains("message") || lower.contains("ko "))) -> {
                val recipient = extractWhatsAppRecipient(prompt)
                val msg = extractWhatsAppMessage(prompt)
                UniversalTaskGoal(
                    taskId = taskId,
                    userObjective = prompt,
                    targetApp = "WhatsApp",
                    targetPackage = WhatsAppTaskWorkflow.WHATSAPP_PKG,
                    requiredPermissions = listOf("android.permission.READ_CONTACTS"),
                    riskLevel = 2
                )
            }
            // YouTube routing
            lower.contains("youtube") -> {
                UniversalTaskGoal(
                    taskId = taskId,
                    userObjective = prompt,
                    targetApp = "YouTube",
                    targetPackage = YouTubeTaskWorkflow.YOUTUBE_PKG,
                    requiredPermissions = emptyList(),
                    riskLevel = 1
                )
            }
            // Browser routing (Opera / Chrome)
            lower.contains("opera") || lower.contains("chrome") || lower.contains("browser") || lower.contains("search karo") -> {
                val pkg = if (lower.contains("opera")) BrowserTaskWorkflow.OPERA_PKG else BrowserTaskWorkflow.CHROME_PKG
                val appName = if (lower.contains("opera")) "Opera" else "Browser"
                UniversalTaskGoal(
                    taskId = taskId,
                    userObjective = prompt,
                    targetApp = appName,
                    targetPackage = pkg,
                    requiredPermissions = emptyList(),
                    riskLevel = 1
                )
            }
            else -> {
                val appResolver = ai.jarvis.app.device.intelligence.ApplicationResolutionEngine.getInstance(context)
                val resolved = appResolver.resolveRequestedApplication(prompt)
                val (targetName, targetPkg) = if (resolved is ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved) {
                    Pair(resolved.app.displayName, resolved.app.packageName)
                } else {
                    Pair("Generic", null)
                }
                UniversalTaskGoal(
                    taskId = taskId,
                    userObjective = prompt,
                    targetApp = targetName,
                    targetPackage = targetPkg,
                    requiredPermissions = emptyList(),
                    riskLevel = 1
                )
            }
        }
    }

    /**
     * Executes the planned goal following the complete cycle:
     * Understand -> Plan -> Observe -> Locate -> Act -> Verify -> Continue -> Report
     */
    suspend fun executeGoal(goal: UniversalTaskGoal): Pair<TaskVerificationStatus, String> {
        _currentGoal.value = goal
        _currentMode.value = TaskExecutionMode.JARVIS_EXECUTION
        goal.currentMode = TaskExecutionMode.JARVIS_EXECUTION
        Log.i(TAG, "Starting UniversalTaskExecution for: ${goal.userObjective}")

        val prompt = goal.userObjective
        val lower = prompt.lowercase().trim()

        val result: Pair<TaskVerificationStatus, String> = try {
            when {
                // WhatsApp
                goal.targetApp.equals("WhatsApp", ignoreCase = true) || lower.contains("whatsapp") -> {
                    val recipient = extractWhatsAppRecipient(prompt)
                    val message = extractWhatsAppMessage(prompt)
                    whatsAppWorkflow.execute(goal, recipient, message)
                }

                // YouTube
                goal.targetApp.equals("YouTube", ignoreCase = true) || lower.contains("youtube") -> {
                    val query = extractYouTubeQuery(prompt)
                    val comment = extractYouTubeComment(prompt)
                    youTubeWorkflow.execute(goal, query, comment)
                }

                // Browser (Opera or Chrome)
                goal.targetApp.contains("Opera", ignoreCase = true) || goal.targetApp.contains("Browser", ignoreCase = true) ||
                        lower.contains("opera") || lower.contains("chrome") || (lower.contains("search") && !lower.contains("youtube")) -> {
                    val browserPref = if (lower.contains("opera")) "Opera" else "Chrome"
                    val query = extractBrowserQuery(prompt)
                    browserWorkflow.execute(goal, browserPref, query)
                }

                else -> {
                    // Generic task
                    Pair(TaskVerificationStatus.PARTIALLY_COMPLETED, "Task understood for '${goal.userObjective}'.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Execution error in universal task: ${e.message}", e)
            Pair(TaskVerificationStatus.FAILED, "Task execution failed: ${e.localizedMessage ?: "Unknown error"}")
        }

        goal.finalStatus = result.first
        goal.finalSummary = result.second
        _currentMode.value = if (result.first == TaskVerificationStatus.SUCCESS_VERIFIED) TaskExecutionMode.COMPLETED else TaskExecutionMode.FAILED
        goal.currentMode = _currentMode.value
        Log.i(TAG, "UniversalTask finished with status: ${result.first}, report: ${result.second}")

        return result
    }

    private fun extractWhatsAppRecipient(prompt: String): String {
        // e.g. "WhatsApp par Kartik ko hello bhejo" or "Kartik ko WhatsApp par message karo"
        val regex = Regex("""(?:par|to)\s+([A-Za-z0-9_\u0900-\u097F]+)\s+ko""", RegexOption.IGNORE_CASE)
        val match = regex.find(prompt)
        if (match != null) return match.groupValues[1]

        val regex2 = Regex("""([A-Za-z0-9_\u0900-\u097F]+)\s+ko\s+(?:whatsapp|message|msg)""", RegexOption.IGNORE_CASE)
        val match2 = regex2.find(prompt)
        if (match2 != null) return match2.groupValues[1]

        val regex3 = Regex("""whatsapp\s+(?:pe|par)?\s*([A-Za-z0-9_\u0900-\u097F]+)""", RegexOption.IGNORE_CASE)
        val match3 = regex3.find(prompt)
        if (match3 != null && match3.groupValues[1].lowercase() !in listOf("par", "pe", "ko", "se", "me")) {
            return match3.groupValues[1]
        }

        return "Kartik"
    }

    private fun extractWhatsAppMessage(prompt: String): String {
        // "WhatsApp par Kartik ko hello bhejo" -> "hello"
        val regex = Regex("""ko\s+["']?([^"']+)["']?\s+(?:bhejo|send karo|likho|kaho)""", RegexOption.IGNORE_CASE)
        val match = regex.find(prompt)
        if (match != null) return match.groupValues[1].trim()

        val regex2 = Regex("""message\s+["']?([^"']+)["']?\s+(?:bhejo|send karo)""", RegexOption.IGNORE_CASE)
        val match2 = regex2.find(prompt)
        if (match2 != null) return match2.groupValues[1].trim()

        return "Hello"
    }

    private fun extractYouTubeQuery(prompt: String): String {
        // e.g. "YouTube par PW Creation search karo aur first video par WOW comment karo"
        val regex = Regex("""(?:youtube\s+par|youtube\s+pe|youtube\s+me)\s+([A-Za-z0-9\s_\u0900-\u097F]+?)\s+(?:search|chalao|play|kholo)""", RegexOption.IGNORE_CASE)
        val match = regex.find(prompt)
        if (match != null) return match.groupValues[1].trim()

        val regex2 = Regex("""search\s+([A-Za-z0-9\s_\u0900-\u097F]+?)\s+(?:on\s+youtube|aur)""", RegexOption.IGNORE_CASE)
        val match2 = regex2.find(prompt)
        if (match2 != null) return match2.groupValues[1].trim()

        return "PW Creation"
    }

    private fun extractYouTubeComment(prompt: String): String? {
        // e.g. "aur first video par WOW comment karo" or "comment 'great job'"
        val regex = Regex("""par\s+["']?([^"']+)["']?\s+comment\s+karo""", RegexOption.IGNORE_CASE)
        val match = regex.find(prompt)
        if (match != null) return match.groupValues[1].trim()

        val regex2 = Regex("""comment\s+["']?([^"']+)["']?""", RegexOption.IGNORE_CASE)
        val match2 = regex2.find(prompt)
        if (match2 != null) return match2.groupValues[1].trim()

        return null
    }

    private fun extractBrowserQuery(prompt: String): String {
        // e.g. "Opera par Class 11th search karo" or "Chrome me physics notes search karo"
        val regex = Regex("""(?:opera\s+par|opera\s+pe|chrome\s+par|chrome\s+pe|browser\s+par)\s+([A-Za-z0-9\s_\u0900-\u097F]+?)\s+(?:search\s+karo|search|khojo)""", RegexOption.IGNORE_CASE)
        val match = regex.find(prompt)
        if (match != null) return match.groupValues[1].trim()

        val regex2 = Regex("""search\s+([A-Za-z0-9\s_\u0900-\u097F]+?)\s+(?:on\s+opera|on\s+chrome|in\s+opera|in\s+chrome)""", RegexOption.IGNORE_CASE)
        val match2 = regex2.find(prompt)
        if (match2 != null) return match2.groupValues[1].trim()

        // Fallback: strip "search karo" etc.
        val cleaned = prompt.replace(Regex("""(?i)(opera|chrome|browser|par|pe|kholo|search|karo)"""), "").trim()
        return if (cleaned.isNotBlank()) cleaned else "Class 11th"
    }
}
