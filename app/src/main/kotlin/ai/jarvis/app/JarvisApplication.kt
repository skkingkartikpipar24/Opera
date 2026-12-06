package ai.jarvis.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class JarvisApplication : Application() {

    companion object {
        const val VOICE_CHANNEL_ID = "jarvis_voice_active_channel"
        const val SYSTEM_CHANNEL_ID = "jarvis_system_alerts_channel"
        lateinit var instance: JarvisApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        ensureLauncherActivityEnabled()
        createNotificationChannels()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ai.jarvis.app.selfmod.AppKnowledgeEngine.getInstance(this@JarvisApplication).learnAllInstalledApps(maxOnlineEnrich = 4)
            } catch (_: Exception) {}
        }
    }

    private fun ensureLauncherActivityEnabled() {
        try {
            val component = android.content.ComponentName(this, MainActivity::class.java)
            if (packageManager.getComponentEnabledSetting(component) == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                packageManager.setComponentEnabledSetting(
                    component,
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP
                )
            }
        } catch (_: Exception) {}
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Voice foreground notification channel (High prominence, audible/silent control)
            val voiceChannel = NotificationChannel(
                VOICE_CHANNEL_ID,
                "JARVIS Active Voice Core",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Displays persistent status indicator while voice microphone hardware is actively engaged by JARVIS."
                setShowBadge(false)
            }

            // System notifications channel
            val systemChannel = NotificationChannel(
                SYSTEM_CHANNEL_ID,
                "JARVIS System & Telemetry",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Delivers operational telemetry and device permission updates."
            }

            notificationManager.createNotificationChannel(voiceChannel)
            notificationManager.createNotificationChannel(systemChannel)
        }
    }
}

class LauncherRecoveryReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent?) {
        try {
            val component = android.content.ComponentName(context, MainActivity::class.java)
            context.packageManager.setComponentEnabledSetting(
                component,
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                android.content.pm.PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }
}

class PackageInstallReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent?) {
        val action = intent?.action ?: return
        if (action != android.content.Intent.ACTION_PACKAGE_ADDED &&
            action != android.content.Intent.ACTION_PACKAGE_REPLACED
        ) return
        val pkg = intent.data?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: return
        if (pkg == context.packageName) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ai.jarvis.app.selfmod.AppKnowledgeEngine.getInstance(context.applicationContext).learnApp(pkg)
            } catch (_: Exception) {
            } finally {
                try { pendingResult.finish() } catch (_: Exception) {}
            }
        }
    }
}
