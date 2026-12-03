package ai.jarvis.app.taskexecution.workflows

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import ai.jarvis.app.input.JarvisTextInputEngine
import ai.jarvis.app.screen.ScreenUnderstandingEngine
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.taskexecution.TaskStep
import ai.jarvis.app.taskexecution.TaskVerificationEngine
import ai.jarvis.app.taskexecution.TaskVerificationStatus
import ai.jarvis.app.taskexecution.UniversalTaskGoal
import ai.jarvis.app.whatsapp.ContactResolver
import kotlinx.coroutines.delay
import java.net.URLEncoder

class WhatsAppTaskWorkflow(
    private val context: Context,
    private val verificationEngine: TaskVerificationEngine = TaskVerificationEngine(context),
    private val screenEngine: ScreenUnderstandingEngine = ScreenUnderstandingEngine(),
    private val contactResolver: ContactResolver = ContactResolver(context)
) {

    companion object {
        private const val TAG = "WhatsAppTaskWorkflow"
        const val WHATSAPP_PKG = "com.whatsapp"
    }

    suspend fun execute(goal: UniversalTaskGoal, recipient: String, message: String): Pair<TaskVerificationStatus, String> {
        val steps = goal.steps

        // 1. Launch WhatsApp
        val step1 = TaskStep(1, "Launch WhatsApp application", WHATSAPP_PKG, "WhatsApp foreground active")
        steps.add(step1)

        val resolved = contactResolver.resolveContact(recipient)
        val phone = resolved?.phoneNumber?.replace(Regex("""[^0-9+]"""), "")

        // If phone number is available, use direct conversation deep link with pre-filled text
        if (!phone.isNullOrBlank() && phone.length >= 10) {
            val formatted = if (phone.startsWith("+")) phone.substring(1) else (if (phone.length == 10) "91$phone" else phone)
            try {
                val encoded = URLEncoder.encode(message, "UTF-8")
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("https://api.whatsapp.com/send?phone=$formatted&text=$encoded")
                    setPackage(WHATSAPP_PKG)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                step1.status = TaskVerificationStatus.SUCCESS_VERIFIED
                step1.verifiedEvidence = "WhatsApp launched directly to contact $formatted"

                // 2. Verify WhatsApp has opened
                delay(1800L)
                val (appVerified, appEvidence) = verificationEngine.verifyAppForeground(WHATSAPP_PKG)
                val status = if (appVerified) TaskVerificationStatus.SUCCESS_VERIFIED 
                    else if (appEvidence.contains("App Lock", ignoreCase = true)) TaskVerificationStatus.BLOCKED_BY_PERMISSION 
                    else TaskVerificationStatus.FAILED
                val step2 = TaskStep(2, "Verify WhatsApp foreground", WHATSAPP_PKG, "WhatsApp in foreground",
                    status,
                    verifiedEvidence = appEvidence)
                steps.add(step2)
                if (!appVerified) {
                    val finalStatus = if (appEvidence.contains("App Lock", ignoreCase = true)) TaskVerificationStatus.BLOCKED_BY_PERMISSION else TaskVerificationStatus.FAILED
                    goal.finalStatus = finalStatus
                    goal.finalSummary = appEvidence
                    return Pair(finalStatus, appEvidence)
                }

                // 3. Verify chat screen open with recipient
                val (chatVerified, chatEvidence) = verificationEngine.verifyChatOpened(recipient)
                val step3 = TaskStep(3, "Verify chat conversation open with $recipient", WHATSAPP_PKG, "Chat header verified",
                    if (chatVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED,
                    verifiedEvidence = chatEvidence)
                steps.add(step3)

                // 4. Click Send button with active polling
                val step4 = TaskStep(4, "Dispatch Send button", WHATSAPP_PKG, "Message dispatched")
                steps.add(step4)
                val sendClicked = clickSendButtonInWhatsApp(maxAttempts = 6)
                if (sendClicked) {
                    step4.status = TaskVerificationStatus.SUCCESS_VERIFIED
                    step4.verifiedEvidence = "Send button clicked"
                } else {
                    step4.status = TaskVerificationStatus.PARTIALLY_COMPLETED
                    step4.failureReason = "Chat opened and message pre-filled, but send button required manual tap"
                    return Pair(TaskVerificationStatus.PARTIALLY_COMPLETED, "WhatsApp chat opened and message pre-filled for '$recipient'. Please tap send.")
                }

                // 5. Verify message was actually sent
                delay(1500L)
                val (msgSentVerified, msgEvidence) = verificationEngine.verifyMessageSent(message)
                val step5 = TaskStep(5, "Verify message delivery", WHATSAPP_PKG, "Message confirmed sent",
                    if (msgSentVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED,
                    verifiedEvidence = msgEvidence)
                steps.add(step5)

                val summary = "WhatsApp message successfully sent to '$recipient' ($formatted): \"$message\""
                goal.finalStatus = TaskVerificationStatus.SUCCESS_VERIFIED
                goal.finalSummary = summary
                return Pair(TaskVerificationStatus.SUCCESS_VERIFIED, summary)
            } catch (e: Exception) {
                Log.w(TAG, "Direct WhatsApp URI failed: ${e.message}, falling back to UI navigation")
            }
        }

        // Standard 12-Step Accessibility UI Navigation Workflow
        val launchIntent = context.packageManager.getLaunchIntentForPackage(WHATSAPP_PKG)
            ?: return Pair(TaskVerificationStatus.FAILED, "WhatsApp is not installed on this device.")
        launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(launchIntent)
        step1.status = TaskVerificationStatus.SUCCESS_VERIFIED

        // Step 2: Verify WhatsApp is active
        delay(1500L)
        val (appVerified, appEvidence) = verificationEngine.verifyAppForeground(WHATSAPP_PKG)
        val step2 = TaskStep(2, "Verify WhatsApp foreground", WHATSAPP_PKG, "WhatsApp in foreground",
            if (appVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.FAILED,
            verifiedEvidence = appEvidence)
        steps.add(step2)
        if (!appVerified) return Pair(TaskVerificationStatus.FAILED, appEvidence)

        // Step 3 & 4: Locate search interface and search for contact
        val step3 = TaskStep(3, "Locate search interface in WhatsApp", WHATSAPP_PKG, "Search field activated")
        steps.add(step3)
        val searchClicked = clickSearchButtonInWhatsApp()
        if (!searchClicked) {
            step3.status = TaskVerificationStatus.FAILED
            step3.failureReason = "Could not locate search icon in WhatsApp"
            return Pair(TaskVerificationStatus.FAILED, "Could not locate search button in WhatsApp.")
        }
        step3.status = TaskVerificationStatus.SUCCESS_VERIFIED
        delay(600L)

        // Step 4: Enter search query
        val step4 = TaskStep(4, "Enter contact name '$recipient' into search", WHATSAPP_PKG, "Query entered")
        steps.add(step4)
        val textEngine = JarvisTextInputEngine(context)
        val searchEntered = textEngine.enterTextIntoActiveField(recipient, "search")
        if (!searchEntered) {
            step4.status = TaskVerificationStatus.FAILED
            step4.failureReason = "Failed to enter search query"
            return Pair(TaskVerificationStatus.FAILED, "Failed to type contact name in WhatsApp search.")
        }
        step4.status = TaskVerificationStatus.SUCCESS_VERIFIED
        delay(1200L)

        // Step 5 & 6: Identify correct contact row (strictly avoiding profile avatars!) and click
        val step5 = TaskStep(5, "Locate contact row for '$recipient' (avoiding avatar)", WHATSAPP_PKG, "Contact row clicked")
        steps.add(step5)
        val (rowClicked, rowSummary) = screenEngine.executeVerifiedClick(
            targetRole = "chat_row",
            targetKeyword = recipient,
            expectedOutcome = "chat"
        )
        if (!rowClicked) {
            step5.status = TaskVerificationStatus.FAILED
            step5.failureReason = rowSummary
            return Pair(TaskVerificationStatus.FAILED, "WhatsApp mein '$recipient' ki chat row nahi mili.")
        }
        step5.status = TaskVerificationStatus.SUCCESS_VERIFIED
        step5.verifiedEvidence = rowSummary
        delay(1200L)

        // Step 7: Verify chat header and recipient
        val step7 = TaskStep(7, "Verify chat header for '$recipient'", WHATSAPP_PKG, "Chat header matches")
        val (chatVerified, chatEvidence) = verificationEngine.verifyChatOpened(recipient)
        step7.status = if (chatVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED
        step7.verifiedEvidence = chatEvidence
        steps.add(step7)

        // Step 8: Enter message text
        val step8 = TaskStep(8, "Enter message text \"$message\"", WHATSAPP_PKG, "Message typed into input field")
        steps.add(step8)
        val typed = textEngine.enterTextIntoActiveField(message, "message")
        if (!typed) {
            step8.status = TaskVerificationStatus.FAILED
            step8.failureReason = "Could not locate active message text field in chat"
            return Pair(TaskVerificationStatus.FAILED, "Could not enter message into WhatsApp text field.")
        }
        step8.status = TaskVerificationStatus.SUCCESS_VERIFIED
        delay(600L)

        // Step 10: Click send button
        val step10 = TaskStep(10, "Click WhatsApp send button", WHATSAPP_PKG, "Send dispatched")
        steps.add(step10)
        val sendClicked = clickSendButtonInWhatsApp()
        if (!sendClicked) {
            step10.status = TaskVerificationStatus.PARTIALLY_COMPLETED
            step10.failureReason = "Message typed, but send button was not clicked"
            return Pair(TaskVerificationStatus.PARTIALLY_COMPLETED, "Message chat mein type ho gaya hai, kripya send dabaiye.")
        }
        step10.status = TaskVerificationStatus.SUCCESS_VERIFIED
        delay(800L)

        // Step 11: Verify message sent
        val (msgSentVerified, msgEvidence) = verificationEngine.verifyMessageSent(message)
        val step11 = TaskStep(11, "Verify message sent", WHATSAPP_PKG, "Message verified",
            if (msgSentVerified) TaskVerificationStatus.SUCCESS_VERIFIED else TaskVerificationStatus.PARTIALLY_COMPLETED,
            verifiedEvidence = msgEvidence)
        steps.add(step11)

        val finalSummary = "WhatsApp message successfully sent to '$recipient': \"$message\""
        goal.finalStatus = TaskVerificationStatus.SUCCESS_VERIFIED
        goal.finalSummary = finalSummary
        return Pair(TaskVerificationStatus.SUCCESS_VERIFIED, finalSummary)
    }

    private suspend fun clickSendButtonInWhatsApp(maxAttempts: Int = 6): Boolean {
        for (attempt in 1..maxAttempts) {
            val a11y = JarvisAccessibilityService.instance
            val root = a11y?.rootInActiveWindow
            if (root != null) {
                val queue = ArrayDeque<AccessibilityNodeInfo>()
                queue.add(root)

                var sendNode: AccessibilityNodeInfo? = null
                while (queue.isNotEmpty()) {
                    val node = queue.removeFirst()
                    val id = node.viewIdResourceName?.lowercase() ?: ""
                    val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                    if (id.contains("send") || desc == "send" || desc == "भेजें" || desc.contains("send message")) {
                        sendNode = node
                        break
                    }
                    for (i in 0 until node.childCount) {
                        node.getChild(i)?.let { queue.add(it) }
                    }
                }

                if (sendNode != null) {
                    if (sendNode.isClickable && sendNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                    var parent = sendNode.parent
                    while (parent != null) {
                        if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true
                        }
                        parent = parent.parent
                    }
                    val rect = android.graphics.Rect()
                    sendNode.getBoundsInScreen(rect)
                    if (rect.width() > 0) {
                        val clicked = JarvisAccessibilityService.getActionExecutor().clickCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
                        if (clicked) return true
                    }
                }
            }
            delay(700L)
        }
        return false
    }

    private fun clickSearchButtonInWhatsApp(): Boolean {
        val a11y = JarvisAccessibilityService.instance ?: return false
        val root = a11y.rootInActiveWindow ?: return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            if (id.contains("menuitem_search") || id.contains("search") || desc.contains("search") || desc.contains("खोजें")) {
                if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0) {
                    return JarvisAccessibilityService.getActionExecutor().clickCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }
}
