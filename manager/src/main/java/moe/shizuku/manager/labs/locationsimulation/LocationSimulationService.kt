// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.locationsimulation

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.shizuku.manager.R

/**
 * Foreground service hosting transparent mock-location simulation with an ongoing notification
 * and a functional Stop action. Periodically re-publishes fixed mock coordinates so Android's
 * location providers do not overwrite them after a few seconds, and reports startup failures
 * cleanly to [LocationSimulationStateStore].
 */
class LocationSimulationService : Service() {
    private lateinit var engine: LocationSimulationEngine
    private lateinit var controller: LocationSimulationController
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var fixedPushJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        engine = LocationSimulationEngine(this)
        controller = LocationSimulationController(engine)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSimulation()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_FIXED -> {
                val lat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
                val lon = intent.getDoubleExtra(EXTRA_LON, Double.NaN)
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
                val coord = SimulatedCoordinate(lat, lon)
                if (!coord.isValid) {
                    LocationSimulationStateStore.update(
                        LocationSimulationState(
                            status = LocationSimulationStatus.ERROR,
                            errorMessage = "Latitude must be -90..90 and longitude -180..180."
                        )
                    )
                    stopSimulation()
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!hasLocationPermission(this)) {
                    LocationSimulationStateStore.update(
                        LocationSimulationState(
                            status = LocationSimulationStatus.PERMISSION_REQUIRED,
                            errorMessage = "Location permission is required before starting Location Simulation."
                        )
                    )
                    stopSimulation()
                    stopSelf()
                    return START_NOT_STICKY
                }
                val contentText = "Simulating ${label.ifBlank { "%.4f, %.4f".format(lat, lon) }}"
                if (!startForegroundSafely(contentText)) {
                    LocationSimulationStateStore.update(
                        LocationSimulationState(
                            status = LocationSimulationStatus.ERROR,
                            errorMessage = "Could not start foreground service. Check notification and location permissions."
                        )
                    )
                    stopSimulation()
                    stopSelf()
                    return START_NOT_STICKY
                }
                startFixedLoop(coord, label)
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startFixedLoop(coordinate: SimulatedCoordinate, label: String) {
        fixedPushJob?.cancel()
        val initialState = controller.startFixed(coordinate, label)
        if (initialState.status != LocationSimulationStatus.ACTIVE) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        fixedPushJob = serviceScope.launch {
            while (isActive) {
                delay(REFRESH_INTERVAL_MS)
                val nextState = controller.startFixed(coordinate, label)
                if (nextState.status != LocationSimulationStatus.ACTIVE) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
            }
        }
    }

    private fun stopSimulation() {
        fixedPushJob?.cancel()
        fixedPushJob = null
        controller.stop()
    }

    override fun onDestroy() {
        stopSimulation()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundSafely(contentText: String): Boolean {
        val notification = buildNotification(contentText)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Location Simulation",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val stopIntent = Intent(this, LocationSimulationService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle("OmniShizuku Location Simulation")
            .setContentText(contentText)
            .setOngoing(true)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "omni_location_simulation"
        private const val NOTIFICATION_ID = 4912
        private const val REFRESH_INTERVAL_MS = 1000L
        const val ACTION_START_FIXED = "moe.shizuku.manager.action.LOCATION_SIM_START_FIXED"
        const val ACTION_STOP = "moe.shizuku.manager.action.LOCATION_SIM_STOP"
        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LON = "extra_lon"
        const val EXTRA_LABEL = "extra_label"

        fun hasLocationPermission(context: Context): Boolean {
            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
            return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
        }

        fun startFixed(context: Context, coordinate: SimulatedCoordinate, label: String = ""): Boolean {
            if (!coordinate.isValid || !hasLocationPermission(context)) return false
            val intent = Intent(context, LocationSimulationService::class.java)
                .setAction(ACTION_START_FIXED)
                .putExtra(EXTRA_LAT, coordinate.latitude)
                .putExtra(EXTRA_LON, coordinate.longitude)
                .putExtra(EXTRA_LABEL, label)
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalStateException) {
                false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationSimulationService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
