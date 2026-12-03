package ai.jarvis.app.navigation

data class NavigationStep(
    val stepIndex: Int,
    val description: String,
    val actionType: ActionType,
    val targetRole: String,
    val targetParameter: String? = null,
    val expectedOutcome: String
) {
    enum class ActionType {
        LAUNCH_APPLICATION,
        WAIT_FOR_ELEMENT,
        CLICK_ELEMENT,
        ENTER_TEXT,
        SUBMIT_INPUT,
        SCROLL,
        GLOBAL_ACTION,
        VERIFY_STATE
    }
}

class NavigationPlanner {

    fun planSearchWorkflow(appName: String, searchQuery: String): List<NavigationStep> {
        return listOf(
            NavigationStep(
                stepIndex = 1,
                description = "Launch $appName application",
                actionType = NavigationStep.ActionType.LAUNCH_APPLICATION,
                targetRole = "app",
                targetParameter = appName,
                expectedOutcome = "Application launched into foreground"
            ),
            NavigationStep(
                stepIndex = 2,
                description = "Locate and activate search interface",
                actionType = NavigationStep.ActionType.CLICK_ELEMENT,
                targetRole = "search_button",
                targetParameter = "search",
                expectedOutcome = "Search input field becomes active and visible"
            ),
            NavigationStep(
                stepIndex = 3,
                description = "Enter query '$searchQuery' into search field",
                actionType = NavigationStep.ActionType.ENTER_TEXT,
                targetRole = "search_input",
                targetParameter = searchQuery,
                expectedOutcome = "Search text entered successfully"
            ),
            NavigationStep(
                stepIndex = 4,
                description = "Submit search query",
                actionType = NavigationStep.ActionType.SUBMIT_INPUT,
                targetRole = "submit_button",
                targetParameter = null,
                expectedOutcome = "Search results loaded on screen"
            ),
            NavigationStep(
                stepIndex = 5,
                description = "Verify search results displayed",
                actionType = NavigationStep.ActionType.VERIFY_STATE,
                targetRole = "results",
                targetParameter = searchQuery,
                expectedOutcome = "Screen contains results matching query"
            )
        )
    }
}
