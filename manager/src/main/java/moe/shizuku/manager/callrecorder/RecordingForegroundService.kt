package moe.shizuku.manager.callrecorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.R
import java.io.File

/**
 * Foreground service that manages background call recording using Android [MediaRecorder].
 */
class RecordingForegroundService : Service() {
    companion object {
        private const val TAG = "OmniCallRecorderService"
        private const val NOTIFICATION_ID = 2002
        private const val CHANNEL_ID = "call_recording_channel"
        private const val CHANNEL_NAME = "Call Recording Active"

        const val ACTION_START = "com.krishna.omnishizuku.action.START_RECORDING"
        const val ACTION_STOP = "com.krishna.omnishizuku.action.STOP_RECORDING"
        const val ACTION_PAUSE = "com.krishna.omnishizuku.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "com.krishna.omnishizuku.action.RESUME_RECORDING"
    }

    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecordingSession()
            ACTION_STOP -> stopRecordingSession()
            ACTION_PAUSE -> pauseRecordingSession()
            ACTION_RESUME -> resumeRecordingSession()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseRecorder()
        super.onDestroy()
    }

    private fun startRecordingSession() {
        val state = RecordingStateHolder.sessionState.value
        if (mediaRecorder != null || RecordingStateHolder.isRecording ||
            state == RecordingSessionState.Starting || state == RecordingSessionState.Stopping
        ) {
            Log.d(TAG, "Session already active or transitioning: $state")
            return
        }

        val format = CallRecorderPrefs.format(this)
        val targetFile = CallRecorderPrefs.createOutputFile(this, format)
        outputFile = targetFile
        RecordingStateHolder.setStarting(targetFile.name)

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Recording active..."))

        val recorder = CallRecorderPrefs.startMediaRecorder(this, targetFile, format)
        if (recorder == null) {
            Log.e(TAG, "Failed to start MediaRecorder for ${targetFile.name}")
            runCatching { targetFile.delete() }
            outputFile = null
            RecordingStateHolder.setError("Could not start audio recording")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        mediaRecorder = recorder
        RecordingStateHolder.setRecording()
        updateNotification("Recording (${format.ext.uppercase()})...")
    }

    private fun pauseRecordingSession() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            RecordingStateHolder.sessionState.value == RecordingSessionState.Recording
        ) {
            runCatching {
                mediaRecorder?.pause()
                RecordingStateHolder.setPaused()
                updateNotification("Recording paused")
            }.onFailure { Log.w(TAG, "Failed to pause recording", it) }
        }
    }

    private fun resumeRecordingSession() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            RecordingStateHolder.sessionState.value == RecordingSessionState.Paused
        ) {
            runCatching {
                mediaRecorder?.resume()
                RecordingStateHolder.setResumed()
                updateNotification("Recording active...")
            }.onFailure { Log.w(TAG, "Failed to resume recording", it) }
        }
    }

    private fun stopRecordingSession() {
        val state = RecordingStateHolder.sessionState.value
        if (state == RecordingSessionState.Idle && mediaRecorder == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        if (state == RecordingSessionState.Stopping) return

        if (RecordingStateHolder.isRecording || state == RecordingSessionState.Starting) {
            RecordingStateHolder.setStopping()
        }

        releaseRecorder()
        RecordingStateHolder.setStopped()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseRecorder() {
        val recorder = mediaRecorder ?: return
        mediaRecorder = null
        runCatching { recorder.stop() }.onFailure {
            Log.w(TAG, "MediaRecorder stop failed", it)
            outputFile?.let { file ->
                if (file.exists() && file.length() == 0L) {
                    runCatching { file.delete() }
                }
            }
        }
        runCatching { recorder.release() }
        outputFile = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Displays live call recording status"
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, RecordingForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OmniShizuku Call Recorder")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_server_ok_24dp)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPending)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(text))
    }
}
