package ai.jarvis.app.gemini

import ai.jarvis.app.agent.tool.ToolDefinition
import ai.jarvis.app.agent.tool.ToolRegistry
import org.json.JSONArray
import org.json.JSONObject

object GeminiToolConverter {

    fun buildToolsJson(toolRegistry: ToolRegistry): JSONArray {
        val toolsArray = JSONArray()
        val functionDeclarations = JSONArray()

        val allTools = toolRegistry.getAllTools().filter { toolRegistry.isToolEnabled(it.name) }
        for (tool in allTools) {
            functionDeclarations.put(convertToolToFunctionDeclaration(tool))
        }

        if (functionDeclarations.length() > 0) {
            val toolsObject = JSONObject().apply {
                put("function_declarations", functionDeclarations)
            }
            toolsArray.put(toolsObject)
        }

        return toolsArray
    }

    private fun convertToolToFunctionDeclaration(tool: ToolDefinition): JSONObject {
        val fnObj = JSONObject()
        fnObj.put("name", tool.name)
        fnObj.put("description", tool.description)

        val paramsObj = JSONObject()
        paramsObj.put("type", "OBJECT")

        val propertiesObj = JSONObject()
        val requiredList = JSONArray()

        for (param in tool.parameters) {
            val propObj = JSONObject()
            val geminiType = when (param.type.lowercase()) {
                "string" -> "STRING"
                "boolean", "bool" -> "BOOLEAN"
                "integer", "int", "long" -> "INTEGER"
                "number", "float", "double" -> "NUMBER"
                "array", "list" -> "ARRAY"
                else -> "STRING"
            }
            propObj.put("type", geminiType)
            propObj.put("description", param.description)
            propertiesObj.put(param.name, propObj)

            if (param.isRequired) {
                requiredList.put(param.name)
            }
        }

        paramsObj.put("properties", propertiesObj)
        if (requiredList.length() > 0) {
            paramsObj.put("required", requiredList)
        }

        fnObj.put("parameters", paramsObj)
        return fnObj
    }
}
