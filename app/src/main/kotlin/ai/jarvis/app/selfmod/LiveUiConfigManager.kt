package ai.jarvis.app.selfmod

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UiSuggestionCard(
    val title: String,
    val subtitle: String,
    val prompt: String
)

/**
 * Live runtime UI configuration stored in filesDir/opera_system/ui_theme.json.
 * Updating this file immediately updates Compose screens & the Floating HUD without rebuilding.
 */
data class LiveUiConfig(
    val appTitle: String = "OPERA",
    val topBarTitle: String = "New chat",
    val welcomeMessage: String = "",
    val composerPlaceholder: String = "Message",
    val bgColorHex: String = "",
    val panelColorHex: String = "",
    val bubbleColorHex: String = "",
    val textColorHex: String = "",
    val mutedColorHex: String = "",
    val accentColorHex: String = "",
    val composerBgHex: String = "",
    val lineColorHex: String = "",
    val cornerRadiusDp: Int = 24,
    val floatingAccentHex: String = "",
    val floatingOpacity: Float = -1f,
    val chatBackgroundImagePath: String = "",
    val chatBackgroundOpacity: Float = 0.42f,
    val suggestionCards: List<UiSuggestionCard> = emptyList(),
    val showSuggestionCards: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("appTitle", appTitle)
        put("topBarTitle", topBarTitle)
        put("welcomeMessage", welcomeMessage)
        put("composerPlaceholder", composerPlaceholder)
        put("bgColorHex", bgColorHex)
        put("panelColorHex", panelColorHex)
        put("bubbleColorHex", bubbleColorHex)
        put("textColorHex", textColorHex)
        put("mutedColorHex", mutedColorHex)
        put("accentColorHex", accentColorHex)
        put("composerBgHex", composerBgHex)
        put("lineColorHex", lineColorHex)
        put("cornerRadiusDp", cornerRadiusDp)
        put("floatingAccentHex", floatingAccentHex)
        put("floatingOpacity", floatingOpacity.toDouble())
        put("chatBackgroundImagePath", chatBackgroundImagePath)
        put("chatBackgroundOpacity", chatBackgroundOpacity.toDouble())
        put("showSuggestionCards", showSuggestionCards)
        if (suggestionCards.isNotEmpty()) {
            val arr = JSONArray()
            suggestionCards.forEach { card ->
                arr.put(JSONObject().apply {
                    put("title", card.title)
                    put("subtitle", card.subtitle)
                    put("prompt", card.prompt)
                })
            }
            put("suggestionCards", arr)
        }
    }

    companion object {
        fun parseComposeColorOrDefault(hex: String, default: Color): Color {
            if (hex.isBlank()) return default
            return try {
                val normalized = if (hex.startsWith("#")) hex else "#$hex"
                Color(AndroidColor.parseColor(normalized))
            } catch (_: Exception) {
                default
            }
        }

        fun fromJson(json: JSONObject): LiveUiConfig {
            val default = LiveUiConfig()
            val cardsList = mutableListOf<UiSuggestionCard>()
            val arr = json.optJSONArray("suggestionCards")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val t = item.optString("title").trim()
                    val s = item.optString("subtitle").trim()
                    val p = item.optString("prompt").trim()
                    if (t.isNotBlank() && p.isNotBlank()) {
                        cardsList.add(UiSuggestionCard(t, s.ifBlank { p }, p))
                    }
                }
            }
            return LiveUiConfig(
                appTitle = json.optString("appTitle", default.appTitle).ifBlank { default.appTitle },
                topBarTitle = json.optString("topBarTitle", default.topBarTitle).ifBlank { default.topBarTitle },
                welcomeMessage = json.optString("welcomeMessage", default.welcomeMessage),
                composerPlaceholder = json.optString("composerPlaceholder", default.composerPlaceholder).ifBlank { default.composerPlaceholder },
                bgColorHex = json.optString("bgColorHex", "").trim(),
                panelColorHex = json.optString("panelColorHex", "").trim(),
                bubbleColorHex = json.optString("bubbleColorHex", "").trim(),
                textColorHex = json.optString("textColorHex", "").trim(),
                mutedColorHex = json.optString("mutedColorHex", "").trim(),
                accentColorHex = json.optString("accentColorHex", "").trim(),
                composerBgHex = json.optString("composerBgHex", "").trim(),
                lineColorHex = json.optString("lineColorHex", "").trim(),
                cornerRadiusDp = json.optInt("cornerRadiusDp", default.cornerRadiusDp).coerceIn(4, 40),
                floatingAccentHex = json.optString("floatingAccentHex", "").trim(),
                floatingOpacity = json.optDouble("floatingOpacity", -1.0).toFloat(),
                chatBackgroundImagePath = json.optString("chatBackgroundImagePath", "").trim(),
                chatBackgroundOpacity = json.optDouble("chatBackgroundOpacity", 0.42).toFloat().coerceIn(0.1f, 1.0f),
                suggestionCards = cardsList,
                showSuggestionCards = json.optBoolean("showSuggestionCards", true)
            )
        }
    }
}

class LiveUiConfigManager private constructor(context: Context) {

    private val systemDir = File(context.applicationContext.filesDir, "opera_system").apply { mkdirs() }
    private val themeFile = File(systemDir, "ui_theme.json")

    private val _config = MutableStateFlow(loadFromDisk())
    val config: StateFlow<LiveUiConfig> = _config.asStateFlow()

    private fun loadFromDisk(): LiveUiConfig {
        return try {
            if (themeFile.exists()) {
                val raw = themeFile.readText()
                if (raw.isNotBlank()) LiveUiConfig.fromJson(JSONObject(raw)) else LiveUiConfig()
            } else {
                LiveUiConfig()
            }
        } catch (_: Exception) {
            LiveUiConfig()
        }
    }

    fun reloadFromDisk(): LiveUiConfig {
        val loaded = loadFromDisk()
        _config.value = loaded
        return loaded
    }

    fun updateFromJsonString(jsonPatch: String): LiveUiConfig {
        val patchObj = JSONObject(jsonPatch)
        val merged = _config.value.toJson()
        val keys = patchObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            merged.put(k, patchObj.get(k))
        }
        val updated = LiveUiConfig.fromJson(merged)
        themeFile.writeText(updated.toJson().toString(2))
        _config.value = updated
        return updated
    }

    fun applyPatch(patch: Map<String, Any?>): LiveUiConfig {
        val patchObj = JSONObject()
        patch.forEach { (k, v) ->
            if (v != null) patchObj.put(k, v)
        }
        return updateFromJsonString(patchObj.toString())
    }

    fun resetToDefault(): LiveUiConfig {
        val def = LiveUiConfig()
        if (themeFile.exists()) themeFile.delete()
        _config.value = def
        return def
    }

    companion object {
        @Volatile
        private var instance: LiveUiConfigManager? = null

        fun getInstance(context: Context): LiveUiConfigManager {
            return instance ?: synchronized(this) {
                instance ?: LiveUiConfigManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
