package ai.jarvis.app.agent.tool

sealed interface ValidationResult {
    data class Valid(val sanitizedArguments: Map<String, Any?>) : ValidationResult
    data class Invalid(val reason: String) : ValidationResult
}

object ToolArgumentValidator {

    fun validateArguments(tool: ToolDefinition, rawArguments: Map<String, Any?>): ValidationResult {
        val sanitized = mutableMapOf<String, Any?>()

        // 1. Check all required parameters are provided
        for (param in tool.parameters) {
            val value = rawArguments[param.name]
            if (param.isRequired && (value == null || (value is String && value.isBlank()))) {
                return ValidationResult.Invalid("Missing required parameter: '${param.name}' (${param.description})")
            }

            if (value != null) {
                // Security checks
                if (value is String) {
                    // Path traversal prevention
                    if (value.contains("../") || value.contains("..\\")) {
                        return ValidationResult.Invalid("Security violation: Path traversal patterns ('..') are strictly prohibited.")
                    }

                    // Shell command injection protection
                    val prohibitedSubstrings = listOf("rm -rf", "su ", "chmod", "setprop", "getprop", "|", ";", "&&")
                    if (prohibitedSubstrings.any { value.contains(it, ignoreCase = true) }) {
                        return ValidationResult.Invalid("Security violation: Raw shell command syntax detected.")
                    }

                    // Specific format validations
                    if (param.name == "package_name") {
                        if (!Regex("^[a-zA-Z0-9_.]+$").matches(value)) {
                            return ValidationResult.Invalid("Invalid package name format: '$value'")
                        }
                    } else if (param.name == "phone_number") {
                        val cleaned = value.replace(Regex("[^0-9+]"), "")
                        if (cleaned.length < 3) {
                            return ValidationResult.Invalid("Invalid phone number format: '$value'")
                        }
                    }
                }
                sanitized[param.name] = value
            } else if (param.defaultValue != null) {
                sanitized[param.name] = param.defaultValue
            }
        }

        return ValidationResult.Valid(sanitized)
    }
}
