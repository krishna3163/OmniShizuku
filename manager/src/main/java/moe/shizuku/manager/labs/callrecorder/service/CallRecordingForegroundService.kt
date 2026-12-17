package moe.shizuku.manager.labs.callrecorder.service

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingState
import moe.shizuku.manager.labs.callrecorder.recording.RecordingController

/**
 * Foreground service keeping active Call Recorder sessions alive reliably on Android 8–16+.
 * Declares `microphone|specialUse` foreground service types and shows Pause/Resume & Stop controls.
 * Never silently records: an ongoing notification is always created on start.
 */
class CallRecordingForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val direction = intent.getStringExtra(EXTRA_DIRECTION)
                    ?.let { runCatching { CallDirection.valueOf(it) }.getOrNull() }
                    ?: CallDirection.MANUAL
                val phoneLabel = intent.getStringExtra(EXTRA_PHONE_LABEL)

                promoteToForeground(buildNotification("Preparing recording...", isPaused = false, elapsedMs = 0L))

                serviceScope.launch {
                    val started = RecordingController.startRecording(
                        context = this@CallRecordingForegroundService,
                        direction = direction,
                        phoneLabel = phoneLabel
                    )
                    if (!started) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        observeRecordingState()
                    }
                }
            }
            ACTION_TOGGLE_PAUSE -> {
                serviceScope.launch {
                    RecordingController.togglePauseResume()
                }
            }
            ACTION_STOP -> {
                serviceScope.launch {
                    RecordingController.stopRecording(this@CallRecordingForegroundService)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            else -> {
                if (RecordingController.state.value !is RecordingState.Recording) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun observeRecordingState() {
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            var lastSecond = -1L
            var lastPaused: Boolean? = null
            RecordingController.state.collectLatest { state ->
                when (state) {
                    is RecordingState.Recording -> {
                        val sec = state.elapsedMs / 1000L
                        if (sec != lastSecond || lastPaused != state.isPaused) {
                            lastSecond = sec
                            lastPaused = state.isPaused
                            val statusText = if (state.isPaused) {
                                "Paused · ${formatClock(state.elapsedMs)}"
                            } else {
                                "Recording (${state.direction.displayName}) · ${formatClock(state.elapsedMs)}"
                            }
                            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                            manager?.notify(
                                NOTIFICATION_ID,
                                buildNotification(statusText, state.isPaused, state.elapsedMs)
                            )
                        }
                    }
                    is RecordingState.Idle,
                    is RecordingState.Error -> {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(statusText: String, isPaused: Boolean, elapsedMs: Long): Notification {
        val stopIntent = Intent(this, CallRecordingForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, CallRecordingForegroundService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val pausePending = PendingIntent.getService(
            this,
            102,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_sound)
            .setContentTitle("OmniShizuku Call Recorder")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setUsesChronometer(false)
            .addAction(0, if (isPaused) "Resume" else "Pause", pausePending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Call Recorder",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Ongoing notification shown while recording is active."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    override fun onDestroy() {
        stateObserverJob?.cancel()
        if (RecordingController.state.value is RecordingState.Recording) {
            RecordingController.abortIfRunning(this)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun formatClock(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format("%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    companion object {
        const val CHANNEL_ID = "omnishizuku_call_recorder"
        const val NOTIFICATION_ID = 4721

        const val ACTION_START = "com.krishna.omnishizuku.callrecorder.ACTION_START"
        const val ACTION_STOP = "com.krishna.omnishizuku.callrecorder.ACTION_STOP"
        const val ACTION_TOGGLE_PAUSE = "com.krishna.omnishizuku.callrecorder.ACTION_TOGGLE_PAUSE"

        const val EXTRA_DIRECTION = "direction"
        const val EXTRA_PHONE_LABEL = "phone_label"

        fun start(
            context: Context,
            direction: CallDirection = CallDirection.MANUAL,
            phoneLabel: String? = null
        ) {
            val intent = Intent(context, CallRecordingForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DIRECTION, direction.name)
                if (phoneLabel != null) putExtra(EXTRA_PHONE_LABEL, phoneLabel)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun togglePause(context: Context) {
            val intent = Intent(context, CallRecordingForegroundService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallRecordingForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
