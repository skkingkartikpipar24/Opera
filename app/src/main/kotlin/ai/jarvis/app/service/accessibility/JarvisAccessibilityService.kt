package ai.jarvis.app.service.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import ai.jarvis.app.accessibility.AccessibilityActionExecutor
import ai.jarvis.app.accessibility.AccessibilityEventProcessor
import ai.jarvis.app.accessibility.AccessibilityNodeExplorer
import ai.jarvis.app.accessibility.AccessibilityStateRepository
import ai.jarvis.app.accessibility.AccessibilityWindowManager
import ai.jarvis.app.accessibility.AccessibleNode
import ai.jarvis.app.accessibility.ScreenContext
import ai.jarvis.app.accessibility.ScreenContextProvider
import kotlinx.coroutines.flow.StateFlow

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "JarvisA11yService"
        var instance: JarvisAccessibilityService? = null
            private set

        val isRunning: StateFlow<Boolean> get() = AccessibilityStateRepository.isServiceConnected
        val isAutomationPaused: StateFlow<Boolean> get() = AccessibilityStateRepository.isAutomationPaused

        private val explorer = AccessibilityNodeExplorer()
        private val contextProvider = ScreenContextProvider(explorer)
        private val actionExecutor = AccessibilityActionExecutor { instance }
        private val windowManager = AccessibilityWindowManager { instance }

        fun getActionExecutor(): AccessibilityActionExecutor = actionExecutor
        fun getNodeExplorer(): AccessibilityNodeExplorer = explorer
        fun getWindowManager(): AccessibilityWindowManager = windowManager

        fun getActivePackageName(): String? = AccessibilityStateRepository.currentAppPackage.value
        fun getActiveWindowTitle(): String? = AccessibilityStateRepository.currentActivityName.value

        private fun getActiveWindowRoot(): AccessibilityNodeInfo? {
            val service = instance ?: return null
            val root = service.rootInActiveWindow
            if (root != null && (root.packageName?.toString() != service.packageName || ai.jarvis.app.MainActivity.isActivityVisible)) {
                return root
            }
            return try {
                service.windows
                    ?.firstOrNull { w ->
                        w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION &&
                            w.root?.packageName?.toString() != service.packageName
                    }
                    ?.root ?: root
            } catch (_: Exception) {
                root
            }
        }

        private fun getAllNonSelfWindowRoots(): List<AccessibilityNodeInfo> {
            val service = instance ?: return emptyList()
            val roots = mutableListOf<AccessibilityNodeInfo>()
            try {
                val windows = service.windows ?: emptyList()
                // Prefer focused/active TYPE_APPLICATION window first (never let status/nav bar systemui become primaryRoot)
                val appWindows = windows
                    .filter { w ->
                        val pkg = w.root?.packageName?.toString()
                        pkg != null &&
                            pkg != "com.android.systemui" &&
                            !pkg.contains("inputmethod", ignoreCase = true) &&
                            (pkg != service.packageName || ai.jarvis.app.MainActivity.isActivityVisible)
                    }
                    .sortedWith(
                        compareByDescending<android.view.accessibility.AccessibilityWindowInfo> {
                            it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
                        }.thenByDescending { it.isActive || it.isFocused }
                            .thenByDescending { it.layer }
                    )
                appWindows.forEach { w -> w.root?.let { roots.add(it) } }
            } catch (_: Exception) {}
            if (roots.isEmpty()) {
                getActiveWindowRoot()?.let { roots.add(it) }
            }
            return roots
        }

        fun getCurrentScreenContext(): ScreenContext {
            val roots = getAllNonSelfWindowRoots()
            val primaryRoot = roots.firstOrNull() ?: getActiveWindowRoot()
            val pkg = primaryRoot?.packageName?.toString() ?: AccessibilityStateRepository.currentAppPackage.value
            val act = AccessibilityStateRepository.currentActivityName.value
            val baseCtx = contextProvider.extractScreenContext(primaryRoot, pkg, act)
            if (roots.size <= 1) return baseCtx

            // Merge any overlay/dialog/popup windows (e.g. Play Store "Download large app? OK", permission dialogs, bottom sheets)
            val extraSummaries = roots.drop(1).mapNotNull { extraRoot ->
                val extraPkg = extraRoot.packageName?.toString() ?: pkg
                val extraCtx = contextProvider.extractScreenContext(extraRoot, extraPkg, act)
                if (extraCtx.summaryText.isNotBlank() && !extraCtx.isExcluded) extraCtx.summaryText else null
            }
            if (extraSummaries.isEmpty()) return baseCtx
            return baseCtx.copy(
                summaryText = (baseCtx.summaryText + "\n[Overlay / Popup Window]:\n" + extraSummaries.joinToString("\n")).trim()
            )
        }

        fun performAction(actionName: String): Boolean {
            val service = instance ?: return false
            if (AccessibilityStateRepository.isAutomationPaused.value) {
                Log.w(TAG, "Automation is paused by user. Action '$actionName' suppressed.")
                return false
            }
            val actionId = when (actionName.uppercase()) {
                "BACK" -> GLOBAL_ACTION_BACK
                "HOME" -> GLOBAL_ACTION_HOME
                "RECENTS" -> GLOBAL_ACTION_RECENTS
                "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
                "QUICK_SETTINGS" -> GLOBAL_ACTION_QUICK_SETTINGS
                "LOCK_SCREEN" -> GLOBAL_ACTION_LOCK_SCREEN
                "TAKE_SCREENSHOT", "SCREENSHOT" -> GLOBAL_ACTION_TAKE_SCREENSHOT
                "POWER_DIALOG", "POWER_MENU" -> GLOBAL_ACTION_POWER_DIALOG
                else -> return false
            }
            return service.performGlobalAction(actionId)
        }

        fun clickNodeByText(targetText: String): Boolean {
            val roots = getAllNonSelfWindowRoots()
            for (root in roots) {
                val nodes = root.findAccessibilityNodeInfosByText(targetText)
                for (node in nodes) {
                    if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                    var p = node.parent
                    while (p != null) {
                        if (p.isClickable && p.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true
                        }
                        p = p.parent
                    }
                }
            }
            return false
        }

        fun scrollActiveWindow(forward: Boolean): Boolean {
            val service = instance ?: return false
            val root = service.rootInActiveWindow ?: return false
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            fun findAndScroll(node: AccessibilityNodeInfo): Boolean {
                if (node.isScrollable && node.performAction(action)) return true
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    if (findAndScroll(child)) return true
                }
                return false
            }
            return findAndScroll(root)
        }

        suspend fun captureScreenAsBase64JpegSuspend(): String? = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val service = instance
            if (service == null) {
                if (cont.isActive) cont.resume(null, null)
                return@suspendCancellableCoroutine
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                try {
                    service.takeScreenshot(
                        android.view.Display.DEFAULT_DISPLAY,
                        service.mainExecutor,
                        object : AccessibilityService.TakeScreenshotCallback {
                            override fun onSuccess(screenshotResult: AccessibilityService.ScreenshotResult) {
                                try {
                                    val hwBuffer = screenshotResult.hardwareBuffer
                                    val colorSpace = screenshotResult.colorSpace
                                    val hwBitmap = android.graphics.Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                                    val swBitmap = hwBitmap?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                                    hwBuffer.close()
                                    if (swBitmap != null) {
                                        val maxW = 1080
                                        val scaled = if (swBitmap.width > maxW) {
                                            val targetH = (swBitmap.height * (maxW.toFloat() / swBitmap.width)).toInt().coerceAtLeast(1)
                                            android.graphics.Bitmap.createScaledBitmap(swBitmap, maxW, targetH, true)
                                        } else swBitmap
                                        val bos = java.io.ByteArrayOutputStream()
                                        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 58, bos)
                                        val base64 = android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP)
                                        if (scaled !== swBitmap) scaled.recycle()
                                        swBitmap.recycle()
                                        if (cont.isActive) cont.resume(base64, null)
                                    } else {
                                        if (cont.isActive) cont.resume(null, null)
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error encoding screenshot: ${e.message}")
                                    if (cont.isActive) cont.resume(null, null)
                                }
                            }

                            override fun onFailure(errorCode: Int) {
                                Log.w(TAG, "takeScreenshot failed with code $errorCode")
                                if (cont.isActive) cont.resume(null, null)
                            }
                        }
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "takeScreenshot exception: ${e.message}")
                    if (cont.isActive) cont.resume(null, null)
                }
            } else {
                if (cont.isActive) cont.resume(null, null)
            }
        }

        fun typeTextIntoFocused(text: String): Boolean {
            val root = getActiveWindowRoot() ?: return false
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            val isEditable = focused != null && (focused.isEditable || focused.className?.toString()?.contains("EditText", ignoreCase = true) == true)
            if (isEditable && focused != null) {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    return true
                }
                val wrapped = AccessibleNode(
                    text = focused.text?.toString(),
                    contentDescription = focused.contentDescription?.toString(),
                    className = focused.className?.toString() ?: "",
                    viewId = focused.viewIdResourceName,
                    bounds = android.graphics.Rect(),
                    isClickable = focused.isClickable,
                    isEditable = focused.isEditable,
                    isScrollable = focused.isScrollable,
                    isFocused = focused.isFocused,
                    isPassword = focused.isPassword,
                    isVisibleToUser = focused.isVisibleToUser,
                    nodeRef = focused
                )
                return actionExecutor.performSetText(wrapped, text)
            }
            return false
        }

        fun clickCoordinates(x: Float, y: Float): Boolean {
            return actionExecutor.clickCoordinates(x, y)
        }

        fun holdCoordinates(x: Float, y: Float, durationMs: Long = 800L): Boolean {
            return actionExecutor.holdCoordinates(x, y, durationMs)
        }

        fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 300L): Boolean {
            return actionExecutor.swipe(startX, startY, endX, endY, durationMs)
        }

        fun pinchZoom(zoomIn: Boolean, centerX: Float = 540f, centerY: Float = 1200f): Boolean {
            return actionExecutor.pinchZoom(centerX, centerY, zoomIn)
        }

        fun findNodeByKeyword(keyword: String): AccessibilityNodeInfo? {
            val service = instance ?: return null
            val root = service.rootInActiveWindow ?: return null
            fun search(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
                val text = node.text?.toString() ?: ""
                val desc = node.contentDescription?.toString() ?: ""
                val id = node.viewIdResourceName?.toString() ?: ""
                if (text.contains(keyword, ignoreCase = true) ||
                    desc.contains(keyword, ignoreCase = true) ||
                    id.contains(keyword, ignoreCase = true)) {
                    return node
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    val res = search(child)
                    if (res != null) return res
                }
                return null
            }
            return search(root)
        }
    }

    private lateinit var eventProcessor: AccessibilityEventProcessor
    private lateinit var screenAwarenessEngine: ai.jarvis.app.awareness.ScreenAwarenessEngine

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AccessibilityStateRepository.setConnected(true)

        screenAwarenessEngine = ai.jarvis.app.awareness.ScreenAwarenessEngine(
            privacyFilter = ai.jarvis.app.awareness.ContextPrivacyFilter(this)
        )

        eventProcessor = AccessibilityEventProcessor(
            onWindowChanged = { pkg, cls ->
                AccessibilityStateRepository.updateActiveWindow(pkg, cls)
                if (pkg != null) {
                    ai.jarvis.app.companion.CompanionScreenAwarenessEngine.getInstance(this).onScreenTransition(pkg, cls)
                    ai.jarvis.app.companion.ProactiveScreenCoPilotEngine.getInstance(this).onScreenTransition(pkg, cls)
                }
            },
            onContentChanged = { pkg ->
                if (pkg != null) {
                    ai.jarvis.app.companion.ProactiveScreenCoPilotEngine.getInstance(this).onScreenContentChanged(pkg)
                }
            }
        )

        Log.i(TAG, "JARVIS Automation Core connected and initialized with authorized accessibility capabilities.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (AccessibilityStateRepository.isAutomationPaused.value) return
        if (::eventProcessor.isInitialized) {
            eventProcessor.processEvent(event)
        }
        if (::screenAwarenessEngine.isInitialized) {
            screenAwarenessEngine.onAccessibilityEvent(event, rootInActiveWindow)
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "JARVIS Automation Core interrupted by system.")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        AccessibilityStateRepository.setConnected(false)
        Log.i(TAG, "JARVIS Automation Core disconnected.")
    }
}
