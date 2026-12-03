package ai.jarvis.app.input

import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

class InputMethodCompatibility(private val context: Context) {

    data class ImeStatus(
        val defaultIme: String,
        val enabledImes: List<String>,
        val isJarvisImeConfigured: Boolean
    )

    fun getImeStatus(): ImeStatus {
        val defaultIme = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: "Default"

        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val enabledList = imm?.enabledInputMethodList?.map { it.id } ?: emptyList()
        val isJarvisEnabled = enabledList.any { it.contains("ai.jarvis.app") }

        return ImeStatus(
            defaultIme = defaultIme,
            enabledImes = enabledList,
            isJarvisImeConfigured = isJarvisEnabled
        )
    }
}
