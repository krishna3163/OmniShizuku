// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.gestures

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import moe.shizuku.manager.R
import moe.shizuku.manager.home.HomeActivity
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Foreground sensor monitor that executes configured Advanced Gestures
 * (Back Tap, Twist for Camera, Flip to DND, Shake for Torch) using hardware sensors.
 */
class GestureMonitorService : Service(), SensorEventListener {

    companion object {
        private const val TAG = "GestureMonitorService"
        private const val CHANNEL_ID = "advanced_gestures_channel"
        private const val NOTIF_ID = 4401

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var lastDetectedSummary: String? = null
            private set

        fun sync(context: Context) {
            val settings = GestureEngine.loadSettings(context)
            val appCtx = context.applicationContext
            if (GestureEngine.hasAnyGestureEnabled(settings)) {
                val intent = Intent(appCtx, GestureMonitorService::class.java)
                runCatching {
                    ContextCompat.startForegroundService(appCtx, intent)
                }.onFailure {
                    Log.w(TAG, "Failed to start GestureMonitorService", it)
                }
            } else {
                appCtx.stopService(Intent(appCtx, GestureMonitorService::class.java))
            }
        }
    }

    private lateinit var sensorManager: SensorManager
    private lateinit var powerManager: PowerManager
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var currentSettings = GestureSettings()
    @Volatile private var isProximityNear = false

    // Low-pass gravity estimate for isolating linear acceleration spikes (tap / shake)
    private val gravity = FloatArray(3)
    private var gravityInitialized = false

    // Back Tap state
    private var tapCount = 0
    private var lastTapAt = 0L
    private val tapCommitRunnable = Runnable { commitBackTaps() }

    // Shake state
    private var shakeCount = 0
    private var lastShakePeakAt = 0L
    private var lastShakeFireAt = 0L

    // Twist state
    private var firstTwistDir = 0
    private var firstTwistAt = 0L
    private var lastTwistFireAt = 0L

    // Flip to DND state
    private var faceDownSince = 0L
    private var faceUpSince = 0L
    private var flipDndActive = false

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isRunning = true
        createNotificationChannel()
        startForegroundCompat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        currentSettings = GestureEngine.loadSettings(this)
        if (!GestureEngine.hasAnyGestureEnabled(currentSettings)) {
            stopSelf()
            return START_NOT_STICKY
        }
        registerSensors()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        mainHandler.removeCallbacks(tapCommitRunnable)
        runCatching { sensorManager.unregisterListener(this) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Advanced Gestures",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Monitors hardware sensors for configured gestures"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun startForegroundCompat() {
        val launchIntent = Intent(this, HomeActivity::class.java)
        val pi = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Advanced Gestures Active")
            .setContentText("Listening for configured hardware gestures")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun registerSensors() {
        sensorManager.unregisterListener(this)
        val s = currentSettings
        val needAccel = s.backTapEnabled || s.shakeEnabled || s.flipToDndEnabled || s.twistEnabled
        if (needAccel) {
            val delay = if (s.backTapEnabled || s.shakeEnabled || s.twistEnabled) {
                SensorManager.SENSOR_DELAY_GAME
            } else {
                SensorManager.SENSOR_DELAY_NORMAL
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensorManager.registerListener(this, it, delay)
            }
        }
        if (s.twistEnabled) {
            sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
        if (s.blockInPocket || s.twistProximityGuard || s.shakeProximityGuard) {
            sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent) {
        val s = currentSettings
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                isProximityNear = event.values[0] < event.sensor.maximumRange
            }
            Sensor.TYPE_ACCELEROMETER -> {
                handleAccelerometer(event.values, s)
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (s.twistEnabled) {
                    handleGyroTwist(event.values, s)
                }
            }
        }
    }

    private fun passesContextualGates(s: GestureSettings, checkProximity: Boolean = s.blockInPocket): Boolean {
        if (checkProximity && isProximityNear) return false
        if (s.blockDuringCall && GestureEngine.isInCall(this)) return false
        if (s.blockScreenOff && !powerManager.isInteractive) return false
        if (s.blockWhileCharging && GestureEngine.isCharging(this)) return false
        return true
    }

    private fun handleAccelerometer(values: FloatArray, s: GestureSettings) {
        val alpha = 0.8f
        if (!gravityInitialized) {
            gravity[0] = values[0]
            gravity[1] = values[1]
            gravity[2] = values[2]
            gravityInitialized = true
            return
        }
        gravity[0] = alpha * gravity[0] + (1f - alpha) * values[0]
        gravity[1] = alpha * gravity[1] + (1f - alpha) * values[1]
        gravity[2] = alpha * gravity[2] + (1f - alpha) * values[2]

        val lx = values[0] - gravity[0]
        val ly = values[1] - gravity[1]
        val lz = values[2] - gravity[2]
        val linearMag = sqrt(lx * lx + ly * ly + lz * lz)
        val now = SystemClock.elapsedRealtime()

        // 1. Flip to DND (based on smoothed gravity Z axis)
        if (s.flipToDndEnabled) {
            handleFlipDnd(gravity[2], now, s)
        }

        if (!passesContextualGates(s)) return

        // 2. Back Tap (sharp Z-dominant impulse)
        if (s.backTapEnabled) {
            val tapThreshold = 11.5f - s.backTapSensitivity * 7.5f // ~4.0 to 10.75 m/s^2
            if (abs(lz) > tapThreshold && linearMag > tapThreshold && now - lastTapAt >= 90L) {
                lastTapAt = now
                tapCount++
                mainHandler.removeCallbacks(tapCommitRunnable)
                if (tapCount >= 3) {
                    commitBackTaps()
                } else {
                    mainHandler.postDelayed(tapCommitRunnable, s.backTapDebounceMs)
                }
            }
        }

        // 3. Shake for Torch
        if (s.shakeEnabled && passesContextualGates(s, checkProximity = s.blockInPocket || s.shakeProximityGuard)) {
            val shakeThreshold = 17.5f - s.shakeSensitivity * 9.5f // ~8.0 to 16.5 m/s^2
            if (linearMag > shakeThreshold && now - lastShakeFireAt >= s.shakeCooldownMs) {
                if (now - lastShakePeakAt > 650L) {
                    shakeCount = 0
                }
                if (now - lastShakePeakAt >= 120L) {
                    lastShakePeakAt = now
                    shakeCount++
                    val required = if (s.shakeDoubleRequired) 2 else 1
                    if (shakeCount >= required) {
                        shakeCount = 0
                        lastShakeFireAt = now
                        fireAction("Shake", GestureAction.TOGGLE_TORCH)
                    }
                }
            }
        }
    }

    private fun commitBackTaps() {
        val count = tapCount
        tapCount = 0
        val s = currentSettings
        if (!s.backTapEnabled || !passesContextualGates(s)) return
        val action = when (count) {
            1 -> s.backTapSingleAction
            2 -> s.backTapDoubleAction
            else -> s.backTapTripleAction
        }
        if (action != GestureAction.NONE) {
            fireAction("Back Tap ($count×)", action)
        }
    }

    private fun handleGyroTwist(values: FloatArray, s: GestureSettings) {
        if (!passesContextualGates(s, checkProximity = s.blockInPocket || s.twistProximityGuard)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastTwistFireAt < s.twistCooldownMs) return

        val threshold = 6.5f - s.twistSensitivity * 3.5f // ~3.0 to 6.15 rad/s
        val dominant = if (abs(values[1]) >= abs(values[2])) values[1] else values[2]
        if (abs(dominant) < threshold) return

        val dir = if (dominant > 0f) 1 else -1
        if (firstTwistDir == 0 || now - firstTwistAt > 700L) {
            firstTwistDir = dir
            firstTwistAt = now
        } else if (dir != firstTwistDir && now - firstTwistAt >= 60L) {
            firstTwistDir = 0
            lastTwistFireAt = now
            fireAction("Twist", GestureAction.OPEN_CAMERA)
        }
    }

    private fun handleFlipDnd(gz: Float, now: Long, s: GestureSettings) {
        if (gz < -7.8f) {
            faceUpSince = 0L
            if (faceDownSince == 0L) faceDownSince = now
            if (!flipDndActive && now - faceDownSince >= 600L && passesContextualGates(s, checkProximity = false)) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.isNotificationPolicyAccessGranted) {
                    val current = nm.currentInterruptionFilter
                    if (current == NotificationManager.INTERRUPTION_FILTER_ALL) {
                        GestureEngine.saveSettings(this, s.copy(previousDndFilter = current))
                        nm.setInterruptionFilter(s.flipDndMode)
                    }
                    flipDndActive = true
                    lastDetectedSummary = "Flip to DND: ON"
                }
            }
        } else if (gz > 5.0f) {
            faceDownSince = 0L
            if (faceUpSince == 0L) faceUpSince = now
            if (flipDndActive && now - faceUpSince >= 500L) {
                flipDndActive = false
                if (s.flipRestorePrevious) {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                    if (nm.isNotificationPolicyAccessGranted) {
                        nm.setInterruptionFilter(s.previousDndFilter)
                        lastDetectedSummary = "Flip to DND: Restored"
                    }
                }
            }
        } else {
            faceDownSince = 0L
            faceUpSince = 0L
        }
    }

    private fun fireAction(source: String, action: GestureAction) {
        mainHandler.post {
            val res = GestureEngine.executeAction(this, action)
            lastDetectedSummary = "$source -> ${res.getOrElse { it.message ?: "Failed" }}"
        }
    }
}
