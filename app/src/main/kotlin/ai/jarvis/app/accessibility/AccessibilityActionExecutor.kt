package ai.jarvis.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AccessibilityActionExecutor(private val serviceProvider: () -> AccessibilityService?) {

    fun performClick(node: AccessibleNode): Boolean {
        val rawNode = node.nodeRef
        if (rawNode != null) {
            if (rawNode.isClickable && rawNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            var parent = rawNode.parent
            while (parent != null) {
                if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                parent = parent.parent
            }
        }
        // Fallback: perform gesture click at node center coordinates
        if (node.bounds.width() > 0 && node.bounds.height() > 0) {
            return clickCoordinates(node.bounds.centerX().toFloat(), node.bounds.centerY().toFloat())
        }
        return false
    }

    fun performLongClick(node: AccessibleNode): Boolean {
        val rawNode = node.nodeRef ?: return false
        if (rawNode.isLongClickable) {
            return rawNode.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        }
        return false
    }

    fun performSetText(node: AccessibleNode, text: String): Boolean {
        val rawNode = node.nodeRef ?: return false
        val isEdit = rawNode.isEditable || (rawNode.className?.toString()?.contains("EditText", ignoreCase = true) == true)
        if (!isEdit) return false

        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (rawNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
            return true
        }
        // Fallback for Jetpack Compose / WebView EditText fields where ACTION_SET_TEXT returns false:
        return performPasteFallback(rawNode, text)
    }

    private fun performPasteFallback(rawNode: AccessibilityNodeInfo, text: String): Boolean {
        val service = serviceProvider() ?: return false
        return try {
            val copyAction = {
                val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("OperaInput", text))
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                copyAction()
            } else {
                val latch = CountDownLatch(1)
                Handler(Looper.getMainLooper()).post {
                    try {
                        copyAction()
                    } finally {
                        latch.countDown()
                    }
                }
                latch.await(500L, TimeUnit.MILLISECONDS)
            }
            rawNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            rawNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (_: Exception) {
            false
        }
    }

    fun performScroll(node: AccessibleNode, forward: Boolean): Boolean {
        val rawNode = node.nodeRef ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return rawNode.performAction(action)
    }

    fun performGlobalAction(action: Int): Boolean {
        val service = serviceProvider() ?: return false
        return service.performGlobalAction(action)
    }

    fun clickCoordinates(x: Float, y: Float): Boolean {
        val service = serviceProvider() ?: return false
        val path = Path().apply {
            moveTo(x, y)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 100))
            .build()

        return try {
            service.dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {}
                override fun onCancelled(gestureDescription: GestureDescription?) {}
            }, null)
        } catch (_: Exception) {
            false
        }
    }

    fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 300): Boolean {
        val service = serviceProvider() ?: return false
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()

        return try {
            service.dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    fun holdCoordinates(x: Float, y: Float, durationMs: Long = 800L): Boolean {
        val service = serviceProvider() ?: return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return try {
            service.dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    fun pinchZoom(centerX: Float, centerY: Float, zoomIn: Boolean, distance: Float = 300f): Boolean {
        val service = serviceProvider() ?: return false
        val p1 = Path()
        val p2 = Path()
        if (zoomIn) {
            p1.moveTo(centerX - 50f, centerY)
            p1.lineTo(centerX - distance, centerY)
            p2.moveTo(centerX + 50f, centerY)
            p2.lineTo(centerX + distance, centerY)
        } else {
            p1.moveTo(centerX - distance, centerY)
            p1.lineTo(centerX - 50f, centerY)
            p2.moveTo(centerX + distance, centerY)
            p2.lineTo(centerX + 50f, centerY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p1, 0, 350L))
            .addStroke(GestureDescription.StrokeDescription(p2, 0, 350L))
            .build()
        return try {
            service.dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }
}
