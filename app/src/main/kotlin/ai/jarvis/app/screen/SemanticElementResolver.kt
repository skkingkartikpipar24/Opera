package ai.jarvis.app.screen

import ai.jarvis.app.accessibility.AccessibleNode
import android.util.Log

class SemanticElementResolver(
    private val hierarchyAnalyzer: UIHierarchyAnalyzer = UIHierarchyAnalyzer()
) {

    companion object {
        private const val TAG = "SemanticElementResolver"
    }

    /**
     * Resolves the best matching semantic UI element for the user's objective.
     * Enforces the confidence policy: HIGH, MEDIUM, LOW, AMBIGUOUS.
     * Guaranteed: Never selects profile avatars when searching for contacts or chat rows.
     */
    fun resolveElement(
        nodes: List<AccessibleNode>,
        targetRole: String,
        targetKeyword: String?
    ): SemanticTargetElement? {
        val keyword = targetKeyword?.lowercase()?.trim()

        when (targetRole.lowercase()) {
            "chat_row", "contact", "contact_row", "chat" -> {
                if (keyword.isNullOrBlank()) return null
                return resolveChatRow(nodes, keyword)
            }
            "search_bar", "search_box", "search_input" -> {
                return resolveSearchBar(nodes)
            }
            "send_button", "send" -> {
                return resolveSendButton(nodes)
            }
            "call_button", "call" -> {
                return resolveCallButton(nodes)
            }
            else -> {
                if (keyword != null) {
                    return resolveGeneralElement(nodes, keyword)
                }
                return null
            }
        }
    }

    private fun resolveChatRow(nodes: List<AccessibleNode>, contactKeyword: String): SemanticTargetElement? {
        val candidates = mutableListOf<Pair<AccessibleNode, Float>>()

        for (node in nodes) {
            // RULE: NEVER click profile avatar when user requested a chat row!
            if (hierarchyAnalyzer.isProfileAvatar(node)) {
                Log.d(TAG, "Excluded profile avatar for keyword '$contactKeyword': desc='${node.contentDescription}'")
                continue
            }

            val text = node.text?.lowercase() ?: ""
            val desc = node.contentDescription?.lowercase() ?: ""

            var score = 0f
            if (text == contactKeyword) {
                score += 1.0f
            } else if (text.contains(contactKeyword)) {
                score += 0.8f
            } else if (desc == contactKeyword) {
                score += 0.9f
            } else if (desc.contains(contactKeyword)) {
                score += 0.7f
            }

            if (score > 0f) {
                // Resolve the surrounding clickable row container so we click the entire row
                val clickableRow = hierarchyAnalyzer.findClickableRowContainer(node)
                candidates.add(clickableRow to score)
            }
        }

        if (candidates.isEmpty()) {
            return null
        }

        // Deduplicate candidates by bounds
        val distinct = candidates.distinctBy { it.first.bounds }

        if (distinct.size == 1) {
            val (node, score) = distinct[0]
            val conf = if (score >= 0.8f) ActionConfidence.HIGH else ActionConfidence.MEDIUM
            return SemanticTargetElement(
                node = node,
                resolvedClickableNode = node,
                role = SemanticRole.CHAT_ROW,
                label = node.text ?: node.contentDescription ?: contactKeyword,
                confidence = conf,
                score = score,
                rationale = "Found unique matching chat row for '$contactKeyword'"
            )
        }

        // Multiple candidates with same keyword -> Ambiguous!
        val topScore = distinct.maxOf { it.second }
        val topMatches = distinct.filter { it.second == topScore }
        if (topMatches.size > 1) {
            return SemanticTargetElement(
                node = topMatches[0].first,
                resolvedClickableNode = topMatches[0].first,
                role = SemanticRole.CHAT_ROW,
                label = contactKeyword,
                confidence = ActionConfidence.AMBIGUOUS,
                score = topScore,
                rationale = "Multiple contacts match '$contactKeyword'. Clarification needed."
            )
        }

        val best = topMatches.first()
        return SemanticTargetElement(
            node = best.first,
            resolvedClickableNode = best.first,
            role = SemanticRole.CHAT_ROW,
            label = best.first.text ?: best.first.contentDescription ?: contactKeyword,
            confidence = ActionConfidence.MEDIUM,
            score = best.second,
            rationale = "Selected highest scoring contact row among ${distinct.size} candidates"
        )
    }

    private fun resolveSearchBar(nodes: List<AccessibleNode>): SemanticTargetElement? {
        val node = nodes.firstOrNull { it.isEditable && (it.contentDescription?.lowercase()?.contains("search") == true || it.viewId?.lowercase()?.contains("search") == true) }
            ?: nodes.firstOrNull { it.isEditable }
            ?: nodes.firstOrNull { (it.contentDescription?.lowercase()?.contains("search") == true || it.text?.lowercase()?.contains("search") == true) && it.isClickable }

        if (node != null) {
            return SemanticTargetElement(
                node = node,
                resolvedClickableNode = node,
                role = SemanticRole.SEARCH_BAR,
                label = "Search Bar",
                confidence = ActionConfidence.HIGH,
                score = 0.95f,
                rationale = "Identified search input field in hierarchy"
            )
        }
        return null
    }

    private fun resolveSendButton(nodes: List<AccessibleNode>): SemanticTargetElement? {
        val node = nodes.firstOrNull {
            val desc = it.contentDescription?.lowercase() ?: ""
            val id = it.viewId?.lowercase() ?: ""
            (desc.contains("send") || id.contains("send") || desc.contains("bhejo")) && it.isClickable
        }

        if (node != null) {
            return SemanticTargetElement(
                node = node,
                resolvedClickableNode = node,
                role = SemanticRole.SEND_BUTTON,
                label = "Send Button",
                confidence = ActionConfidence.HIGH,
                score = 0.98f,
                rationale = "Identified send action button"
            )
        }
        return null
    }

    private fun resolveCallButton(nodes: List<AccessibleNode>): SemanticTargetElement? {
        val node = nodes.firstOrNull {
            val desc = it.contentDescription?.lowercase() ?: ""
            val id = it.viewId?.lowercase() ?: ""
            (desc.contains("voice call") || desc.contains("call") || id.contains("call")) && it.isClickable
        }

        if (node != null) {
            return SemanticTargetElement(
                node = node,
                resolvedClickableNode = node,
                role = SemanticRole.CALL_BUTTON,
                label = "Call Button",
                confidence = ActionConfidence.HIGH,
                score = 0.92f,
                rationale = "Identified direct call button"
            )
        }
        return null
    }

    private fun resolveGeneralElement(nodes: List<AccessibleNode>, keyword: String): SemanticTargetElement? {
        val clickableMatches = nodes.filter {
            if (hierarchyAnalyzer.isProfileAvatar(it)) return@filter false
            val text = it.text?.lowercase() ?: ""
            val desc = it.contentDescription?.lowercase() ?: ""
            (text.contains(keyword) || desc.contains(keyword)) && it.isClickable
        }
        val allMatches = if (clickableMatches.isNotEmpty()) clickableMatches else nodes.filter {
            if (hierarchyAnalyzer.isProfileAvatar(it)) return@filter false
            val text = it.text?.lowercase() ?: ""
            val desc = it.contentDescription?.lowercase() ?: ""
            (text.contains(keyword) || desc.contains(keyword)) && it.bounds.width() > 0 && it.bounds.height() > 0
        }

        if (allMatches.isEmpty()) return null

        // Prefer exact match first, then shortest matching label (avoids whole-paragraph matches)
        val best = allMatches.sortedWith(
            compareByDescending<AccessibleNode> {
                val t = it.text?.lowercase()?.trim() ?: ""
                val d = it.contentDescription?.lowercase()?.trim() ?: ""
                t == keyword || d == keyword
            }.thenByDescending { it.isClickable }
                .thenBy { (it.text?.takeIf { s -> s.isNotBlank() } ?: it.contentDescription ?: "").length }
        ).first()

        val label = best.text?.takeIf { it.isNotBlank() }
            ?: best.contentDescription?.takeIf { it.isNotBlank() }
            ?: keyword

        return SemanticTargetElement(
            node = best,
            resolvedClickableNode = best,
            role = SemanticRole.GENERAL_BUTTON,
            label = label,
            confidence = ActionConfidence.HIGH,
            score = if (best.isClickable) 0.90f else 0.80f,
            rationale = "Matched element '$label' (clickable=${best.isClickable}; AccessibilityActionExecutor handles clickable parent/bounds tap)"
        )
    }
}
