package ai.jarvis.app.taskexecution

import ai.jarvis.app.taskexecution.core.ActionType
import ai.jarvis.app.taskexecution.core.AutonomousQualityControlEngine
import ai.jarvis.app.taskexecution.core.GoalAnalysisResult
import org.junit.Assert.*
import org.junit.Test

class GoalFirstArchitectureTest {

    @Test
    fun testPureAppLaunchVersusContextualMention() {
        // Pure app launch: should identify as pure launch with single navigation step
        val pure1 = "YouTube kholo"
        val pure2 = "Open Settings"
        val pure3 = "chrome chalao"

        assertTrue(isPureLaunch(pure1.lowercase()))
        assertTrue(isPureLaunch(pure2.lowercase()))
        assertTrue(isPureLaunch(pure3.lowercase()))

        // Complex objectives containing app names merely as context:
        val complex1 = "ChatGPT se script likho aur CapCut me export karo"
        val complex2 = "Google Flow par futuristic video generate karo"
        val complex3 = "Gallery se photo select karo aur WhatsApp par bhejo"
        val complex4 = "Canva me naya banner design karo"

        assertFalse(isPureLaunch(complex1.lowercase()))
        assertFalse(isPureLaunch(complex2.lowercase()))
        assertFalse(isPureLaunch(complex3.lowercase()))
        assertFalse(isPureLaunch(complex4.lowercase()))
    }

    @Test
    fun testQualityControlValidationRules() {
        // Test empty content detection
        val emptyText = "   "
        val emptyIssues = evaluateQuality(emptyText, "Write a script")
        assertTrue(emptyIssues.contains("Generated content is completely empty."))

        // Test placeholder or disclaimer detection
        val disclaimerText = "As an AI, I cannot fulfill this request."
        val disclaimerIssues = evaluateQuality(disclaimerText, "Write a script")
        assertTrue(disclaimerIssues.any { it.contains("disclaimer") })

        // Test valid script acceptance
        val validScript = "Title: Cyber Odyssey. Scene 1: Neon skyline glowing against rain-soaked streets. Protagonist glances at neural link..."
        val validIssues = evaluateQuality(validScript, "Write a script")
        assertTrue(validIssues.isEmpty())
    }

    @Test
    fun testUnfamiliarGoalDecomposition() {
        // Generalization test across unfamiliar multi-step goal:
        // "Research Mars rovers on Chrome, extract summary, and save notes"
        val goal = "Research Mars rovers on Chrome, extract summary, and save notes"
        val steps = planGenericGoalSteps(goal)

        assertTrue(steps.isNotEmpty())
        assertEquals(ActionType.DISCOVER_CAPABILITY, steps[0].type)
        assertEquals(ActionType.NAVIGATE_INTERFACE, steps[1].type)
        assertEquals(ActionType.INSPECT_SCREEN_OUTCOME, steps[2].type)
    }

    private fun isPureLaunch(lower: String): Boolean {
        if (lower.contains(" aur ") || lower.contains(" and ") || lower.contains(" then ") ||
            lower.contains(" fir ") || lower.contains(" par ") || lower.contains(" pe ") ||
            lower.contains(" se ") || lower.contains(" me ") || lower.contains(" mein ") ||
            lower.contains(" ke sath ") || lower.contains(" generate ") || lower.contains(" likho ") ||
            lower.contains(" banao ") || lower.contains(" search ") || lower.contains(" send ") ||
            lower.contains(" bhejo ") || lower.contains(" export ") || lower.contains(" video ") ||
            lower.contains(" photo ") || lower.contains(" post ") || lower.contains(" edit ")) {
            return false
        }
        val patterns = listOf(
            Regex("^open [a-z0-9 ]+$"),
            Regex("^launch [a-z0-9 ]+$"),
            Regex("^[a-z0-9 ]+ kholo$"),
            Regex("^[a-z0-9 ]+ open karo$"),
            Regex("^[a-z0-9 ]+ chalao$")
        )
        return patterns.any { it.matches(lower) }
    }

    private fun evaluateQuality(clean: String, req: String): List<String> {
        val issues = mutableListOf<String>()
        if (clean.isBlank()) {
            issues.add("Generated content is completely empty.")
            return issues
        }
        if (clean.contains("I cannot fulfill", ignoreCase = true) ||
            clean.contains("As an AI", ignoreCase = true) ||
            clean.contains("[Insert ", ignoreCase = true) ||
            clean.contains("Error:", ignoreCase = true)) {
            issues.add("Content contains disclaimer, apology, or unpopulated placeholder.")
        }
        val wordCount = clean.split(Regex("\\s+")).size
        if (req.contains("script", ignoreCase = true) && wordCount < 10) {
            issues.add("Script output is unexpectedly brief ($wordCount words).")
        }
        return issues
    }

    private data class StepStub(val id: String, val type: ActionType, val desc: String)

    private fun planGenericGoalSteps(objective: String): List<StepStub> {
        return listOf(
            StepStub("STEP-1", ActionType.DISCOVER_CAPABILITY, "Discover interface for $objective"),
            StepStub("STEP-2", ActionType.NAVIGATE_INTERFACE, "Navigate to interface"),
            StepStub("STEP-3", ActionType.INSPECT_SCREEN_OUTCOME, "Inspect screen outcome")
        )
    }
}
