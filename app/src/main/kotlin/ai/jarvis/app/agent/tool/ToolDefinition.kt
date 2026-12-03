package ai.jarvis.app.agent.tool

enum class RiskLevel(val level: Int, val title: String, val badgeText: String) {
    LEVEL_1(1, "Low Risk / Reversible", "LEVEL 1 // SAFE"),
    LEVEL_2(2, "Permission-Protected", "LEVEL 2 // GUARDED"),
    LEVEL_3(3, "External / Destructive", "LEVEL 3 // CONFIRMATION REQ"),
    LEVEL_4(4, "Prohibited / Security Violation", "LEVEL 4 // REJECTED")
}

enum class ToolCategory(val displayName: String, val code: String) {
    APPLICATIONS("Applications", "APP"),
    NOTIFICATIONS("Notifications", "NOT"),
    CONTACTS("Contacts", "CON"),
    PHONE("Phone & Dialer", "TEL"),
    MESSAGES("Messaging", "MSG"),
    CAMERA("Camera & Vision", "CAM"),
    FILES("Files & Storage", "FIL"),
    LOCATION("Location & Radar", "LOC"),
    CALENDAR("Calendar & Agenda", "CAL"),
    SYSTEM("System & Telemetry", "SYS"),
    ACCESSIBILITY("Assistive Actions", "A11Y")
}

data class ToolParameter(
    val name: String,
    val type: String, // "string", "number", "boolean", "integer"
    val description: String,
    val isRequired: Boolean = true,
    val defaultValue: Any? = null
)

data class ToolDefinition(
    val name: String,
    val description: String,
    val category: ToolCategory,
    val riskLevel: RiskLevel,
    val requiredPermissions: List<String> = emptyList(),
    val requiredSpecialAccess: String? = null,
    val parameters: List<ToolParameter> = emptyList(),
    val isConfirmationRequired: Boolean = false,
    var isEnabled: Boolean = true
)
