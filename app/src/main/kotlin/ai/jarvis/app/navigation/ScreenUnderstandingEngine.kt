package ai.jarvis.app.navigation

import ai.jarvis.app.accessibility.AccessibleNode
import ai.jarvis.app.accessibility.ScreenContext

enum class ScreenType {
    HOME_LAUNCHER,
    SEARCH_INTERFACE,
    MEDIA_PLAYER,
    MESSAGING_CHAT,
    SETTINGS_LIST,
    GENERIC_CONTENT,
    UNKNOWN
}

class ScreenUnderstandingEngine {

    fun determineScreenType(context: ScreenContext): ScreenType {
        val pkg = context.packageName?.lowercase() ?: ""
        val summary = context.summaryText.lowercase()

        return when {
            pkg.contains("launcher") || summary.contains("launcher") -> ScreenType.HOME_LAUNCHER
            summary.contains("search") || summary.contains("query") -> ScreenType.SEARCH_INTERFACE
            pkg.contains("youtube") || summary.contains("play") || summary.contains("video") -> ScreenType.MEDIA_PLAYER
            pkg.contains("message") || pkg.contains("sms") || summary.contains("chat") -> ScreenType.MESSAGING_CHAT
            pkg.contains("settings") -> ScreenType.SETTINGS_LIST
            else -> ScreenType.GENERIC_CONTENT
        }
    }
}
