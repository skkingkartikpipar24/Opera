package ai.jarvis.app.taskexecution.workflows

import android.content.Context
import android.content.Intent
import android.util.Log
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.game.GameCompanionEngine
import kotlinx.coroutines.delay

/**
 * GameTaskWorkflow: Autonomous screen control & game playing engine.
 * Supports Minecraft PE, Subway Surfers, and universal game controls.
 */
class GameTaskWorkflow(private val context: Context) {

    companion object {
        private const val TAG = "GameTaskWorkflow"
        const val MINECRAFT_PKG = "com.mojang.minecraftpe"
        const val SUBWAY_PKG = "com.kiloo.subwaysurf"
    }

    private val companionEngine = GameCompanionEngine(context)

    /**
     * Executes game playing directives using coordinate gestures and accessibility controls.
     */
    suspend fun execute(directive: String): String {
        val lower = directive.lowercase().trim()

        // 1. Subway Surfers controls
        if (lower.contains("subway") || lower.contains("surfers")) {
            if (lower.contains("khelo") || lower.contains("start") || lower.contains("open") || lower.contains("chalao")) {
                launchApp(SUBWAY_PKG)
                delay(2000L)
                JarvisAccessibilityService.clickCoordinates(540f, 1500f) // Tap to start
                return "Subway Surfers start kar diya hai! Jump, slide ya turn karne ke liye boliye 🏃‍♂️🌸"
            }
        }

        // Direct In-Game Gestures (Subway Surfers & Runners)
        if (lower.contains("jump") || lower.contains("kudo") || lower.contains("uchlo")) {
            JarvisAccessibilityService.swipe(540f, 1600f, 540f, 800f, 250L) // Swipe UP
            return "Jump action executed! ⬆️🌸"
        }
        if (lower.contains("slide") || lower.contains("niche jao") || lower.contains("duck")) {
            JarvisAccessibilityService.swipe(540f, 1000f, 540f, 1800f, 250L) // Swipe DOWN
            return "Slide action executed! ⬇️🌸"
        }
        if (lower.contains("left jao") || lower.contains("left turn") || lower == "left") {
            JarvisAccessibilityService.swipe(700f, 1400f, 300f, 1400f, 250L) // Swipe LEFT
            return "Left turn executed! ⬅️🌸"
        }
        if (lower.contains("right jao") || lower.contains("right turn") || lower == "right") {
            JarvisAccessibilityService.swipe(300f, 1400f, 700f, 1400f, 250L) // Swipe RIGHT
            return "Right turn executed! ➡️🌸"
        }

        // 2. Minecraft PE controls
        if (lower.contains("minecraft")) {
            if (lower.contains("khelo") || lower.contains("start") || lower.contains("open") || lower.contains("chalao")) {
                launchApp(MINECRAFT_PKG)
                delay(3000L)
                // Click Play button
                val playNode = JarvisAccessibilityService.findNodeByKeyword("Play")
                if (playNode != null) {
                    playNode.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                } else {
                    JarvisAccessibilityService.clickCoordinates(540f, 1100f)
                }
                return "Minecraft PE launch karke Play trigger kar diya hai! Aage chalne ya attack ke liye boliye ⛏️🌸"
            }
        }

        // Minecraft Actions
        if (lower.contains("aage chalo") || lower.contains("aage badho") || lower.contains("forward") || lower.contains("walk")) {
            // Hold forward D-pad on left side
            JarvisAccessibilityService.holdCoordinates(280f, 1850f, 1500L)
            return "Character aage badh raha hai ⛏️🌸"
        }
        if (lower.contains("attack") || lower.contains("maro") || lower.contains("hit") || lower.contains("block todo") || lower.contains("dig")) {
            // Long press in center of screen to mine/attack
            JarvisAccessibilityService.holdCoordinates(1080f / 2f, 2412f / 2f, 1200L)
            return "Block mining / attack action perform kiya ⛏️🌸"
        }
        if (lower.contains("inventory") || lower.contains("crafting")) {
            // Tap inventory dots (...) in Minecraft hotbar
            JarvisAccessibilityService.clickCoordinates(950f, 2250f)
            return "Inventory open kar di gayi hai 🌸"
        }

        // 3. Universal Game Button Controls: Play, Retry, Claim, Start, Resume
        val gameActionKeywords = listOf("play", "start", "continue", "retry", "claim", "resume", "tap to play", "next", "ok")
        for (kw in gameActionKeywords) {
            if (lower.contains(kw)) {
                val node = JarvisAccessibilityService.findNodeByKeyword(kw)
                if (node != null) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    return "Game me '$kw' trigger kar diya hai 🎮🌸"
                }
            }
        }

        // Fallback: tap screen center
        JarvisAccessibilityService.clickCoordinates(540f, 1200f)
        return "Screen par game action tap execute kiya 🎮🌸"
    }

    private fun launchApp(packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(intent)
        }
    }
}
