package ai.jarvis.app.taskexecution.core

import android.content.Context
import android.util.Log

data class QualityEvaluationResult(
    val isValid: Boolean,
    val score: Float, // 0.0 to 1.0
    val verifiedContent: String,
    val issuesIdentified: List<String> = emptyList()
)

/**
 * AutonomousQualityControlEngine: Implements Section 4 of Core Rearchitecture.
 * Does not blindly accept initial generated outputs; inspects and evaluates results,
 * detects missing requirements or inconsistencies, and preserves verified content.
 */
class AutonomousQualityControlEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "QualityControlEngine"

        @Volatile
        private var instance: AutonomousQualityControlEngine? = null

        fun getInstance(context: Context): AutonomousQualityControlEngine {
            return instance ?: synchronized(this) {
                instance ?: AutonomousQualityControlEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val resourceManager = ContextualResourceManager.getInstance(context)

    /**
     * Evaluates generated text content against user intent and requirements.
     */
    fun evaluateGeneratedContent(
        rawContent: String,
        userRequirement: String,
        sourceService: String
    ): QualityEvaluationResult {
        Log.i(TAG, "Evaluating content from $sourceService for requirements: '$userRequirement'")
        val clean = rawContent.trim()
        val issues = mutableListOf<String>()

        if (clean.isBlank()) {
            issues.add("Generated content is completely empty.")
            return QualityEvaluationResult(isValid = false, score = 0.0f, verifiedContent = "", issuesIdentified = issues)
        }

        // Check for placeholder or error responses
        if (clean.contains("I cannot fulfill", ignoreCase = true) ||
            clean.contains("As an AI", ignoreCase = true) ||
            clean.contains("[Insert ", ignoreCase = true) ||
            clean.contains("Error:", ignoreCase = true)) {
            issues.add("Content contains disclaimer, apology, or unpopulated placeholder.")
        }

        // Check length suitability
        val wordCount = clean.split(Regex("\\s+")).size
        if (userRequirement.contains("script", ignoreCase = true) && wordCount < 10) {
            issues.add("Script output is unexpectedly brief ($wordCount words).")
        }

        val isValid = issues.isEmpty()
        val score = if (isValid) 1.0f else (1.0f - (issues.size * 0.3f)).coerceAtLeast(0.2f)

        if (isValid) {
            // Save and verify in ContextualResourceManager
            resourceManager.setActiveGeneratedContent(
                text = clean,
                sourceService = sourceService,
                promptContext = userRequirement,
                isVerified = true
            )
            Log.i(TAG, "Content successfully verified and preserved in contextual resource manager.")
        }

        return QualityEvaluationResult(
            isValid = isValid,
            score = score,
            verifiedContent = clean,
            issuesIdentified = issues
        )
    }
}
