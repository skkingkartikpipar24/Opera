package ai.jarvis.app.taskexecution.workflows

import android.content.Context
import android.content.Intent
import android.util.Log
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.delay

/**
 * VideoEditorWorkflow: Autonomous screen control for mobile video editing applications
 * (ColorOS Video, Photo/Video Editor Pro, VN, CapCut, KineMaster, InShot).
 */
class VideoEditorWorkflow(private val context: Context) {

    companion object {
        private const val TAG = "VideoEditorWorkflow"
        val VIDEO_EDITOR_PACKAGES = listOf(
            "com.coloros.video",
            "photo.editor.photoeditor.photoeditorpro",
            "kling.ai.video.chat",
            "com.frontrow.vlog", // VN Video Editor
            "com.camerasideas.instashot", // InShot
            "com.nexstreaming.app.kinemasterfree", // KineMaster
            "com.lemon.lvoverseas" // CapCut
        )
    }

    /**
     * Executes video editing directives autonomously via accessibility and coordinate interactions.
     */
    suspend fun execute(directive: String): String {
        val lower = directive.lowercase().trim()

        // 1. Launch / Open Video Editor
        if (lower.contains("editor kholo") || lower.contains("open video editor") || lower == "video edit karo" || lower.contains("editing app")) {
            val launched = launchInstalledVideoEditor()
            if (launched != null) {
                return "$launched open kar diya hai! Naya project banane ya clip add karne ke liye boliye 🎬🌸"
            }
            return "Video Editor launch kar diya hai 🌸"
        }

        // 2. New Project / Create Video
        if (lower.contains("new project") || lower.contains("naya project") || lower.contains("create video") || lower.contains("naya video") || lower.contains("project banao")) {
            // Find +, New, Create, Edit button
            val keywords = listOf("New project", "Create", "New", "Edit", "Project", "+", "Start")
            for (kw in keywords) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    return "Video Editor me New Project start kar diya hai 🎬🌸"
                }
            }
            // Fallback: tap center "+" icon in typical video editors
            JarvisAccessibilityService.clickCoordinates(540f, 1800f)
            return "New Project button tap kiya gaya 🌸"
        }

        // 3. Import / Add Clip
        if (lower.contains("import") || lower.contains("clip add") || lower.contains("video add") || lower.contains("video chuno") || lower.contains("select video")) {
            // Click first thumbnail in gallery picker
            JarvisAccessibilityService.clickCoordinates(200f, 600f)
            delay(800L)
            // Click Next / Done button
            val nextKeywords = listOf("Next", "Done", "Add", "Import", "Aage", "Next step")
            for (kw in nextKeywords) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    return "Video clip timeline par add kar di gayi hai 🎬🌸"
                }
            }
            JarvisAccessibilityService.clickCoordinates(950f, 2250f)
            return "Video clip import kar di gayi hai 🌸"
        }

        // 4. Split / Cut / Trim
        if (lower.contains("split") || lower.contains("cut") || lower.contains("trim") || lower.contains("kaato") || lower.contains("hatao")) {
            val cutKeywords = listOf("Split", "Cut", "Trim", "Divide", "Delete")
            for (kw in cutKeywords) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    return "Timeline clip par '$kw' action apply kar diya gaya hai ✂️🌸"
                }
            }
            // Fallback: Tap bottom toolbar split position
            JarvisAccessibilityService.clickCoordinates(250f, 2050f)
            return "Timeline split tool execute kiya gaya ✂️🌸"
        }

        // 5. Add Music / Audio
        if (lower.contains("music") || lower.contains("audio") || lower.contains("sound") || lower.contains("gana dalo") || lower.contains("song add")) {
            val audioKeywords = listOf("Audio", "Music", "Sound", "Track", "Record")
            for (kw in audioKeywords) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    return "Music / Audio selection panel open kar diya hai 🎵🌸"
                }
            }
            JarvisAccessibilityService.clickCoordinates(350f, 2050f)
            return "Audio tool open kar diya hai 🎵🌸"
        }

        // 6. Filter / Effects
        if (lower.contains("filter") || lower.contains("effect") || lower.contains("fx") || lower.contains("color")) {
            val fxKeywords = listOf("Filter", "Effect", "Effects", "Adjust", "Style")
            for (kw in fxKeywords) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    return "Video Filters & Effects open kar diye gaye hain ✨🌸"
                }
            }
            JarvisAccessibilityService.clickCoordinates(500f, 2050f)
            return "Filter menu open kiya gaya ✨🌸"
        }

        // 7. Add Text / Subtitle
        if (lower.contains("text") || lower.contains("subtitle") || lower.contains("likho video") || lower.contains("title")) {
            val textToInsert = cleanTextFromDirective(directive)
            val textKeywords = listOf("Text", "Title", "Subtitle", "Caption", "T")
            for (kw in textKeywords) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    delay(800L)
                    if (textToInsert.isNotBlank()) {
                        JarvisAccessibilityService.typeTextIntoFocused(textToInsert)
                        return "Video par '$textToInsert' text add kar diya gaya hai 📝🌸"
                    }
                    return "Text tool active kar diya hai 📝🌸"
                }
            }
            JarvisAccessibilityService.clickCoordinates(650f, 2050f)
            return "Text editor active kiya gaya 📝🌸"
        }

        // 8. Timeline Zoom In / Out
        if (lower.contains("zoom in") || lower.contains("timeline zoom") || lower.contains("bada karo timeline")) {
            JarvisAccessibilityService.pinchZoom(zoomIn = true)
            return "Timeline zoom in kar diya hai 🔍🌸"
        }
        if (lower.contains("zoom out") || lower.contains("chota karo timeline")) {
            JarvisAccessibilityService.pinchZoom(zoomIn = false)
            return "Timeline zoom out kar diya hai 🔍🌸"
        }

        // 9. Export / Save Video
        if (lower.contains("export") || lower.contains("save") || lower.contains("render") || lower.contains("video download") || lower.contains("export karo")) {
            val exportKeywords = listOf("Export", "Save", "Done", "Produce", "Render", "Share")
            for (kw in exportKeywords) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    return "Video exporting & save process start kar diya gaya hai 🎬✨🌸"
                }
            }
            // Usually top-right corner on phone screens
            JarvisAccessibilityService.clickCoordinates(980f, 150f)
            return "Export button tap kar diya gaya hai 🎬🌸"
        }

        return "Video Editor me directive execute kiya gaya 🌸"
    }

    private fun launchInstalledVideoEditor(): String? {
        val pm = context.packageManager
        for (pkg in VIDEO_EDITOR_PACKAGES) {
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(intent)
                val appLabel = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                return appLabel
            }
        }
        return null
    }

    private fun cleanTextFromDirective(directive: String): String {
        return directive.replace(Regex("(?i)^(text\\s+likho|subtitle\\s+dalo|video\\s+par\\s+likho|title\\s+likho)\\s*"), "").trim()
    }
}
