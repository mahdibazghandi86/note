package ir.vandad.note.whisper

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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import ir.vandad.note.MainActivity
import ir.vandad.note.NoteApplication
import ir.vandad.note.R
import ir.vandad.note.util.persianCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Starts and stops the foreground service that keeps a conversion job alive. */
class WhisperServiceController(context: Context) : WhisperJobNotifier {
    private val appContext = context.applicationContext

    override fun start() {
        val intent = Intent(appContext, WhisperService::class.java)
        ContextCompat.startForegroundService(appContext, intent)
    }

    override fun stop() {
        runCatching { appContext.stopService(Intent(appContext, WhisperService::class.java)) }
    }
}

/**
 * Foreground service with a progress notification for high-quality whisper
 * transcription. All work happens through [WhisperJobManager]; this service
 * only keeps the process alive and shows progress.
 */
class WhisperService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observer: Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = (application as? NoteApplication)?.whisperJobManager
        if (intent?.action == ACTION_CANCEL) {
            manager?.cancel()
            return START_NOT_STICKY
        }
        val currentState = manager?.state?.value ?: WhisperJobState.Idle
        startForegroundCompat(buildNotification(currentState))
        observer?.cancel()
        observer = serviceScope.launch {
            manager?.state?.collectLatest { state ->
                if (state is WhisperJobState.Working) {
                    val notificationManager = getSystemService(NotificationManager::class.java)
                    notificationManager?.notify(NOTIFICATION_ID, buildNotification(state))
                } else {
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observer?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat(notification: Notification) {
        when {
            Build.VERSION.SDK_INT >= 35 -> startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
            )

            Build.VERSION.SDK_INT >= 29 -> startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )

            else -> startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.whisper_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.whisper_notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(state: WhisperJobState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_whisper)
            .setContentTitle(getString(R.string.whisper_notification_title))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)

        when (state) {
            is WhisperJobState.Working -> {
                val percent = (state.progress * 100f).roundToInt().coerceIn(0, 100)
                builder.setContentText(statusText(state))
                builder.setProgress(100, percent, state.stage != WhisperStage.TRANSCRIBING)
                if (!state.cancelling) {
                    val cancelIntent = PendingIntent.getService(
                        this,
                        1,
                        Intent(this, WhisperService::class.java).setAction(ACTION_CANCEL),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.addAction(
                        R.drawable.ic_notification_whisper,
                        getString(R.string.whisper_cancel),
                        cancelIntent,
                    )
                }
            }

            else -> builder.setContentText(getString(R.string.whisper_notification_finished))
        }
        return builder.build()
    }

    private fun statusText(state: WhisperJobState.Working): String = when {
        state.cancelling -> getString(R.string.whisper_status_cancelling)
        state.stage == WhisperStage.COPYING -> getString(R.string.whisper_status_copying)
        state.stage == WhisperStage.DECODING -> getString(R.string.whisper_status_decoding)
        state.stage == WhisperStage.LOADING_MODEL -> getString(R.string.whisper_status_loading_model)
        else -> getString(
            R.string.whisper_status_transcribing,
            persianCount(state.chunkIndex),
            persianCount(state.chunkCount),
        )
    }

    companion object {
        const val ACTION_CANCEL = "ir.vandad.note.whisper.CANCEL"
        private const val CHANNEL_ID = "whisper_jobs"
        private const val NOTIFICATION_ID = 1909
    }
}
