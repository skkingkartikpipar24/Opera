package ai.jarvis.app.selfmod

import android.content.Context
import android.util.Log
import ai.jarvis.app.agent.executor.ActionExecutionResult
import ai.jarvis.app.agent.executor.ActionExecutor
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.floating.LiveCaptionManager
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class DynamicSkillStep(
    val tool: String,
    val args: Map<String, Any?>
)

data class DynamicSkill(
    val id: String,
    val name: String,
    val description: String,
    val triggers: List<String>,
    val steps: List<DynamicSkillStep>,
    val responseTemplate: String,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class CommandPatch(
    val id: String,
    val pattern: String,
    val matchType: String = "contains", // "exact", "contains", "regex"
    val targetTool: String,             // tool name OR "route_to_gemini"
    val args: Map<String, Any?> = emptyMap(),
    val responseTemplate: String = "",
    val enabled: Boolean = true
)

/**
 * Real persistent runtime system workspace (`filesDir/opera_system/`).
 * Allows OPERA to create, edit, inspect, and hot-apply her own skill modules,
 * behavioral rules, UI configuration (`ui_theme.json`), and living capabilities manifest.
 */
class OperaSystemFileManager private constructor(private val context: Context) {

    private val rootDir = File(context.applicationContext.filesDir, "opera_system").apply { mkdirs() }
    private val skillsDir = File(rootDir, "skills").apply { mkdirs() }
    private val rulesDir = File(rootDir, "rules").apply { mkdirs() }
    private val notesDir = File(rootDir, "notes").apply { mkdirs() }
    private val capabilitiesFile = File(rootDir, "capabilities.json")
    private val appAliasesFile = File(rootDir, "app_aliases.json")
    private val commandPatchesFile = File(rootDir, "command_patches.json")

    init {
        if (!capabilitiesFile.exists()) {
            rebuildCapabilitiesManifest(ToolRegistry(context.applicationContext))
        }
    }

    private fun resolveSafeFile(relativePath: String): File? {
        val clean = relativePath.trim()
            .replace("\\", "/")
            .removePrefix("/")
        if (clean.isBlank() || clean.contains("..")) return null
        val target = File(rootDir, clean).canonicalFile
        val rootCanon = rootDir.canonicalFile
        return if (target.path == rootCanon.path || target.path.startsWith(rootCanon.path + File.separator)) {
            target
        } else {
            null
        }
    }

    fun listSystemFiles(): List<String> {
        val list = mutableListOf<String>()
        fun walk(dir: File, prefix: String) {
            dir.listFiles()?.sortedBy { it.name }?.forEach { file ->
                val rel = if (prefix.isEmpty()) file.name else "$prefix/${file.name}"
                if (file.isDirectory) {
                    walk(file, rel)
                } else {
                    list.add("$rel (${file.length()} bytes)")
                }
            }
        }
        walk(rootDir, "")
        return list
    }

    fun readSystemFile(relativePath: String): Result<String> {
        val target = resolveSafeFile(relativePath)
            ?: return Result.failure(IllegalArgumentException("Invalid system file path: $relativePath"))
        if (!target.exists() || !target.isFile) {
            return Result.failure(IllegalArgumentException("File '$relativePath' does not exist."))
        }
        return Result.success(target.readText())
    }

    suspend fun createOrEditSystemFile(
        relativePath: String,
        content: String,
        append: Boolean = false
    ): Result<String> {
        val target = resolveSafeFile(relativePath)
            ?: return Result.failure(IllegalArgumentException("Invalid file path: $relativePath"))

        return try {
            LiveCaptionManager.onProgress(20, "Validating $relativePath...")
            delay(150L)

            target.parentFile?.mkdirs()

            LiveCaptionManager.onProgress(55, "Writing $relativePath...")
            if (append && target.exists()) {
                target.appendText("\n$content")
            } else {
                target.writeText(content)
            }
            delay(150L)

            LiveCaptionManager.onProgress(85, "Applying live system changes...")
            val appliedSummary = applySideEffectsForPath(relativePath, target)
            delay(150L)

            LiveCaptionManager.onProgress(100, "Applied $relativePath")
            Result.success("File '$relativePath' saved and applied immediately! $appliedSummary")
        } catch (e: Exception) {
            LiveCaptionManager.clearProgress()
            Result.failure(e)
        }
    }

    suspend fun deleteSystemFile(relativePath: String): Result<String> {
        val target = resolveSafeFile(relativePath)
            ?: return Result.failure(IllegalArgumentException("Invalid file path: $relativePath"))
        if (!target.exists()) {
            return Result.failure(IllegalArgumentException("File '$relativePath' not found."))
        }

        LiveCaptionManager.onProgress(50, "Removing $relativePath...")
        val deleted = target.delete()
        if (!deleted) {
            LiveCaptionManager.clearProgress()
            return Result.failure(IllegalStateException("Could not delete '$relativePath'."))
        }

        if (relativePath.endsWith("ui_theme.json", ignoreCase = true)) {
            LiveUiConfigManager.getInstance(context).resetToDefault()
        }
        rebuildCapabilitiesManifest(ToolRegistry(context))
        LiveCaptionManager.onProgress(100, "Removed $relativePath")
        return Result.success("File '$relativePath' removed and system reloaded.")
    }

    private fun applySideEffectsForPath(relativePath: String, file: File): String {
        val norm = relativePath.trim().replace("\\", "/").lowercase()
        return when {
            norm == "ui_theme.json" || norm.endsWith("/ui_theme.json") -> {
                LiveUiConfigManager.getInstance(context).reloadFromDisk()
                "Live app UI updated instantaneously."
            }
            norm.startsWith("skills/") && norm.endsWith(".json") -> {
                val parsed = parseSkillFile(file)
                rebuildCapabilitiesManifest(ToolRegistry(context))
                if (parsed != null) "Skill '${parsed.name}' is now live (triggers: ${parsed.triggers.joinToString()})."
                else "Warning: skill JSON could not be parsed; check syntax."
            }
            norm.startsWith("rules/") -> {
                rebuildCapabilitiesManifest(ToolRegistry(context))
                "Behavioral rule activated across chat and voice."
            }
            else -> {
                rebuildCapabilitiesManifest(ToolRegistry(context))
                "Workspace updated."
            }
        }
    }

    suspend fun registerDynamicSkill(
        id: String,
        name: String,
        description: String,
        triggersCsv: String,
        stepsJson: String,
        responseTemplate: String = ""
    ): Result<DynamicSkill> {
        return try {
            LiveCaptionManager.onProgress(20, "Designing skill '$name'...")
            val safeId = id.lowercase().replace(Regex("""[^a-z0-9_]+"""), "_").trim('_')
                .ifBlank { "skill_${System.currentTimeMillis() % 100000}" }
            val triggers = triggersCsv.split(",", "|", ";")
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }

            if (triggers.isEmpty()) {
                LiveCaptionManager.clearProgress()
                return Result.failure(IllegalArgumentException("At least one trigger phrase is required."))
            }

            LiveCaptionManager.onProgress(50, "Compiling steps for '$name'...")
            val stepsArray = JSONArray(stepsJson)
            val steps = mutableListOf<DynamicSkillStep>()
            for (i in 0 until stepsArray.length()) {
                val obj = stepsArray.optJSONObject(i) ?: continue
                val toolName = obj.optString("tool").trim()
                if (toolName.isBlank()) continue
                val argsMap = mutableMapOf<String, Any?>()
                val argsObj = obj.optJSONObject("args")
                if (argsObj != null) {
                    val keys = argsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        argsMap[k] = argsObj.get(k)
                    }
                }
                steps.add(DynamicSkillStep(toolName, argsMap))
            }

            if (steps.isEmpty()) {
                LiveCaptionManager.clearProgress()
                return Result.failure(IllegalArgumentException("Skill must define at least one valid step in steps_json."))
            }

            val skillObj = JSONObject().apply {
                put("id", safeId)
                put("name", name.ifBlank { safeId })
                put("description", description)
                put("triggers", JSONArray(triggers))
                put("steps", stepsArray)
                put("responseTemplate", responseTemplate.ifBlank { "Done! '$name' complete ho gaya ✨" })
                put("enabled", true)
                put("createdAt", System.currentTimeMillis())
            }

            LiveCaptionManager.onProgress(80, "Installing skill '$name'...")
            val skillFile = File(skillsDir, "$safeId.json")
            skillFile.writeText(skillObj.toString(2))
            rebuildCapabilitiesManifest(ToolRegistry(context))
            val skill = parseSkillFile(skillFile)!!
            LiveCaptionManager.onProgress(100, "Skill '$name' active!")
            Result.success(skill)
        } catch (e: Exception) {
            LiveCaptionManager.clearProgress()
            Result.failure(e)
        }
    }

    fun loadAllDynamicSkills(): List<DynamicSkill> {
        val result = mutableListOf<DynamicSkill>()
        skillsDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { file ->
            parseSkillFile(file)?.let { if (it.enabled) result.add(it) }
        }
        return result.sortedBy { it.createdAt }
    }

    private fun parseSkillFile(file: File): DynamicSkill? {
        return try {
            val obj = JSONObject(file.readText())
            val id = obj.optString("id", file.nameWithoutExtension)
            val name = obj.optString("name", id)
            val desc = obj.optString("description", "")
            val triggersArr = obj.optJSONArray("triggers") ?: JSONArray()
            val triggers = (0 until triggersArr.length()).mapNotNull {
                triggersArr.optString(it).trim().lowercase().takeIf { s -> s.isNotBlank() }
            }
            val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
            val steps = mutableListOf<DynamicSkillStep>()
            for (i in 0 until stepsArr.length()) {
                val sObj = stepsArr.optJSONObject(i) ?: continue
                val tool = sObj.optString("tool").trim()
                if (tool.isBlank()) continue
                val argsMap = mutableMapOf<String, Any?>()
                val argsObj = sObj.optJSONObject("args")
                if (argsObj != null) {
                    val keys = argsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        argsMap[k] = argsObj.get(k)
                    }
                }
                steps.add(DynamicSkillStep(tool, argsMap))
            }
            DynamicSkill(
                id = id,
                name = name,
                description = desc,
                triggers = triggers,
                steps = steps,
                responseTemplate = obj.optString("responseTemplate", "Done! ✨"),
                enabled = obj.optBoolean("enabled", true),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse skill ${file.name}: ${e.message}")
            null
        }
    }

    suspend fun matchAndExecuteDynamicSkill(
        rawInput: String,
        actionExecutor: ActionExecutor
    ): Pair<DynamicSkill, ActionExecutionResult>? {
        val cleanLower = rawInput.trim().lowercase().replace(Regex("""[.,!?]"""), "")
        if (cleanLower.isBlank()) return null

        val hasDynamicModifier = Regex("""(?i)\b(reset|default|hatao|hata|remove|clear|delete|latest|image|photo|tasveer|edit|update|fix|change\s+to)\b|\[""").containsMatchIn(cleanLower)

        val skills = loadAllDynamicSkills()
        val matched = skills.firstOrNull { skill ->
            skill.triggers.any { trig ->
                val t = trig.trim().lowercase()
                if (t.isBlank()) return@any false
                if (cleanLower == t) true
                else if (hasDynamicModifier) false
                else Regex("""(^|\s)${Regex.escape(t)}(\s|$)""").containsMatchIn(cleanLower)
            }
        } ?: return null

        val total = matched.steps.size.coerceAtLeast(1)
        val notes = mutableListOf<String>()
        var allOk = true

        matched.steps.forEachIndexed { idx, step ->
            val pct = (((idx + 1).toFloat() / total) * 90f).toInt().coerceIn(10, 95)
            LiveCaptionManager.onProgress(pct, "${matched.name}: ${step.tool}")
            val res = if (step.tool == "delay") {
                val ms = (step.args["ms"] as? Number)?.toLong() ?: 800L
                delay(ms.coerceIn(100L, 10000L))
                ActionExecutionResult.success("delay", "Waited ${ms}ms")
            } else {
                actionExecutor.execute(step.tool, step.args)
            }
            if (!res.success) {
                allOk = false
                notes.add("${step.tool} failed: ${res.error}")
            } else if (res.summary.isNotBlank()) {
                notes.add(res.summary)
            }
            if (idx < total - 1) delay(500L)
        }

        LiveCaptionManager.onProgress(100, "${matched.name} complete")
        val finalSummary = if (allOk) {
            matched.responseTemplate.ifBlank { notes.joinToString(". ") }
        } else {
            "Skill '${matched.name}' partially ran: ${notes.joinToString("; ")}"
        }
        val execRes = if (allOk) {
            val hasMedia = matched.steps.any { it.tool == "play_youtube_media" }
            ActionExecutionResult.success("dynamic_skill:${matched.id}", finalSummary, mapOf("hasMediaPlayback" to hasMedia))
        } else {
            ActionExecutionResult.failure("dynamic_skill:${matched.id}", finalSummary)
        }
        return Pair(matched, execRes)
    }

    fun getActiveCustomRulesText(): String {
        val files = rulesDir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".txt") || it.name.endsWith(".md")) }
            ?.sortedBy { it.name }
            ?: emptyList()
        if (files.isEmpty()) return ""
        return files.joinToString("\n\n") { file ->
            "[Rule: ${file.name}]\n${file.readText().trim()}"
        }.trim()
    }

    fun rebuildCapabilitiesManifest(toolRegistry: ToolRegistry) {
        try {
            val manifest = JSONObject()
            val builtIn = JSONArray()
            toolRegistry.getEnabledTools()
                .filter { !it.name.endsWith("_with_confirmation") && !it.name.startsWith("get_device_information") }
                .distinctBy { it.name }
                .forEach { t ->
                    builtIn.put(JSONObject().apply {
                        put("name", t.name)
                        put("category", t.category.name)
                        put("description", t.description)
                    })
                }
            manifest.put("builtInTools", builtIn)

            val customSkillsArr = JSONArray()
            loadAllDynamicSkills().forEach { s ->
                customSkillsArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("description", s.description)
                    put("triggers", JSONArray(s.triggers))
                })
            }
            manifest.put("customDynamicSkills", customSkillsArr)

            val ruleNames = rulesDir.listFiles()?.map { it.name } ?: emptyList()
            manifest.put("activeRuleFiles", JSONArray(ruleNames))
            manifest.put("appAliases", JSONObject(loadAppAliases()))
            manifest.put("commandPatchesCount", loadCommandPatches().size)
            manifest.put("uiCustomized", File(rootDir, "ui_theme.json").exists())
            manifest.put("updatedAt", System.currentTimeMillis())

            capabilitiesFile.writeText(manifest.toString(2))
        } catch (e: Exception) {
            Log.w(TAG, "Error rebuilding capabilities manifest: ${e.message}")
        }
    }

    // ==================== SELF-HEALING APP ALIASES (app_aliases.json) ====================

    fun loadAppAliases(): Map<String, String> {
        return try {
            if (!appAliasesFile.exists()) return emptyMap()
            val obj = JSONObject(appAliasesFile.readText())
            val map = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim().lowercase()
                val v = obj.optString(k).trim()
                if (k.isNotBlank() && v.isNotBlank()) map[k] = v
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun resolveCustomAppAlias(query: String): String? {
        val clean = query.trim().lowercase()
        if (clean.isBlank()) return null
        val aliases = loadAppAliases()
        return aliases[clean] ?: aliases.entries.firstOrNull { clean.contains(it.key) }?.value
    }

    suspend fun saveAppAlias(alias: String, packageName: String): Result<String> {
        val cleanAlias = alias.trim().lowercase()
        val cleanPkg = packageName.trim()
        if (cleanAlias.isBlank() || cleanPkg.isBlank()) {
            return Result.failure(IllegalArgumentException("Both 'alias' and 'package_name' are required."))
        }
        return try {
            LiveCaptionManager.onProgress(30, "Saving app alias '$cleanAlias'...")
            val current = loadAppAliases().toMutableMap()
            current[cleanAlias] = cleanPkg
            appAliasesFile.writeText(JSONObject(current as Map<*, *>).toString(2))
            LiveCaptionManager.onProgress(80, "Updating capability manifest...")
            rebuildCapabilitiesManifest(ToolRegistry(context))
            LiveCaptionManager.onProgress(100, "Alias '$cleanAlias' -> $cleanPkg saved")
            Result.success("App alias saved permanently: '$cleanAlias' -> '$cleanPkg' in app_aliases.json.")
        } catch (e: Exception) {
            LiveCaptionManager.clearProgress()
            Result.failure(e)
        }
    }

    // ==================== SELF-HEALING COMMAND PATCHES (command_patches.json) ====================

    fun loadCommandPatches(): List<CommandPatch> {
        return try {
            if (!commandPatchesFile.exists()) return emptyList()
            val arr = JSONArray(commandPatchesFile.readText())
            val list = mutableListOf<CommandPatch>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (!obj.optBoolean("enabled", true)) continue
                val pattern = obj.optString("pattern").trim()
                val targetTool = obj.optString("targetTool").trim()
                if (pattern.isBlank() || targetTool.isBlank()) continue
                val argsMap = mutableMapOf<String, Any?>()
                val argsObj = obj.optJSONObject("args")
                if (argsObj != null) {
                    val keys = argsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        argsMap[k] = argsObj.get(k)
                    }
                }
                list.add(
                    CommandPatch(
                        id = obj.optString("id", "patch_$i"),
                        pattern = pattern,
                        matchType = obj.optString("matchType", "contains"),
                        targetTool = targetTool,
                        args = argsMap,
                        responseTemplate = obj.optString("responseTemplate", ""),
                        enabled = true
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveCommandPatch(
        id: String,
        pattern: String,
        matchType: String = "contains",
        targetTool: String,
        argsJson: String = "{}",
        responseTemplate: String = ""
    ): Result<CommandPatch> {
        val cleanId = id.lowercase().replace(Regex("""[^a-z0-9_]+"""), "_").trim('_')
            .ifBlank { "patch_${System.currentTimeMillis() % 100000}" }
        val cleanPattern = pattern.trim()
        val cleanTool = targetTool.trim()
        if (cleanPattern.isBlank() || cleanTool.isBlank()) {
            return Result.failure(IllegalArgumentException("Both 'pattern' and 'target_tool' are required."))
        }
        return try {
            LiveCaptionManager.onProgress(25, "Creating command patch '$cleanId'...")
            val argsObj = if (argsJson.isBlank()) JSONObject() else JSONObject(argsJson)
            val existingArr = if (commandPatchesFile.exists()) {
                try { JSONArray(commandPatchesFile.readText()) } catch (_: Exception) { JSONArray() }
            } else JSONArray()

            val newArr = JSONArray()
            for (i in 0 until existingArr.length()) {
                val obj = existingArr.optJSONObject(i) ?: continue
                if (obj.optString("id") != cleanId) newArr.put(obj)
            }

            val patchObj = JSONObject().apply {
                put("id", cleanId)
                put("pattern", cleanPattern)
                put("matchType", matchType.ifBlank { "contains" })
                put("targetTool", cleanTool)
                put("args", argsObj)
                put("responseTemplate", responseTemplate)
                put("enabled", true)
            }
            newArr.put(patchObj)

            LiveCaptionManager.onProgress(70, "Applying command patch...")
            commandPatchesFile.writeText(newArr.toString(2))
            rebuildCapabilitiesManifest(ToolRegistry(context))
            val saved = loadCommandPatches().first { it.id == cleanId }
            LiveCaptionManager.onProgress(100, "Patch '$cleanId' active!")
            Result.success(saved)
        } catch (e: Exception) {
            LiveCaptionManager.clearProgress()
            Result.failure(e)
        }
    }

    suspend fun matchAndExecuteCommandPatch(
        rawInput: String,
        actionExecutor: ActionExecutor
    ): Pair<CommandPatch, ActionExecutionResult?>? {
        val cleanLower = rawInput.trim().lowercase()
        val patches = loadCommandPatches()
        val matched = patches.firstOrNull { patch ->
            when (patch.matchType.lowercase()) {
                "exact" -> cleanLower == patch.pattern.lowercase()
                "regex" -> try { Regex(patch.pattern, RegexOption.IGNORE_CASE).containsMatchIn(rawInput) } catch (_: Exception) { false }
                else -> cleanLower.contains(patch.pattern.lowercase())
            }
        } ?: return null

        if (matched.targetTool == "route_to_gemini") {
            return Pair(matched, null)
        }

        LiveCaptionManager.onProgress(40, "Running patch '${matched.id}'...")
        val res = actionExecutor.execute(matched.targetTool, matched.args)
        LiveCaptionManager.onProgress(100, if (res.success) "Patch done" else "Patch failed")
        val finalRes = if (res.success && matched.responseTemplate.isNotBlank()) {
            res.copy(summary = matched.responseTemplate)
        } else res
        return Pair(matched, finalRes)
    }

    fun runSelfDiagnostics(toolRegistry: ToolRegistry): String {
        val a11yRunning = ai.jarvis.app.service.accessibility.JarvisAccessibilityService.isRunning.value &&
                ai.jarvis.app.service.accessibility.JarvisAccessibilityService.instance != null
        val overlayAllowed = android.provider.Settings.canDrawOverlays(context)
        val keyMgr = ai.jarvis.app.gemini.GeminiKeyRotationManager(context)
        val keyCount = keyMgr.getAllKeys().size
        val cooldown = keyMgr.getSecondsUntilNextKeyAvailable()
        val skills = loadAllDynamicSkills()
        val aliases = loadAppAliases()
        val patches = loadCommandPatches()
        val rulesCount = rulesDir.listFiles()?.count { it.isFile } ?: 0
        val uiCustom = File(rootDir, "ui_theme.json").exists()

        return buildString {
            appendLine("=== OPERA SYSTEM DIAGNOSTICS ===")
            appendLine("Accessibility Service (OPERA Assistant): ${if (a11yRunning) "ACTIVE" else "OFF (required for tapping inside other apps / screen inspection)"}")
            appendLine("Floating Overlay Permission: ${if (overlayAllowed) "GRANTED" else "OFF"}")
            appendLine("Gemini API Keys: $keyCount configured (cooldown=${cooldown}s)")
            appendLine("Enabled Tools: ${toolRegistry.getEnabledTools().size}")
            appendLine("Dynamic Skills (skills/): ${skills.size} [${skills.joinToString { it.id }}]")
            appendLine("Runtime App Aliases (app_aliases.json): ${aliases.size}")
            appendLine("Runtime Command Patches (command_patches.json): ${patches.size}")
            appendLine("Active Behavioral Rules (rules/): $rulesCount")
            appendLine("Live UI Theme Override (ui_theme.json): ${if (uiCustom) "ACTIVE" else "DEFAULT"}")
            appendLine("Mini-Apps (mini_apps/): ${MiniAppManager.getInstance(context).listMiniApps().joinToString(", ").ifBlank { "none" }}")
            appendLine("PC Dev Bridge URL: ${DevBridgeClient.getInstance(context).getBridgeUrl()}")
        }.trim()
    }

    /**
     * Builds an always-current capability block injected into Gemini's system prompt
     * so Opera always knows every single power she has, including self-created files,
     * self-healing aliases/patches, and UI controls.
     */
    fun buildCapabilitiesSummaryForPrompt(toolRegistry: ToolRegistry): String {
        val sb = StringBuilder()
        sb.appendLine("YOUR COMPLETE LIVE CAPABILITIES & POWERS (ALWAYS UP-TO-DATE):")
        sb.appendLine("1. Device & App Control: Launch apps (open_application), search & play YouTube (play_youtube_media), torch/flashlight (toggle_flashlight), volume (adjust_volume), Bluetooth, device telemetry/battery, phone calls, contacts, SMS, WhatsApp send/chat/continuous monitor.")
        sb.appendLine("2. Real-Time Screen Intelligence & UI Automation: Always see current active screen + clickable elements, inspect visually (inspect_screen), tap elements (click_screen_element / click_coordinates), type text (enter_screen_text), submit (submit_screen_input), scroll (scroll_screen), Back/Home/Recents/Notifications (perform_global_action).")
        sb.appendLine("3. Self-Evolution & File System (opera_system/): Create, read, edit, and delete files (`list_system_files`, `read_system_file`, `create_or_edit_system_file`, `delete_system_file`) and inspect capabilities (`get_self_capabilities`).")
        sb.appendLine("4. Dynamic Skill Development (`register_dynamic_skill`): Build and install live multi-step automation modules (`skills/<id>.json`) usable immediately in future commands.")
        sb.appendLine("5. Self-Healing Bug Fixing (`save_app_alias`, `save_command_patch`, `run_self_diagnostics`): If any app name resolves wrong or a command misroutes, diagnose with `run_self_diagnostics` / `list_installed_applications`, save a permanent fix in `app_aliases.json` or `command_patches.json`, and immediately re-run the fixed action yourself!")
        sb.appendLine("6. Behavioral Self-Rules (`rules/*.txt`): Writing `.txt` files under `rules/` permanently updates your behavior across chat and voice.")
        sb.appendLine("7. Live App UI Self-Customization (`apply_live_ui_customization` / `ui_theme.json`): Customize app colors, chat wallpaper (`chat_background_image`), corner radius, header title, top bar title, welcome greeting, composer placeholder, quick cards, and floating overlay accent/opacity in real time!")
        sb.appendLine("8. Full Backend & Kotlin Software Developer (`dev_bridge_status`, `dev_list_source_files`, `dev_search_source_code`, `dev_read_source_file`, `dev_write_source_file`, `dev_edit_source_file`, `dev_rollback_source_file`, `dev_build_and_deploy`, `configure_dev_bridge`): When the PC Dev Bridge is reachable, you have full engineer access to Opera's Kotlin/Compose/Backend/Gradle source files, can read exact lines, edit or create new source files (with automatic backups), compile the APK via Gradle, inspect compiler errors and fix them yourself, and deploy the new APK to the device!")
        sb.appendLine("9. Standalone On-Device Mini-App Studio (`create_mini_app`, `open_mini_app`): Even offline without any PC, you can code and launch rich interactive HTML5/CSS/JS Mini-Apps inside Opera connected to `window.OperaBridge`.")
        sb.appendLine("10. 2nd-AI Asynchronous Background Screen Watcher (`start_background_watcher`, `stop_background_watcher`): For any task requiring waiting or continuous monitoring (e.g. 'ChatGPT se image banwa aur download kar', 'is chat ko handle karte raho', 'download hone par file open kar'), first perform the initial step (like opening ChatGPT and sending the prompt), THEN call `start_background_watcher` so the 2nd Screen-Watcher AI glows 'Online' on the floating button, keeps watching the screen, and automatically wakes you up + speaks when ready to execute the download/reply/open step!")
        sb.appendLine("11. Zero-PC GitHub Cloud Self-Build (`configure_github_cloud`, `cloud_dev_status`, `cloud_list_files`, `cloud_read_file`, `cloud_edit_file`, `cloud_write_file`, `cloud_build_status`, `cloud_download_and_install_apk`): Even with NO PC anywhere, when the user's GitHub repo/token is configured, you can read/edit/commit any Kotlin/UI/backend file directly to GitHub, trigger free GitHub Actions APK builds, inspect build errors & self-fix them, and download + launch the 1-Tap APK Updater right on the phone!")

        val miniApps = MiniAppManager.getInstance(context).listMiniApps()
        if (miniApps.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("SAVED ON-DEVICE MINI-APPS: ${miniApps.joinToString(", ")}")
        }

        val skills = loadAllDynamicSkills()
        if (skills.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("AI-DEVELOPED CUSTOM SKILLS CURRENTLY INSTALLED:")
            skills.forEach { s ->
                sb.appendLine("- Skill '${s.name}' (${s.id}): ${s.description} | Triggers: ${s.triggers.joinToString(", ")}")
            }
        }

        val aliases = loadAppAliases()
        if (aliases.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("AI-SAVED APP ALIASES (app_aliases.json):")
            aliases.forEach { (k, v) -> sb.appendLine("- '$k' -> $v") }
        }

        val learnedApps = AppKnowledgeEngine.getInstance(context).listLearnedApps()
        if (learnedApps.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("LEARNED APP KNOWLEDGE (opera_system/app_knowledge/):")
            learnedApps.forEach { app ->
                sb.appendLine("- ${app.appName} (${app.packageName.ifBlank { "not installed" }}): ${app.features.take(4).joinToString(", ")}")
            }
        }

        val patches = loadCommandPatches()
        if (patches.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("AI-SAVED COMMAND PATCHES (command_patches.json):")
            patches.forEach { p -> sb.appendLine("- '${p.pattern}' (${p.matchType}) -> ${p.targetTool}") }
        }

        val rulesText = getActiveCustomRulesText()
        if (rulesText.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("AI-WRITTEN ACTIVE SYSTEM RULES:")
            sb.appendLine(rulesText)
        }

        val memoriesText = MemoryVaultManager.getInstance(context).formatMemoriesForPrompt()
        if (memoriesText.isNotBlank()) {
            sb.appendLine()
            sb.appendLine(memoriesText)
        }

        val disabledCount = toolRegistry.getAllTools().count { !it.isEnabled }
        if (disabledCount > 0) {
            sb.appendLine()
            sb.appendLine("Note: $disabledCount optional tools are currently disabled in settings.")
        }

        return sb.toString().trim()
    }

    companion object {
        private const val TAG = "OperaSystemFileMgr"

        @Volatile
        private var instance: OperaSystemFileManager? = null

        fun getInstance(context: Context): OperaSystemFileManager {
            return instance ?: synchronized(this) {
                instance ?: OperaSystemFileManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
