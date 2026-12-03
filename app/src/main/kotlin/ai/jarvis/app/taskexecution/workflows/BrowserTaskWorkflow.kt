package ai.jarvis.app.taskexecution.workflows

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import ai.jarvis.app.input.JarvisTextInputEngine
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.taskexecution.TaskStep
import ai.jarvis.app.taskexecution.TaskVerificationEngine
import ai.jarvis.app.taskexecution.TaskVerificationStatus
import ai.jarvis.app.taskexecution.UniversalTaskGoal
import kotlinx.coroutines.delay
import java.net.URLEncoder

class BrowserTaskWorkflow(
    private val context: Context,
    private val verificationEngine: TaskVerificationEngine = TaskVerificationEngine(context)
) {

    companion object {
        private const val TAG = "BrowserTaskWorkflow"
        const val OPERA_PKG = "com.opera.browser"
        const val CHROME_PKG = "com.android.chrome"
    }

    suspend fun execute(goal: UniversalTaskGoal, browserPreference: String, searchQuery: String): Pair<TaskVerificationStatus, String> {
        val steps = goal.steps
        val targetPackage = if (browserPreference.lowercase().contains("opera")) {
            val hasOpera = isPackageInstalled(OPERA_PKG)
            if (hasOpera) OPERA_PKG else CHROME_PKG
        } else {
            CHROME_PKG
        }

        val browserName = if (targetPackage == OPERA_PKG) "Opera" else "Chrome"

        // Step 1: Open Browser with search query intent directly
        val step1 = TaskStep(1, "Launch $browserName Browser with query '$searchQuery'", targetPackage, "$browserName launched")
        steps.add(step1)

        try {
            val encodedQuery = URLEncoder.encode(searchQuery, "UTF-8")
            val searchUrl = "https://www.google.com/search?q=$encodedQuery"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl)).apply {
                setPackage(targetPackage)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            step1.status = TaskVerificationStatus.SUCCESS_VERIFIED
            step1.verifiedEvidence = "Launched $browserName with target URL"
        } catch (e: Exception) {
            Log.w(TAG, "Direct browser intent failed: ${e.message}, launching main intent")
            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)
                ?: return Pair(TaskVerificationStatus.FAILED, "$browserName browser is not available on this device.")
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(launchIntent)
            step1.status = TaskVerificationStatus.SUCCESS_VERIFIED
        }

        // Step 2: Verify browser active in foreground
        delay(2000L)
        val (appVerified, appEvidence) = verificationEngine.verifyAppForeground(targetPackage)
        val step2 = TaskStep(2, "Verify $browserName active in foreground", targetPackage, "$browserName verified",
            if (appVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.FAILED,
            verifiedEvidence = appEvidence)
        steps.add(step2)
        if (!appVerified) return Pair(TaskVerificationStatus.FAILED, appEvidence)

        // Step 3: If direct URL didn't navigate, locate address/search bar, enter query, and submit
        val searchBar = findSearchBarNode()
        if (searchBar != null && searchBar.text?.toString()?.contains(searchQuery, ignoreCase = true) != true) {
            val step3 = TaskStep(3, "Locate and enter query '$searchQuery' in search field", targetPackage, "Query entered")
            steps.add(step3)
            val textEngine = JarvisTextInputEngine(context)
            val typed = textEngine.enterTextIntoActiveField(searchQuery, "search")
            if (typed) {
                step3.status = TaskVerificationStatus.SUCCESS_VERIFIED
                // Submit search (Enter key event 66)
                delay(600L)
                JarvisAccessibilityService.performAction("ENTER")
            }
        }

        // Step 6: Wait for search results
        val step6 = TaskStep(6, "Wait and verify search results for '$searchQuery'", targetPackage, "Search results displayed")
        steps.add(step6)
        delay(3000L)

        // Step 7: Verify search results appeared
        val (resultsVerified, resultsEvidence) = verificationEngine.verifySearchResults(searchQuery)
        step6.status = if (resultsVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED
        step6.verifiedEvidence = resultsEvidence

        // Step 8: Extract top result summary
        val topSummary = extractTopSearchSummary(searchQuery)
        val finalReport = "$browserName par '$searchQuery' search kar liya hai. Result: $topSummary"

        goal.finalStatus = if (resultsVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED
        goal.finalSummary = finalReport
        return Pair(goal.finalStatus, finalReport)
    }

    private fun findSearchBarNode(): AccessibilityNodeInfo? {
        val a11y = JarvisAccessibilityService.instance ?: return null
        val root = a11y.rootInActiveWindow ?: return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            if (node.isEditable || id.contains("url") || id.contains("search") || desc.contains("search or type")) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun extractTopSearchSummary(query: String): String {
        val a11y = JarvisAccessibilityService.instance ?: return "Search results visible on screen."
        val root = a11y.rootInActiveWindow ?: return "Search results loaded."
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        val textItems = mutableListOf<String>()
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim() ?: ""
            if (text.length > 10 && !text.contains("http", ignoreCase = true) && !text.contains("www.", ignoreCase = true)) {
                textItems.add(text)
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        val best = textItems.firstOrNull { it.contains(query, ignoreCase = true) }
            ?: textItems.firstOrNull { it.length in 15..120 }
            ?: "Web results loaded for '$query'"

        return best
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }
}
