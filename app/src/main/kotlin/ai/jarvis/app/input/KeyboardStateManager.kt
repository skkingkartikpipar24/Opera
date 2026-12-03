package ai.jarvis.app.input

import android.content.Context
import android.view.inputmethod.InputMethodManager

class KeyboardStateManager(private val context: Context) {

    fun isKeyboardActive(): Boolean {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        return try {
            imm?.isAcceptingText ?: false
        } catch (_: Exception) {
            false
        }
    }
}
