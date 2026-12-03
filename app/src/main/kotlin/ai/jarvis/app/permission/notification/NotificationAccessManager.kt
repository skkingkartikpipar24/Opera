package ai.jarvis.app.permission.notification

import android.content.Context
import android.content.SharedPreferences
import ai.jarvis.app.permission.checker.PermissionChecker
import ai.jarvis.app.permission.special.SpecialAccessManager
import ai.jarvis.app.service.notification.JarvisNotificationListenerService
import kotlinx.coroutines.flow.StateFlow

class NotificationAccessManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("jarvis_notification_privacy_prefs", Context.MODE_PRIVATE)

    val isServiceConnected: StateFlow<Boolean> = JarvisNotificationListenerService.isConnected

    fun isNotificationAccessGranted(): Boolean {
        return PermissionChecker.isNotificationListenerEnabled(context)
    }

    fun openNotificationSettings() {
        SpecialAccessManager.openNotificationListenerSettings(context)
    }

    fun isPackageExcluded(packageName: String): Boolean {
        val excluded = getExcludedPackages()
        return excluded.contains(packageName)
    }

    fun setPackageExcluded(packageName: String, excluded: Boolean) {
        val set = getExcludedPackages().toMutableSet()
        if (excluded) {
            set.add(packageName)
        } else {
            set.remove(packageName)
        }
        prefs.edit().putStringSet("excluded_packages", set).apply()
    }

    fun getExcludedPackages(): Set<String> {
        return prefs.getStringSet("excluded_packages", defaultExcludedPackages) ?: defaultExcludedPackages
    }

    fun isFilterSensitiveFinancialEnabled(): Boolean {
        return prefs.getBoolean("filter_financial", true)
    }

    fun setFilterSensitiveFinancial(enabled: Boolean) {
        prefs.edit().putBoolean("filter_financial", enabled).apply()
    }

    companion object {
        val defaultExcludedPackages = setOf(
            "com.google.android.apps.walletnfcrel",
            "net.one97.paytm",
            "com.phonepe.app",
            "com.google.android.apps.nbu.paisa.user",
            "org.telegram.messenger",
            "com.whatsapp"
        )
    }
}
