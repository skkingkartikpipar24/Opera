package ai.jarvis.app.awareness

import android.graphics.Rect
import android.util.Log

data class EditableFieldSnapshot(
    val currentText: String,
    val viewId: String?,
    val hint: String?,
    val bounds: Rect
)

data class ScreenSnapshot(
    val packageName: String,
    val activityName: String?,
    val summary: String,
    val visibleTexts: List<String>,
    val clickableButtons: List<String>,
    val activeEditableField: EditableFieldSnapshot?,
    val isExcluded: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

class ScreenContextManager {

    companion object {
        private const val TAG = "ScreenContextMgr"
        val instance = ScreenContextManager()
    }

    private var currentSnapshot: ScreenSnapshot? = null

    @Synchronized
    fun updateSnapshot(snapshot: ScreenSnapshot) {
        currentSnapshot = snapshot
    }

    @Synchronized
    fun getSnapshot(): ScreenSnapshot? = currentSnapshot

    /**
     * Resolves contextual references such as:
     * "iska", "isko", "yahan", "ye message", "wahi text", "is paragraph", "us application"
     */
    @Synchronized
    fun resolveContextualReference(query: String): ContextualResolutionResult {
        val snapshot = currentSnapshot
        if (snapshot == null || snapshot.isExcluded) {
            return ContextualResolutionResult(
                resolved = false,
                targetText = null,
                targetField = null,
                clarificationNeeded = "Screen context is not available or restricted."
            )
        }

        val q = query.lowercase().trim()

        // 1. "yahan" / "iska reply" -> Active focused editable text field
        if (q.contains("yahan") || q.contains("is field") || q.contains("input") || q.contains("reply likho") || q.contains("yha")) {
            val field = snapshot.activeEditableField
            if (field != null) {
                return ContextualResolutionResult(
                    resolved = true,
                    targetText = field.currentText,
                    targetField = field,
                    clarificationNeeded = null
                )
            }
        }

        // 2. "ye message" / "iska" / "wahi text" / "is paragraph" -> Most relevant visible text snippet
        if (q.contains("iska") || q.contains("isko") || q.contains("ye message") ||
            q.contains("wahi text") || q.contains("is paragraph") || q.contains("ye simple")
        ) {
            // Pick longest informative visible text (excluding short UI button labels)
            val candidates = snapshot.visibleTexts.filter { it.length > 15 }
            val best = candidates.maxByOrNull { it.length }
            if (best != null) {
                return ContextualResolutionResult(
                    resolved = true,
                    targetText = best,
                    targetField = snapshot.activeEditableField,
                    clarificationNeeded = null
                )
            }
        }

        // 3. Fallback: Full screen visible text context
        if (snapshot.visibleTexts.isNotEmpty()) {
            return ContextualResolutionResult(
                resolved = true,
                targetText = snapshot.summary,
                targetField = snapshot.activeEditableField,
                clarificationNeeded = null
            )
        }

        return ContextualResolutionResult(
            resolved = false,
            targetText = null,
            targetField = null,
            clarificationNeeded = "Kripya batayiye aap kis text ya message ke baare mein baat kar rahe hain?"
        )
    }
}

data class ContextualResolutionResult(
    val resolved: Boolean,
    val targetText: String?,
    val targetField: EditableFieldSnapshot?,
    val clarificationNeeded: String?
)
