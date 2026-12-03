package ai.jarvis.app.input

import ai.jarvis.app.accessibility.AccessibleNode

class TextFieldInspector {

    data class FieldCapabilities(
        val isEditable: Boolean,
        val isPassword: Boolean,
        val isFocused: Boolean,
        val existingText: String,
        val hint: String?,
        val canSetText: Boolean
    )

    fun inspectField(node: AccessibleNode): FieldCapabilities {
        val isEditable = node.isEditable
        val isPassword = node.isPassword
        val existingText = node.text ?: ""
        val hint = node.contentDescription

        return FieldCapabilities(
            isEditable = isEditable,
            isPassword = isPassword,
            isFocused = node.isFocused,
            existingText = existingText,
            hint = hint,
            canSetText = isEditable && !isPassword
        )
    }
}
