package ai.jarvis.app.navigation

import ai.jarvis.app.accessibility.AccessibleNode

class UIElementMatcher {

    fun matchElement(
        nodes: List<AccessibleNode>,
        targetRole: String,
        targetKeyword: String? = null
    ): AccessibleNode? {
        val keyword = targetKeyword?.lowercase()?.trim()

        return when (targetRole.lowercase()) {
            "search_button", "search_icon" -> {
                // Find node by search content-description, text, or id, whether on ImageView or container
                nodes.firstOrNull {
                    val desc = it.contentDescription?.lowercase() ?: ""
                    val text = it.text?.lowercase() ?: ""
                    val id = it.viewId?.lowercase() ?: ""
                    desc.contains("search") || text.contains("search") || id.contains("search") || id.contains("menu_item_1")
                }
            }
            "search_bar", "search_box", "search_input" -> {
                // Find search EditText or container
                nodes.firstOrNull { it.isEditable && (it.text?.lowercase()?.contains("search") == true || it.contentDescription?.lowercase()?.contains("search") == true || it.viewId?.lowercase()?.contains("search") == true) }
                    ?: nodes.firstOrNull { it.isEditable }
                    ?: nodes.firstOrNull { (it.contentDescription?.lowercase()?.contains("search") == true || it.text?.lowercase()?.contains("search") == true) }
            }
            "calculator_key" -> {
                if (keyword != null) {
                    val keySymbols = when (keyword) {
                        "*" -> listOf("*", "×", "x", "mul", "multiply")
                        "/" -> listOf("/", "÷", "div", "divide")
                        "+" -> listOf("+", "add", "plus")
                        "-" -> listOf("-", "−", "sub", "minus")
                        "=" -> listOf("=", "eq", "equal", "equals", "result")
                        else -> listOf(keyword)
                    }
                    nodes.firstOrNull { node ->
                        val text = node.text?.lowercase()?.trim() ?: ""
                        val desc = node.contentDescription?.lowercase()?.trim() ?: ""
                        val id = node.viewId?.lowercase()?.trim() ?: ""
                        keySymbols.any { sym ->
                            text == sym || desc == sym || desc.contains(sym) ||
                                    id.endsWith(sym) || id.endsWith("btn_$sym") ||
                                    id.endsWith("digit_$sym") || id.endsWith("op_$sym") ||
                                    id.endsWith("digit$sym")
                        }
                    }
                } else null
            }
            "button" -> {
                if (keyword != null) {
                    nodes.firstOrNull { it.isClickable && (it.text?.lowercase()?.contains(keyword) == true || it.contentDescription?.lowercase()?.contains(keyword) == true) }
                } else {
                    nodes.firstOrNull { it.isClickable }
                }
            }
            "editable", "text_field" -> {
                if (keyword != null) {
                    nodes.firstOrNull { it.isEditable && (it.text?.lowercase()?.contains(keyword) == true || it.contentDescription?.lowercase()?.contains(keyword) == true) }
                } else {
                    nodes.firstOrNull { it.isEditable }
                }
            }
            "clickable_text" -> {
                if (keyword != null) {
                    nodes.firstOrNull {
                        it.text?.lowercase()?.contains(keyword) == true || it.contentDescription?.lowercase()?.contains(keyword) == true
                    }
                } else null
            }
            else -> {
                if (keyword != null) {
                    nodes.firstOrNull {
                        it.text?.lowercase()?.contains(keyword) == true || it.contentDescription?.lowercase()?.contains(keyword) == true
                    }
                } else null
            }
        }
    }
}
