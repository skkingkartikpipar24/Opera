package ai.jarvis.app.accessibility

import android.view.accessibility.AccessibilityNodeInfo

data class ScreenContext(
    val packageName: String?,
    val activityName: String?,
    val friendlyAppName: String = "Phone Screen",
    val isExcluded: Boolean,
    val actionableElementsCount: Int,
    val summaryText: String,
    val humanDescription: String = "",
    val rawNodes: List<AccessibleNode>
)

class ScreenContextProvider(
    private val explorer: AccessibilityNodeExplorer = AccessibilityNodeExplorer()
) {

    /**
     * Extracts a compact, token-efficient semantic representation of the current screen
     * suitable for the local AI model without blowing up RAM or context window.
     */
    fun extractScreenContext(
        rootNode: AccessibilityNodeInfo?,
        packageName: String?,
        activityName: String?
    ): ScreenContext {
        val isExcluded = AccessibilityStateRepository.isCurrentAppExcluded()
        if (isExcluded) {
            return ScreenContext(
                packageName = packageName,
                activityName = activityName,
                friendlyAppName = "Protected App",
                isExcluded = true,
                actionableElementsCount = 0,
                summaryText = "[SECURITY NOTICE] Current application is on privacy exclusion list. Automated inspection disabled.",
                humanDescription = "Yeh app privacy protected hai, isliye iska content inspect nahi kiya jaa sakta 🌸",
                rawNodes = emptyList()
            )
        }

        val nodes = explorer.exploreHierarchy(rootNode)
        val sb = StringBuilder()

        val rawPackage = packageName ?: ""
        val effectivePackage = when {
            rawPackage == "com.android.systemui" || rawPackage.contains("inputmethod", ignoreCase = true) -> {
                val nonSystem = nodes.mapNotNull { it.nodeRef?.packageName?.toString() }.firstOrNull {
                    it != "com.android.systemui" && !it.contains("inputmethod", ignoreCase = true)
                }
                nonSystem ?: rawPackage
            }
            else -> rawPackage
        }

        val friendlyApp = when {
            effectivePackage == "ai.jarvis.app" || effectivePackage.contains("inputmethod", ignoreCase = true) -> "OPERA Chat"
            effectivePackage == "com.android.systemui" -> "Phone Screen"
            effectivePackage.contains("whatsapp", ignoreCase = true) -> "WhatsApp"
            effectivePackage.contains("youtube", ignoreCase = true) -> "YouTube"
            effectivePackage.contains("chrome", ignoreCase = true) -> "Chrome"
            effectivePackage.contains("settings", ignoreCase = true) -> "Phone Settings"
            effectivePackage.contains("launcher", ignoreCase = true) -> "Phone Home Screen"
            effectivePackage.contains("instagram", ignoreCase = true) -> "Instagram"
            effectivePackage.contains("spotify", ignoreCase = true) -> "Spotify"
            effectivePackage.contains("camera", ignoreCase = true) -> "Camera"
            effectivePackage.contains("gallery", ignoreCase = true) || effectivePackage.contains("photos", ignoreCase = true) -> "Gallery"
            effectivePackage.contains("file", ignoreCase = true) -> "Files"
            else -> effectivePackage.substringAfterLast(".").replaceFirstChar { it.uppercase() }.ifBlank { "Phone Screen" }
        }
        sb.append("Active App on Screen: $friendlyApp\n")

        val buttons = nodes.filter { it.isClickable || it.isEditable }
        val editables = nodes.filter { it.isEditable || it.className.contains("EditText", ignoreCase = true) }
        val texts = nodes.filter { !it.text.isNullOrBlank() || !it.contentDescription.isNullOrBlank() }

        val contentTexts = texts.mapNotNull { node ->
            val t = node.text?.trim()?.takeIf { it.isNotBlank() }
            val d = node.contentDescription?.trim()?.takeIf { it.isNotBlank() }
            val label = when {
                t != null -> t
                d != null && node.className.contains("Image", ignoreCase = true) -> "[Image: $d]"
                d != null -> d
                else -> null
            }
            label?.let { lbl ->
                val clean = lbl.take(100)
                if (node.bounds.width() > 0 && node.bounds.height() > 0) {
                    "$clean @(${node.bounds.centerX()},${node.bounds.centerY()})"
                } else clean
            }
        }
            .filter { line ->
                line.length > 2 &&
                !line.startsWith("Copy @(", ignoreCase = true) &&
                !line.startsWith("Speak @(", ignoreCase = true) &&
                !line.startsWith("Back @(", ignoreCase = true) &&
                !line.startsWith("New chat @(", ignoreCase = true) &&
                !line.startsWith("OPERA @(", ignoreCase = true) &&
                !line.startsWith("Namaste", ignoreCase = true) &&
                !line.contains("intelligent aur cheerful", ignoreCase = true)
            }
            .distinct()
            .take(24)

        if (contentTexts.isNotEmpty()) {
            sb.append("Visible Screen Content:\n")
            contentTexts.forEach { line ->
                sb.append("- ").append(line.take(140)).append("\n")
            }
        }

        if (buttons.isNotEmpty()) {
            val distinctButtons = buttons.mapNotNull { node ->
                val rawLabel = node.text?.trim()?.takeIf { it.isNotBlank() }
                    ?: node.contentDescription?.trim()?.takeIf { it.isNotBlank() }
                    ?: node.viewId?.substringAfterLast("/")?.takeIf { it.isNotBlank() }?.let { "Icon:$it" }
                    ?: if (node.bounds.width() > 0 && node.bounds.height() > 0) "Tap(${node.className.substringAfterLast(".")})" else null
                rawLabel?.let { lbl ->
                    if (node.bounds.width() > 0 && node.bounds.height() > 0) {
                        "${lbl.take(45)} @(${node.bounds.centerX()},${node.bounds.centerY()})"
                    } else lbl
                }
            }.distinct().take(65)
            if (distinctButtons.isNotEmpty()) {
                sb.append("Interactive Buttons / Touch Targets:\n")
                sb.append(distinctButtons.joinToString(", ") { "[$it]" }).append("\n")
            }
        }

        if (editables.isNotEmpty()) {
            sb.append("Input Fields: ").append(editables.take(5).joinToString(", ") {
                val label = it.text?.takeIf { t -> t.isNotBlank() } ?: it.contentDescription?.takeIf { d -> d.isNotBlank() } ?: it.viewId?.substringAfterLast("/") ?: "field"
                if (it.bounds.width() > 0 && it.bounds.height() > 0) {
                    "Input($label @(${it.bounds.centerX()},${it.bounds.centerY()}))"
                } else {
                    "Input($label)"
                }
            }).append("\n")
        }

        val humanDesc = when {
            effectivePackage == "ai.jarvis.app" || effectivePackage.contains("inputmethod", ignoreCase = true) ->
                "Abhi screen par hamari hi chat khuli hui hai! Main screen bilkul saaf dekh sakti hoon 🌸 Koi naya app ya project kholein, main uska content turant summarize kar doongi!"
            effectivePackage.contains("youtube", ignoreCase = true) -> {
                val snippet = contentTexts.firstOrNull { it.length > 5 && !it.contains("YouTube", ignoreCase = true) }?.let { " '$it'" } ?: ""
                "Screen par YouTube app open hai aur video$snippet chal raha hai 🌸"
            }
            effectivePackage.contains("settings", ignoreCase = true) -> {
                val sub = contentTexts.firstOrNull { it.length > 3 && !it.contains("Settings", ignoreCase = true) }?.let { " ($it)" } ?: ""
                "Screen par phone ki Settings$sub khuli hui hain ✨"
            }
            effectivePackage.contains("launcher", ignoreCase = true) ->
                "Phone ki Home screen khuli hui hai 🌸"
            contentTexts.isNotEmpty() -> {
                val cleanSummary = contentTexts.take(2).joinToString(", ")
                "Screen par $friendlyApp khula hua hai, aur mujhe yeh content dikh raha hai: '$cleanSummary' 🌸"
            }
            else ->
                "Screen par $friendlyApp khula hua hai 🌸"
        }

        return ScreenContext(
            packageName = if (effectivePackage.isNotBlank()) effectivePackage else packageName,
            activityName = activityName,
            friendlyAppName = friendlyApp,
            isExcluded = false,
            actionableElementsCount = nodes.size,
            summaryText = sb.toString().trim(),
            humanDescription = humanDesc,
            rawNodes = nodes
        )
    }
}
