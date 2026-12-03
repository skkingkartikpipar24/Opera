package ai.jarvis.app.game

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log
import ai.jarvis.app.game.model.InstalledGameInfo

/**
 * GameCompanionEngine: Discovers real mobile games installed on the user's phone
 * (e.g. Minecraft, Subway Surfers), launches them, and assists the user with
 * game strategy, crafting guides, and companion banter.
 */
class GameCompanionEngine(
    private val context: Context,
    val sessionManager: GameSessionManager = GameSessionManager(context)
) {

    companion object {
        private const val TAG = "GameCompanionEngine"
        const val MINECRAFT_PACKAGE = "com.mojang.minecraftpe"

        val POPULAR_GAME_KEYWORDS = listOf(
            "minecraft", "subway", "game", "runner", "chess", "ludo", "candy", "puzzle", "carrom",
            "bgmi", "pubg", "freefire", "asphalt", "racing", "temple", "cricket", "clash", "billiards"
        )
    }

    /**
     * Scans installed applications on the device to discover real mobile games.
     */
    fun discoverInstalledGames(): List<InstalledGameInfo> {
        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val games = mutableListOf<InstalledGameInfo>()

        for (app in installedApps) {
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val pkg = app.packageName.lowercase()
            val label = pm.getApplicationLabel(app).toString()
            val isMinecraft = pkg == MINECRAFT_PACKAGE || label.contains("minecraft", ignoreCase = true)

            val isGameCategory = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                app.category == ApplicationInfo.CATEGORY_GAME
            } else false

            val hasGameKeyword = POPULAR_GAME_KEYWORDS.any {
                label.lowercase().contains(it) || pkg.contains(it)
            }

            if (!isSystem && (isGameCategory || hasGameKeyword || isMinecraft)) {
                games.add(
                    InstalledGameInfo(
                        appName = label,
                        packageName = app.packageName,
                        isMinecraft = isMinecraft,
                        category = if (isMinecraft) "Sandbox" else "Game"
                    )
                )
            }
        }

        // Ensure Minecraft is placed at the top if present
        games.sortByDescending { it.isMinecraft }

        Log.i(TAG, "Discovered ${games.size} installed mobile games on device.")
        return games
    }

    fun isMinecraftInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo(MINECRAFT_PACKAGE, 0)
            true
        } catch (_: Exception) {
            discoverInstalledGames().any { it.isMinecraft }
        }
    }

    /**
     * Launches an installed real mobile game application.
     */
    fun launchGame(gameNameOrPkg: String): Boolean {
        val pm = context.packageManager
        val clean = gameNameOrPkg.trim().lowercase()

        val pkgToLaunch = if (clean.contains("minecraft") || clean == "mc") {
            MINECRAFT_PACKAGE
        } else {
            val discovered = discoverInstalledGames()
            val match = discovered.firstOrNull {
                it.appName.contains(gameNameOrPkg, ignoreCase = true) ||
                        it.packageName.equals(gameNameOrPkg, ignoreCase = true)
            }
            match?.packageName ?: gameNameOrPkg
        }

        val launchIntent = pm.getLaunchIntentForPackage(pkgToLaunch)
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            sessionManager.trackGameLaunch(pkgToLaunch, gameNameOrPkg)
            Log.i(TAG, "Successfully launched mobile game: $pkgToLaunch")
            true
        } else {
            Log.w(TAG, "No launch intent found for game: $pkgToLaunch")
            false
        }
    }

    /**
     * Provides gameplay tips, crafting recipes, and survival guides for real mobile games.
     */
    fun getMinecraftCompanionTip(): String {
        val tips = listOf(
            "Diamonds are most common at Y=-58! Strip-mine with a Fortune III pickaxe for max diamond drops 💎⛏️",
            "To build a Nether portal, you need at least 10 Obsidian blocks (4x5 frame) and Flint & Steel to ignite it! 🔥",
            "In the Nether, piglins won't attack you if you're wearing at least one piece of gold armor! 👑",
            "Tame wolves with bones and cats with raw cod or salmon to keep creepers away from your base! 🐱🐺",
            "Water bucket is your best friend: it cancels fall damage, turns lava into obsidian, and lets you climb walls! 🪣✨"
        )
        return tips.random()
    }
}
