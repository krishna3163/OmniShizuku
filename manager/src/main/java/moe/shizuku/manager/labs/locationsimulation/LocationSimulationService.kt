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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import moe.shizuku.manager.R

/**
 * Foreground service hosting transparent mock-location simulation with an ongoing notification,
 * periodic refresh loop for fixed coordinates, route stepping support, and a safe Stop action.
 */
class LocationSimulationService : Service() {
    private lateinit var engine: LocationSimulationEngine
    private lateinit var controller: LocationSimulationController
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tickRunnable: Runnable? = null

    private var activeRouteWaypoints: List<SimulatedCoordinate> = emptyList()
    private var activeRouteDistanceMeters: Double = 0.0
    private var activeRouteSpeedMps: Float = 1.4f
    private var activeRouteLabel: String = ""
    private var isPaused: Boolean = false

    override fun onCreate() {
        super.onCreate()
        engine = LocationSimulationEngine(this)
        controller = LocationSimulationController(engine)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cancelLoop()
                controller.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                isPaused = true
                controller.pause()
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                isPaused = false
                if (activeRouteWaypoints.size >= 2 && tickRunnable == null) {
                    startRouteLoop()
                }
                return START_NOT_STICKY
            }
            ACTION_START_FIXED -> {
                cancelLoop()
                isPaused = false
                val lat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
                val lon = intent.getDoubleExtra(EXTRA_LON, Double.NaN)
                val alt = intent.getDoubleExtra(EXTRA_ALT, 0.0)
                val acc = intent.getFloatExtra(EXTRA_ACC, 5.0f)
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
                val coord = SimulatedCoordinate(lat, lon, altitudeMeters = alt, accuracyMeters = acc)
                if (!coord.isValid || !hasLocationPermission(this)) {
                    LocationSimulationStateStore.update(
                        LocationSimulationState(
                            status = if (!hasLocationPermission(this)) {
                                LocationSimulationStatus.PERMISSION_REQUIRED
                            } else {
                                LocationSimulationStatus.ERROR
                            },
                            errorMessage = if (!hasLocationPermission(this)) {
                                "Location permission is required before starting simulation."
                            } else {
                                "Invalid coordinates."
                            }
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                val contentText = "Simulating ${label.ifBlank { "%.4f, %.4f".format(lat, lon) }}"
                if (!startForegroundSafely(contentText)) {
                    LocationSimulationStateStore.update(
                        LocationSimulationState(
                            status = LocationSimulationStatus.ERROR,
                            errorMessage = "Could not start foreground location service."
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                val state = controller.startFixed(coord, label)
                if (state.status != LocationSimulationStatus.ACTIVE) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                startFixedRefreshLoop(coord, label)
                return START_NOT_STICKY
            }
            ACTION_START_ROUTE -> {
                cancelLoop()
                isPaused = false
                val sLat = intent.getDoubleExtra(EXTRA_START_LAT, Double.NaN)
                val sLon = intent.getDoubleExtra(EXTRA_START_LON, Double.NaN)
                val eLat = intent.getDoubleExtra(EXTRA_END_LAT, Double.NaN)
                val eLon = intent.getDoubleExtra(EXTRA_END_LON, Double.NaN)
                val speedMps = intent.getFloatExtra(EXTRA_SPEED_MPS, 1.4f).coerceAtLeast(0.1f)
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "Route" }
                val start = SimulatedCoordinate(sLat, sLon)
                val end = SimulatedCoordinate(eLat, eLon)
                if (!start.isValid || !end.isValid || !hasLocationPermission(this)) {
                    LocationSimulationStateStore.update(
                        LocationSimulationState(
                            status = if (!hasLocationPermission(this)) {
                                LocationSimulationStatus.PERMISSION_REQUIRED
                            } else {
                                LocationSimulationStatus.ERROR
                            },
                            mode = LocationSimulationMode.ROUTE,
                            errorMessage = if (!hasLocationPermission(this)) {
                                "Location permission is required before starting route simulation."
                            } else {
                                "Enter valid start and destination coordinates."
                            }
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!startForegroundSafely("Simulating $label")) {
                    LocationSimulationStateStore.update(
                        LocationSimulationState(
                            status = LocationSimulationStatus.ERROR,
                            mode = LocationSimulationMode.ROUTE,
                            errorMessage = "Could not start foreground location service."
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                activeRouteWaypoints = listOf(start, end)
                activeRouteDistanceMeters = 0.0
                activeRouteSpeedMps = speedMps
                activeRouteLabel = label
                startRouteLoop()
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    override fun onDestroy() {
        cancelLoop()
        val currentStatus = LocationSimulationStateStore.state.value.status
        if (currentStatus == LocationSimulationStatus.ERROR ||
            currentStatus == LocationSimulationStatus.PERMISSION_REQUIRED
        ) {
            engine.stopAndCleanup()
        } else {
            controller.stop()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startFixedRefreshLoop(coord: SimulatedCoordinate, label: String) {
        val runnable = object : Runnable {
            override fun run() {
                if (!isPaused) {
                    val state = controller.startFixed(coord, label)
                    if (state.status != LocationSimulationStatus.ACTIVE) {
                        cancelLoop()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return
                    }
                }
                mainHandler.postDelayed(this, REFRESH_INTERVAL_MS)
            }
        }
        tickRunnable = runnable
        mainHandler.postDelayed(runnable, REFRESH_INTERVAL_MS)
    }

    private fun startRouteLoop() {
        val runnable = object : Runnable {
            override fun run() {
                if (!isPaused) {
                    val snap = RouteSimulationEngine.sampleAtDistance(
                        waypoints = activeRouteWaypoints,
                        distanceMeters = activeRouteDistanceMeters,
                        speedMetersPerSecond = activeRouteSpeedMps
                    )
                    if (snap == null) {
                        cancelLoop()
                        controller.stop()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return
                    }
                    val state = controller.pushRouteSnapshot(snap, activeRouteLabel)
                    if (state.status == LocationSimulationStatus.PERMISSION_REQUIRED ||
                        state.status == LocationSimulationStatus.ERROR
                    ) {
                        cancelLoop()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return
                    }
                    if (snap.completed) {
                        cancelLoop()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return
                    }
                    activeRouteDistanceMeters += activeRouteSpeedMps * (REFRESH_INTERVAL_MS / 1000.0)
                }
                mainHandler.postDelayed(this, REFRESH_INTERVAL_MS)
            }
        }
        tickRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun cancelLoop() {
        tickRunnable?.let { mainHandler.removeCallbacks(it) }
        tickRunnable = null
    }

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
        private const val REFRESH_INTERVAL_MS = 1_000L
        const val ACTION_START_FIXED = "moe.shizuku.manager.action.LOCATION_SIM_START_FIXED"
        const val ACTION_START_ROUTE = "moe.shizuku.manager.action.LOCATION_SIM_START_ROUTE"
        const val ACTION_PAUSE = "moe.shizuku.manager.action.LOCATION_SIM_PAUSE"
        const val ACTION_RESUME = "moe.shizuku.manager.action.LOCATION_SIM_RESUME"
        const val ACTION_STOP = "moe.shizuku.manager.action.LOCATION_SIM_STOP"
        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LON = "extra_lon"
        const val EXTRA_ALT = "extra_alt"
        const val EXTRA_ACC = "extra_acc"
        const val EXTRA_START_LAT = "extra_start_lat"
        const val EXTRA_START_LON = "extra_start_lon"
        const val EXTRA_END_LAT = "extra_end_lat"
        const val EXTRA_END_LON = "extra_end_lon"
        const val EXTRA_SPEED_MPS = "extra_speed_mps"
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
                .putExtra(EXTRA_ALT, coordinate.altitudeMeters)
                .putExtra(EXTRA_ACC, coordinate.accuracyMeters)
                .putExtra(EXTRA_LABEL, label)
            return launchForegroundService(context, intent)
        }

        fun startRoute(
            context: Context,
            start: SimulatedCoordinate,
            end: SimulatedCoordinate,
            speedMetersPerSecond: Float,
            label: String = "Route"
        ): Boolean {
            if (!start.isValid || !end.isValid || !hasLocationPermission(context)) return false
            val intent = Intent(context, LocationSimulationService::class.java)
                .setAction(ACTION_START_ROUTE)
                .putExtra(EXTRA_START_LAT, start.latitude)
                .putExtra(EXTRA_START_LON, start.longitude)
                .putExtra(EXTRA_END_LAT, end.latitude)
                .putExtra(EXTRA_END_LON, end.longitude)
                .putExtra(EXTRA_SPEED_MPS, speedMetersPerSecond)
                .putExtra(EXTRA_LABEL, label)
            return launchForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, LocationSimulationService::class.java).setAction(ACTION_PAUSE)
            runCatching { context.startService(intent) }
        }

        fun resume(context: Context) {
            val intent = Intent(context, LocationSimulationService::class.java).setAction(ACTION_RESUME)
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationSimulationService::class.java)
            runCatching { context.stopService(intent) }
            LocationSimulationStateStore.update(LocationSimulationState(status = LocationSimulationStatus.IDLE))
        }

        private fun launchForegroundService(context: Context, intent: Intent): Boolean {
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
    }
}
