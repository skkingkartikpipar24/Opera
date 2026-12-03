package ai.jarvis.app.voice.dualaudio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import ai.jarvis.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PersistentAudioRuntimeService : Service() {

    companion object {
        private const val TAG = "AudioRuntimeService"
        private const val CHANNEL_ID = "jarvis_dual_audio_runtime"
        private const val NOTIFICATION_ID = 4001

        const val ACTION_START = "ai.jarvis.app.voice.dualaudio.START"
        const val ACTION_PAUSE = "ai.jarvis.app.voice.dualaudio.PAUSE"
        const val ACTION_RESUME = "ai.jarvis.app.voice.dualaudio.RESUME"
        const val ACTION_STOP = "ai.jarvis.app.voice.dualaudio.STOP"

        private val _isRuntimeActive = MutableStateFlow(false)
        val isRuntimeActive: StateFlow<Boolean> = _isRuntimeActive.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, PersistentAudioRuntimeService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pause(context: Context) {
            val intent = Intent(context, PersistentAudioRuntimeService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, PersistentAudioRuntimeService::class.java).apply {
                action = ACTION_RESUME
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, PersistentAudioRuntimeService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var captureEngine: SimultaneousAudioCaptureEngine
    private lateinit var mediaProtection: MediaPlaybackProtectionEngine
    private lateinit var adaptiveEngine: AdaptiveAudioCaptureEngine
    private lateinit var recoveryController: AudioRecoveryController

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        mediaProtection = MediaPlaybackProtectionEngine(this)
        captureEngine = SimultaneousAudioCaptureEngine(this)
        recoveryController = AudioRecoveryController(this, captureEngine, mediaProtection)
        adaptiveEngine = AdaptiveAudioCaptureEngine(this, captureEngine, mediaProtection, recoveryController)

        // Stream captured PCM frames to EnvironmentalAudioAwarenessEngine
        val envAudioEngine = ai.jarvis.app.voice.environmental.EnvironmentalAudioAwarenessEngine.getInstance(applicationContext)
        serviceScope.launch {
            captureEngine.pcmFrameFlow.collect { frame ->
                envAudioEngine.onAudioFrameReceived(frame)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                adaptiveEngine.pause()
                updateNotification("Microphone paused by user.")
            }
            ACTION_RESUME -> {
                adaptiveEngine.resume(serviceScope)
                updateNotification("Simultaneous microphone listening active.")
            }
            ACTION_STOP -> {
                stopRuntime()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startForegroundWithNotification()
                adaptiveEngine.startAdaptiveEngine(serviceScope)
                _isRuntimeActive.value = true
            }
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Dual Audio Runtime",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live status of JARVIS simultaneous microphone listening and media coexistence."
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification("Simultaneous microphone listening active.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(statusText: String) {
        val notification = buildNotification(statusText)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(statusText: String): Notification {
        val stopIntent = Intent(this, PersistentAudioRuntimeService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val pauseIntent = Intent(this, PersistentAudioRuntimeService::class.java).apply { action = ACTION_PAUSE }
        val pausePending = PendingIntent.getService(this, 2, pauseIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val resumeIntent = Intent(this, PersistentAudioRuntimeService::class.java).apply { action = ACTION_RESUME }
        val resumePending = PendingIntent.getService(this, 3, resumeIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val openAppIntent = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val openAppPending = PendingIntent.getActivity(this, 0, openAppIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("JARVIS Dual Audio Runtime")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openAppPending)
            .addAction(android.R.drawable.ic_media_pause, "Pause", pausePending)
            .addAction(android.R.drawable.ic_media_play, "Resume", resumePending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun stopRuntime() {
        _isRuntimeActive.value = false
        adaptiveEngine.stop()
        captureEngine.release()
        serviceScope.cancel()
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        stopRuntime()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
