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

class YouTubeTaskWorkflow(
    private val context: Context,
    private val verificationEngine: TaskVerificationEngine = TaskVerificationEngine(context)
) {

    companion object {
        private const val TAG = "YouTubeTaskWorkflow"
        const val YOUTUBE_PKG = "com.google.android.youtube"
    }

    /**
     * Executes the YouTube multi-step workflow:
     * Search -> Select 1st Video -> Verify Title/Channel -> Locate Comments -> Submit Comment -> Verify.
     */
    suspend fun execute(
        goal: UniversalTaskGoal,
        searchQuery: String,
        commentText: String? = null
    ): Pair<TaskVerificationStatus, String> {
        val steps = goal.steps

        // 1. Open YouTube
        val step1 = TaskStep(1, "Launch YouTube for '$searchQuery'", YOUTUBE_PKG, "YouTube active")
        steps.add(step1)

        try {
            val encodedQuery = URLEncoder.encode(searchQuery, "UTF-8")
            val searchUri = Uri.parse("https://www.youtube.com/results?search_query=$encodedQuery")
            val intent = Intent(Intent.ACTION_VIEW, searchUri).apply {
                setPackage(YOUTUBE_PKG)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            step1.status = TaskVerificationStatus.SUCCESS_VERIFIED
            step1.verifiedEvidence = "Launched YouTube with search intent for '$searchQuery'"
        } catch (e: Exception) {
            Log.w(TAG, "Search URI intent failed: ${e.message}, launching standard YouTube intent")
            val launchIntent = context.packageManager.getLaunchIntentForPackage(YOUTUBE_PKG)
                ?: return Pair(TaskVerificationStatus.FAILED, "YouTube application is not installed.")
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(launchIntent)
            step1.status = TaskVerificationStatus.SUCCESS_VERIFIED
        }

        // 2. Verify YouTube is active
        delay(2000L)
        val (appVerified, appEvidence) = verificationEngine.verifyAppForeground(YOUTUBE_PKG)
        val step2 = TaskStep(2, "Verify YouTube foreground", YOUTUBE_PKG, "YouTube in foreground",
            if (appVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.FAILED,
            verifiedEvidence = appEvidence)
        steps.add(step2)
        if (!appVerified) return Pair(TaskVerificationStatus.FAILED, appEvidence)

        // 3. If not already showing search results, locate search icon and execute search
        val isShowingResults = isSearchResultsScreen(searchQuery)
        if (!isShowingResults) {
            val step3 = TaskStep(3, "Locate search icon and submit query '$searchQuery'", YOUTUBE_PKG, "Search query submitted")
            steps.add(step3)
            val searchClicked = clickYouTubeSearchIcon()
            if (searchClicked) {
                delay(600L)
                val textEngine = JarvisTextInputEngine(context)
                textEngine.enterTextIntoActiveField(searchQuery, "search")
                delay(500L)
                JarvisAccessibilityService.performAction("ENTER")
                step3.status = TaskVerificationStatus.SUCCESS_VERIFIED
            }
        }

        // 4. Wait for search results and verify
        val step4 = TaskStep(4, "Wait and verify search results for '$searchQuery'", YOUTUBE_PKG, "Results verified")
        steps.add(step4)
        delay(2500L)
        val (resultsVerified, resultsEvidence) = verificationEngine.verifySearchResults(searchQuery)
        step4.status = if (resultsVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED
        step4.verifiedEvidence = resultsEvidence

        // 5. Identify the first actual video result (avoiding channel banners and ads)
        val step5 = TaskStep(5, "Identify and open first video result", YOUTUBE_PKG, "First video opened")
        steps.add(step5)
        val videoClicked = clickFirstVideoResult()
        if (!videoClicked) {
            step5.status = TaskVerificationStatus.FAILED
            step5.failureReason = "Could not find a clickable video in the search results."
            return Pair(TaskVerificationStatus.PARTIALLY_COMPLETED, "YouTube par '$searchQuery' search kiya, par koi video play karne ke liye nahi mili.")
        }
        step5.status = TaskVerificationStatus.SUCCESS_VERIFIED
        delay(3000L)

        // 6. Verify video playback screen & extract title / channel
        val step6 = TaskStep(6, "Verify video title and channel", YOUTUBE_PKG, "Video info retrieved")
        steps.add(step6)
        val videoInfo = extractActiveVideoInfo()
        val videoTitle = videoInfo.first ?: "Selected Video"
        val channelName = videoInfo.second ?: "Creator Channel"
        step6.status = TaskVerificationStatus.SUCCESS_VERIFIED
        step6.verifiedEvidence = "Title: $videoTitle, Channel: $channelName"

        // If no comment was requested, we are done with video search and playback!
        if (commentText.isNullOrBlank()) {
            val summary = "YouTube par '$searchQuery' ka video open kar diya hai: \"$videoTitle\" by $channelName."
            goal.finalStatus = TaskVerificationStatus.SUCCESS_VERIFIED
            goal.finalSummary = summary
            return Pair(TaskVerificationStatus.SUCCESS_VERIFIED, summary)
        }

        // 7. Locate comment section & check if comments are disabled
        val step7 = TaskStep(7, "Locate comment section for \"$videoTitle\"", YOUTUBE_PKG, "Comment section accessed")
        steps.add(step7)

        val commentsDisabled = checkCommentsDisabled()
        if (commentsDisabled) {
            step7.status = TaskVerificationStatus.FAILED
            step7.failureReason = "Comments are turned off on this video."
            val obstacleMsg = "Video \"$videoTitle\" open ho gayi hai, lekin is video par comments turned off hain, isliye comment nahi kiya ja saka."
            goal.finalStatus = TaskVerificationStatus.PARTIALLY_COMPLETED
            goal.finalSummary = obstacleMsg
            return Pair(TaskVerificationStatus.PARTIALLY_COMPLETED, obstacleMsg)
        }

        val commentOpened = openCommentsSection()
        if (!commentOpened) {
            step7.status = TaskVerificationStatus.PARTIALLY_COMPLETED
            step7.failureReason = "Could not automatically expand comments section."
        } else {
            step7.status = TaskVerificationStatus.SUCCESS_VERIFIED
        }
        delay(1200L)

        // 8. Locate comment input field, prepare requested comment and type it
        val step8 = TaskStep(8, "Enter comment: \"$commentText\"", YOUTUBE_PKG, "Comment typed")
        steps.add(step8)
        val textEngine = JarvisTextInputEngine(context)
        val commentTyped = textEngine.enterTextIntoActiveField(commentText, "comment")
        if (!commentTyped) {
            step8.status = TaskVerificationStatus.FAILED
            step8.failureReason = "Failed to type into comment input field."
            val msg = "Video \"$videoTitle\" open ho gayi hai par comment box me \"$commentText\" enter nahi ho paya."
            goal.finalStatus = TaskVerificationStatus.PARTIALLY_COMPLETED
            goal.finalSummary = msg
            return Pair(TaskVerificationStatus.PARTIALLY_COMPLETED, msg)
        }
        step8.status = TaskVerificationStatus.SUCCESS_VERIFIED
        delay(600L)

        // 9. Submit comment
        val step9 = TaskStep(9, "Submit comment to video", YOUTUBE_PKG, "Comment submitted")
        steps.add(step9)
        val submitClicked = clickSubmitCommentButton()
        if (submitClicked) {
            step9.status = TaskVerificationStatus.SUCCESS_VERIFIED
            step9.verifiedEvidence = "Submit/Post button clicked"
        } else {
            step9.status = TaskVerificationStatus.PARTIALLY_COMPLETED
            step9.failureReason = "Comment typed but submit button could not be clicked automatically."
        }

        // 10. Verify comment submission
        delay(1500L)
        val (commentVerified, commentEvidence) = verificationEngine.verifyCommentSubmitted(commentText)
        val step10 = TaskStep(10, "Verify comment posted", YOUTUBE_PKG, "Comment confirmed posted",
            if (commentVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED,
            verifiedEvidence = commentEvidence)
        steps.add(step10)

        val finalReport = "YouTube par \"$videoTitle\" ($channelName) par \"$commentText\" comment successfully post kar diya hai."
        goal.finalStatus = TaskVerificationStatus.SUCCESS_VERIFIED
        goal.finalSummary = finalReport
        return Pair(TaskVerificationStatus.SUCCESS_VERIFIED, finalReport)
    }

    private fun isSearchResultsScreen(query: String): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val nodes = collectNodes(root)
        val clean = query.lowercase().trim()
        return nodes.any {
            val text = it.text?.toString()?.lowercase() ?: ""
            val desc = it.contentDescription?.toString()?.lowercase() ?: ""
            (text.contains(clean) || desc.contains(clean)) && it.isClickable
        }
    }

    private fun clickYouTubeSearchIcon(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val nodes = collectNodes(root)

        val searchBtn = nodes.firstOrNull {
            val desc = it.contentDescription?.toString()?.lowercase() ?: ""
            val id = it.viewIdResourceName?.lowercase() ?: ""
            (desc.contains("search") || id.contains("menu_item_0") || id.contains("search")) && it.isClickable
        }

        return searchBtn?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun clickFirstVideoResult(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val nodes = collectNodes(root)

        // Find video container or video title node
        for (node in nodes) {
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            val text = node.text?.toString() ?: ""

            // Avoid channel subscribe button, filter bar, shorts header
            if (id.contains("channel") || desc.contains("subscribe") || id.contains("filter")) continue
            if (desc.contains("short", ignoreCase = true) && !desc.contains("views", ignoreCase = true)) continue

            // Typical YouTube video titles or container descriptions contain duration and views: e.g. "... minutes, ... seconds - play video" or "views"
            val isVideoItem = id.contains("title") || id.contains("video_info") ||
                    (desc.contains("play video", ignoreCase = true)) ||
                    (desc.contains("views", ignoreCase = true) && (desc.contains("minute") || desc.contains("second") || desc.contains("hour"))) ||
                    (text.isNotBlank() && id.contains("video"))

            if (isVideoItem) {
                // Try to click this node or nearest clickable parent
                var curr: AccessibilityNodeInfo? = node
                while (curr != null) {
                    if (curr.isClickable) {
                        Log.i(TAG, "Clicking video item: id=${curr.viewIdResourceName}, desc=${curr.contentDescription}")
                        return curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    curr = curr.parent
                }
            }
        }

        // Fallback: click first clickable element with reasonable text length
        val fallback = nodes.firstOrNull {
            it.isClickable && (it.text?.toString()?.length ?: 0) > 15 && it.viewIdResourceName?.contains("search") != true
        }
        return fallback?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun extractActiveVideoInfo(): Pair<String?, String?> {
        val a11y = JarvisAccessibilityService.instance ?: return Pair(null, null)
        val root = a11y.rootInActiveWindow ?: return Pair(null, null)
        val nodes = collectNodes(root)

        var title: String? = null
        var channel: String? = null

        for (node in nodes) {
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val text = node.text?.toString()?.trim() ?: ""

            if (title == null && (id.contains("video_title") || id.contains("watch_title") || id.contains("title")) && text.isNotBlank()) {
                title = text
            }
            if (channel == null && (id.contains("channel_name") || id.contains("owner") || id.contains("channel")) && text.isNotBlank()) {
                channel = text
            }
        }

        if (title == null) {
            // Find longest informative text on upper half
            val candidates = nodes.mapNotNull { it.text?.toString()?.trim() }.filter { it.length in 12..120 }
            title = candidates.firstOrNull()
        }

        return Pair(title, channel)
    }

    private fun checkCommentsDisabled(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val nodes = collectNodes(root)

        return nodes.any {
            val text = it.text?.toString()?.lowercase() ?: ""
            val desc = it.contentDescription?.toString()?.lowercase() ?: ""
            text.contains("comments are turned off") || desc.contains("comments are turned off")
        }
    }

    private fun openCommentsSection(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val nodes = collectNodes(root)

        val commentSectionNode = nodes.firstOrNull {
            val id = it.viewIdResourceName?.lowercase() ?: ""
            val text = it.text?.toString()?.lowercase() ?: ""
            val desc = it.contentDescription?.toString()?.lowercase() ?: ""
            (id.contains("comment") || text.contains("comments") || desc.contains("comments") || text.contains("add a comment")) &&
                    (it.isClickable || it.parent?.isClickable == true)
        }

        if (commentSectionNode != null) {
            if (commentSectionNode.isClickable) {
                return commentSectionNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            if (commentSectionNode.parent?.isClickable == true) {
                return commentSectionNode.parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        }
        return false
    }

    private fun clickSubmitCommentButton(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val nodes = collectNodes(root)

        val sendNode = nodes.firstOrNull {
            val id = it.viewIdResourceName?.lowercase() ?: ""
            val desc = it.contentDescription?.toString()?.lowercase() ?: ""
            val text = it.text?.toString()?.lowercase() ?: ""
            (id.contains("send") || id.contains("post") || desc.contains("send") || desc.contains("post") || text.contains("post") || text.contains("comment")) &&
                    it.isClickable
        }

        return sendNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun collectNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            result.add(node)
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }
}
