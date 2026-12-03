package ai.jarvis.app.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import ai.jarvis.app.MainActivity
import ai.jarvis.app.R

data class PersistedTask(
    val taskId: String,
    val directive: String,
    val phase: String,
    val timestamp: Long,
    val canRecover: Boolean
)

class TaskPersistenceManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "jarvis_task_persistence_prefs"
        private const val KEY_TASK_ID = "active_task_id"
        private const val KEY_DIRECTIVE = "active_task_directive"
        private const val KEY_PHASE = "active_task_phase"
        private const val KEY_TIMESTAMP = "active_task_timestamp"
        private const val KEY_CAN_RECOVER = "active_task_can_recover"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun persistTask(taskId: String, directive: String, phase: String, canRecover: Boolean = true) {
        prefs.edit()
            .putString(KEY_TASK_ID, taskId)
            .putString(KEY_DIRECTIVE, directive)
            .putString(KEY_PHASE, phase)
            .putLong(KEY_TIMESTAMP, System.currentTimeMillis())
            .putBoolean(KEY_CAN_RECOVER, canRecover)
            .apply()
    }

    fun getPersistedTask(): PersistedTask? {
        val id = prefs.getString(KEY_TASK_ID, null) ?: return null
        val directive = prefs.getString(KEY_DIRECTIVE, "") ?: ""
        val phase = prefs.getString(KEY_PHASE, "UNKNOWN") ?: "UNKNOWN"
        val timestamp = prefs.getLong(KEY_TIMESTAMP, 0L)
        val canRecover = prefs.getBoolean(KEY_CAN_RECOVER, false)
        return PersistedTask(id, directive, phase, timestamp, canRecover)
    }

    fun clearTask() {
        prefs.edit().clear().apply()
    }
}

class BackgroundTaskService : Service() {

    companion object {
        private const val TAG = "BackgroundTaskService"
        private const val NOTIFICATION_ID = 3001
        private const val CHANNEL_ID = "jarvis_background_task_channel"

        const val ACTION_START_TASK = "ai.jarvis.app.background.START_TASK"
        const val ACTION_STOP_TASK = "ai.jarvis.app.background.STOP_TASK"
        const val EXTRA_TASK_TITLE = "extra_task_title"

        fun start(context: Context, taskTitle: String) {
            val intent = Intent(context, BackgroundTaskService::class.java).apply {
                action = ACTION_START_TASK
                putExtra(EXTRA_TASK_TITLE, taskTitle)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BackgroundTaskService::class.java).apply {
                action = ACTION_STOP_TASK
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_TASK) {
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TASK_TITLE) ?: "Running Autonomous Task"
        startForeground(NOTIFICATION_ID, buildNotification(title))
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Background Task Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Maintains task continuity and background operations."
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(taskTitle: String): Notification {
        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BackgroundTaskService::class.java).apply { action = ACTION_STOP_TASK },
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("JARVIS Autonomous Worker")
            .setContentText(taskTitle)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(launchIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Emergency Stop", stopIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "BackgroundTaskService terminated.")
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class TaskRecoveryManager(
    private val persistence: TaskPersistenceManager
) {
    fun checkForInterruptedTask(): PersistedTask? {
        val task = persistence.getPersistedTask() ?: return null
        val age = System.currentTimeMillis() - task.timestamp
        // Task must be within 2 hours
        return if (task.canRecover && age < 2 * 3600 * 1000L) {
            task
        } else {
            persistence.clearTask()
            null
        }
    }
}
