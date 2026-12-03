package ai.jarvis.app.game.model

/**
 * Information regarding a real mobile game installed on the device.
 */
data class InstalledGameInfo(
    val appName: String,
    val packageName: String,
    val isMinecraft: Boolean = false,
    val category: String = "Game"
)

/**
 * State representing active companion session with an installed mobile game.
 */
data class MobileGameSession(
    val packageName: String,
    val gameTitle: String,
    val isMinecraft: Boolean = false,
    val sessionStartTime: Long = System.currentTimeMillis()
)
