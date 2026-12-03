package ai.jarvis.app.game

import android.content.Context
import android.util.Log
import ai.jarvis.app.game.model.MobileGameSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * GameSessionManager: Tracks active installed mobile game sessions (e.g. Minecraft, Subway Surfers)
 * and records gaming activity.
 */
class GameSessionManager(
    private val context: Context
) {

    companion object {
        private const val TAG = "GameSessionMgr"
    }

    private val _activeSession = MutableStateFlow<MobileGameSession?>(null)
    val activeSession: StateFlow<MobileGameSession?> = _activeSession.asStateFlow()

    fun trackGameLaunch(packageName: String, gameTitle: String) {
        val isMc = packageName.contains("minecraft", ignoreCase = true) || gameTitle.contains("minecraft", ignoreCase = true)
        val session = MobileGameSession(
            packageName = packageName,
            gameTitle = gameTitle,
            isMinecraft = isMc
        )
        _activeSession.value = session
        Log.i(TAG, "Active installed mobile game session started: $gameTitle ($packageName)")
    }

    fun getActiveSession(): MobileGameSession? = _activeSession.value

    fun endSession() {
        _activeSession.value = null
    }
}
