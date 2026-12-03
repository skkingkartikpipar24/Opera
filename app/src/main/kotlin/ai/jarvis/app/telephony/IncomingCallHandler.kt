package ai.jarvis.app.telephony

import android.content.Context
import android.os.Build
import android.telecom.TelecomManager
import android.util.Log
import ai.jarvis.app.whatsapp.ContactResolver

class IncomingCallHandler(
    private val context: Context,
    val contactResolver: ContactResolver = ContactResolver(context)
) {

    companion object {
        private const val TAG = "IncomingCallHandler"
    }

    private val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    private var activeCallScope: CallScope? = null

    fun setCallScope(scope: CallScope) {
        this.activeCallScope = scope
        Log.i(TAG, "Authorized call scope active for contact: '${scope.authorizedContact}', Purpose: '${scope.purpose}'")
    }

    fun getActiveCallScope(): CallScope? = activeCallScope

    fun clearCallScope() {
        this.activeCallScope = null
    }

    fun resolveCaller(incomingNumber: String?): String {
        if (incomingNumber.isNullOrBlank()) return "Unknown Caller"
        val resolved = contactResolver.resolveContact(incomingNumber)
        return resolved?.displayName ?: incomingNumber
    }

    /**
     * Answers ringing telephone call where authorized.
     * Dual strategy: TelecomManager official API + Accessibility Automation fallback.
     */
    fun answerCall(): Boolean {
        // Strategy 1: TelecomManager official API
        try {
            if (telecomManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                telecomManager.acceptRingingCall()
                Log.i(TAG, "Answered incoming ringing call via TelecomManager.")
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "TelecomManager answer failed: ${e.message}. Attempting Accessibility fallback...")
        }

        // Strategy 2: Accessibility Automation fallback (answers call on screen directly)
        val a11y = ai.jarvis.app.service.accessibility.JarvisAccessibilityService.instance
        if (a11y != null) {
            val root = a11y.rootInActiveWindow
            if (root != null) {
                val answerNode = findAnswerButtonNode(root)
                if (answerNode != null) {
                    if (answerNode.isClickable && answerNode.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) {
                        Log.i(TAG, "Answered call via Accessibility node click.")
                        return true
                    }
                    val rect = android.graphics.Rect()
                    answerNode.getBoundsInScreen(rect)
                    if (rect.width() > 0) {
                        ai.jarvis.app.service.accessibility.JarvisAccessibilityService.getActionExecutor()
                            .clickCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
                        Log.i(TAG, "Answered call via Accessibility coordinate click.")
                        return true
                    }
                }
                // Fallback gesture: Swipe up from bottom-center
                val metrics = context.resources.displayMetrics
                val w = metrics.widthPixels.toFloat()
                val h = metrics.heightPixels.toFloat()
                ai.jarvis.app.service.accessibility.JarvisAccessibilityService.getActionExecutor()
                    .swipe(w / 2f, h * 0.8f, w / 2f, h * 0.3f, 250)
                Log.i(TAG, "Dispatched swipe-up gesture to answer incoming call.")
                return true
            }
        }
        return false
    }

    private fun findAnswerButtonNode(root: android.view.accessibility.AccessibilityNodeInfo): android.view.accessibility.AccessibilityNodeInfo? {
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            val text = node.text?.toString()?.lowercase() ?: ""
            val id = node.viewIdResourceName?.lowercase() ?: ""
            if (desc.contains("answer") || desc.contains("उत्तर") || desc.contains("receive") ||
                text.contains("answer") || text.contains("उत्तर") || text.contains("receive") ||
                id.contains("incall_first_wave") || id.contains("answer")
            ) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    /**
     * Declines ringing or active telephone call where authorized.
     */
    fun endCall(): Boolean {
        try {
            if (telecomManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                val ended = telecomManager.endCall()
                Log.i(TAG, "Declined / ended call via TelecomManager: $ended")
                if (ended) return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not end call via TelecomManager: ${e.message}")
        }

        // Accessibility fallback
        val a11y = ai.jarvis.app.service.accessibility.JarvisAccessibilityService.instance
        if (a11y != null) {
            val root = a11y.rootInActiveWindow
            if (root != null) {
                val declineNode = findDeclineButtonNode(root)
                if (declineNode != null) {
                    if (declineNode.isClickable && declineNode.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                    val rect = android.graphics.Rect()
                    declineNode.getBoundsInScreen(rect)
                    if (rect.width() > 0) {
                        ai.jarvis.app.service.accessibility.JarvisAccessibilityService.getActionExecutor()
                            .clickCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun findDeclineButtonNode(root: android.view.accessibility.AccessibilityNodeInfo): android.view.accessibility.AccessibilityNodeInfo? {
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            val text = node.text?.toString()?.lowercase() ?: ""
            val id = node.viewIdResourceName?.lowercase() ?: ""
            if (desc.contains("decline") || desc.contains("reject") || desc.contains("dismiss") ||
                text.contains("decline") || text.contains("reject") ||
                id.contains("decline") || id.contains("end")
            ) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }
}
