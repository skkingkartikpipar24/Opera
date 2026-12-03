package ai.jarvis.app.selfmod

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class ActiveMiniApp(
    val id: String,
    val title: String,
    val htmlContent: String
)

/**
 * Manages standalone on-device Mini-Apps inside filesDir/opera_system/mini_apps/
 * that OPERA can write and launch immediately with zero PC/Gradle dependency.
 */
class MiniAppManager private constructor(context: Context) {

    private val appsDir = File(
        File(context.applicationContext.filesDir, "opera_system").apply { mkdirs() },
        "mini_apps"
    ).apply { mkdirs() }

    private val _activeMiniApp = MutableStateFlow<ActiveMiniApp?>(null)
    val activeMiniApp: StateFlow<ActiveMiniApp?> = _activeMiniApp.asStateFlow()

    fun saveAndMaybeOpen(id: String, title: String, htmlContent: String, openNow: Boolean = true): File {
        val safeId = id.lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "mini_app" }
        val file = File(appsDir, "$safeId.html")
        file.writeText(htmlContent)
        if (openNow) {
            _activeMiniApp.value = ActiveMiniApp(safeId, title.ifBlank { safeId }, htmlContent)
        }
        return file
    }

    fun openById(id: String): Boolean {
        val safeId = id.lowercase().replace(Regex("[^a-z0-9_-]"), "_")
        val file = File(appsDir, "$safeId.html")
        if (!file.exists()) return false
        _activeMiniApp.value = ActiveMiniApp(safeId, safeId, file.readText())
        return true
    }

    fun closeMiniApp() {
        _activeMiniApp.value = null
    }

    fun listMiniApps(): List<String> {
        return appsDir.listFiles { f -> f.isFile && f.extension == "html" }
            ?.sortedBy { it.name }
            ?.map { it.nameWithoutExtension }
            ?: emptyList()
    }

    companion object {
        @Volatile
        private var instance: MiniAppManager? = null

        fun getInstance(context: Context): MiniAppManager {
            return instance ?: synchronized(this) {
                instance ?: MiniAppManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
