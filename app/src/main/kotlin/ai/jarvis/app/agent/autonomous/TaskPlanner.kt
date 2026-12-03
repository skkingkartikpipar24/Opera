package ai.jarvis.app.agent.autonomous

import ai.jarvis.app.appcontrol.AppDiscoveryEngine
import ai.jarvis.app.navigation.NavigationPlanner
import ai.jarvis.app.navigation.NavigationStep

data class AutonomousTaskPlan(
    val taskId: String,
    val userGoal: String,
    val targetApp: String?,
    val steps: List<NavigationStep>
)

class TaskPlanner(
    private val appDiscovery: AppDiscoveryEngine,
    private val navPlanner: NavigationPlanner = NavigationPlanner()
) {

    fun planWorkflow(userDirective: String): AutonomousTaskPlan? {
        val lower = userDirective.lowercase().trim()

        // 1. Calculator math tasks: e.g. "open calculator and calculate 25 + 75", "calculate 10 * 5 in calculator"
        val calcRegex = Regex("""(?:open\s+calculator\s+and\s+(?:calculate|do|type|compute)\s+(.+))|(?:(?:calculate|compute)\s+(.+)\s+in\s+calculator)""")
        val calcMatch = calcRegex.find(lower)
        if (calcMatch != null) {
            val expr = calcMatch.groupValues[1].ifEmpty { calcMatch.groupValues[2] }.trim()
            val steps = planCalculatorWorkflow(expr)
            return AutonomousTaskPlan(
                taskId = "task_calc_${System.currentTimeMillis()}",
                userGoal = userDirective,
                targetApp = "calculator",
                steps = steps
            )
        }

        // 2. Search workflows: e.g. "open youtube and search [for] <query>", "search [for] <query> on/in <app>", "play <query> on youtube"
        val searchRegex = Regex("""(?:open\s+([a-zA-Z0-9]+)\s+and\s+(?:search\s+(?:for\s+)?|play\s+)(.+))|(?:(?:search\s+(?:for\s+)?|play\s+)(.+)\s+(?:on|in)\s+([a-zA-Z0-9]+))""")
        val match = searchRegex.find(lower)
        if (match != null) {
            val appName = match.groupValues[1].ifEmpty { match.groupValues[4] }.trim()
            val query = match.groupValues[2].ifEmpty { match.groupValues[3] }.trim()
            val steps = navPlanner.planSearchWorkflow(appName, query)
            return AutonomousTaskPlan(
                taskId = "task_${System.currentTimeMillis()}",
                userGoal = userDirective,
                targetApp = appName,
                steps = steps
            )
        }

        return null
    }

    private fun planCalculatorWorkflow(expression: String): List<NavigationStep> {
        val steps = mutableListOf<NavigationStep>()
        steps.add(
            NavigationStep(
                stepIndex = 1,
                description = "Launch Calculator application",
                actionType = NavigationStep.ActionType.LAUNCH_APPLICATION,
                targetRole = "app",
                targetParameter = "calculator",
                expectedOutcome = "Calculator application active in foreground"
            )
        )

        val cleanExpr = expression
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("into", "*")
            .replace("times", "*")
            .replace("multiplied by", "*")
            .replace("divided by", "/")
            .replace("by", "/")
            .replace(" ", "")

        var stepIdx = 2
        for (char in cleanExpr) {
            steps.add(
                NavigationStep(
                    stepIndex = stepIdx++,
                    description = "Press key '$char'",
                    actionType = NavigationStep.ActionType.CLICK_ELEMENT,
                    targetRole = "calculator_key",
                    targetParameter = char.toString(),
                    expectedOutcome = "Key '$char' registered"
                )
            )
        }

        steps.add(
            NavigationStep(
                stepIndex = stepIdx,
                description = "Press '=' to compute result",
                actionType = NavigationStep.ActionType.CLICK_ELEMENT,
                targetRole = "calculator_key",
                targetParameter = "=",
                expectedOutcome = "Calculation outcome displayed"
            )
        )

        return steps
    }
}
