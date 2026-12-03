package ai.jarvis.app.awareness

import android.content.Context
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityNodeInfo

class ContextPrivacyFilter(context: Context) {

    companion object {
        private const val TAG = "ContextPrivacyFilter"
        private const val PREFS_NAME = "jarvis_awareness_prefs"
        private const val KEY_EXCLUDED_PACKAGES = "excluded_packages_set"
        private const val KEY_AWARENESS_PAUSED = "screen_awareness_paused"

        val DEFAULT_EXCLUDED_PACKAGES = setOf(
            "com.google.android.apps.authenticator2",
            "com.authenticator.authservice2",
            "com.lastpass.lpandroid",
            "com.onepassword.android",
            "com.x8bit.bitwarden",
            "com.dashlane",
            "org.keepassdroid",
            "com.phonepe.app",
            "net.one97.paytm",
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.sbi.upi",
            "com.hdfcbank.payzapp",
            "com.icicibank.mobile",
            "com.axis.mobile"
        )
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAwarenessPaused(): Boolean = prefs.getBoolean(KEY_AWARENESS_PAUSED, false)

    fun setAwarenessPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_AWARENESS_PAUSED, paused).apply()
    }

    fun isPackageExcluded(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val customExcluded = prefs.getStringSet(KEY_EXCLUDED_PACKAGES, emptySet()) ?: emptySet()
        return DEFAULT_EXCLUDED_PACKAGES.contains(packageName) || customExcluded.contains(packageName)
    }

    fun addExcludedPackage(packageName: String) {
        val current = prefs.getStringSet(KEY_EXCLUDED_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()
        current.add(packageName)
        prefs.edit().putStringSet(KEY_EXCLUDED_PACKAGES, current).apply()
    }

    fun removeExcludedPackage(packageName: String) {
        val current = prefs.getStringSet(KEY_EXCLUDED_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()
        current.remove(packageName)
        prefs.edit().putStringSet(KEY_EXCLUDED_PACKAGES, current).apply()
    }

    fun getExcludedPackages(): Set<String> {
        val custom = prefs.getStringSet(KEY_EXCLUDED_PACKAGES, emptySet()) ?: emptySet()
        return DEFAULT_EXCLUDED_PACKAGES + custom
    }

    fun isNodeSecureOrSensitive(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isPassword) return true

        val text = (node.text?.toString() ?: "").lowercase()
        val desc = (node.contentDescription?.toString() ?: "").lowercase()
        val viewId = (node.viewIdResourceName ?: "").lowercase()

        val sensitiveKeywords = listOf("password", "pin", "cvv", "otp", "secret", "mpin")
        for (kw in sensitiveKeywords) {
            if (viewId.contains(kw) || desc.contains(kw) || (text.length <= 8 && text.contains(kw))) {
                return true
            }
        }
        return false
    }
}
