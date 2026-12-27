// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.locationsimulation

import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class LocationSimulationMode { FIXED, ROUTE }

enum class LocationSimulationStatus {
    IDLE,
    ACTIVE,
    PAUSED,
    PERMISSION_REQUIRED,
    PROVIDER_UNAVAILABLE,
    ERROR
}

data class SimulatedCoordinate(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double = 0.0,
    val accuracyMeters: Float = 5.0f
) {
    val isValid: Boolean
        get() = latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0 &&
            altitudeMeters.isFinite() &&
            accuracyMeters.isFinite() &&
            accuracyMeters > 0f
}

data class SavedLocation(
    val id: String,
    val name: String,
    val coordinate: SimulatedCoordinate,
    val isFavorite: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class SimulationHistoryEntry(
    val id: String,
    val label: String,
    val mode: LocationSimulationMode,
    val startCoordinate: SimulatedCoordinate,
    val endCoordinate: SimulatedCoordinate? = null,
    val timestampMs: Long
)

data class RouteSnapshot(
    val coordinate: SimulatedCoordinate,
    val bearingDegrees: Float,
    val speedMetersPerSecond: Float,
    val distanceTraveledMeters: Double,
    val totalDistanceMeters: Double,
    val progress: Float,
    val remainingSeconds: Long,
    val completed: Boolean
)

data class LocationSimulationState(
    val status: LocationSimulationStatus = LocationSimulationStatus.IDLE,
    val mode: LocationSimulationMode = LocationSimulationMode.FIXED,
    val activeCoordinate: SimulatedCoordinate? = null,
    val activeLabel: String = "",
    val routeProgress: Float = 0f,
    val speedMetersPerSecond: Float = 1.4f,
    val bearingDegrees: Float = 0f,
    val remainingSeconds: Long = 0L,
    val errorMessage: String? = null
)

/**
 * Shared state holder so [LocationSimulationService] publishes real execution status
 * (ACTIVE, PAUSED, IDLE, PERMISSION_REQUIRED, ERROR) directly to Compose UI.
 */
object LocationSimulationStateStore {
    private val _state = MutableStateFlow(LocationSimulationState())
    val state: StateFlow<LocationSimulationState> = _state.asStateFlow()

    fun update(next: LocationSimulationState) {
        _state.value = next
    }
}

/**
 * Pure, testable route interpolation and geodesic math engine for OmniShizuku Labs
 * Location Simulation. Supports fixed coordinates, multi-waypoint routes, pause/resume,
 * bearing, speed, progress, and completion detection.
 */
object RouteSimulationEngine {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(a: SimulatedCoordinate, b: SimulatedCoordinate): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    fun bearingDegrees(from: SimulatedCoordinate, to: SimulatedCoordinate): Float {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = (atan2(y, x) * 180.0 / PI + 360.0) % 360.0
        return deg.toFloat()
    }

    fun totalDistanceMeters(waypoints: List<SimulatedCoordinate>): Double {
        if (waypoints.size < 2) return 0.0
        var total = 0.0
        for (i in 0 until waypoints.lastIndex) {
            total += haversineMeters(waypoints[i], waypoints[i + 1])
        }
        return total
    }

    fun sampleAtDistance(
        waypoints: List<SimulatedCoordinate>,
        distanceMeters: Double,
        speedMetersPerSecond: Float
    ): RouteSnapshot? {
        if (waypoints.isEmpty() || waypoints.any { !it.isValid }) return null
        if (waypoints.size == 1) {
            return RouteSnapshot(
                coordinate = waypoints.first(),
                bearingDegrees = 0f,
                speedMetersPerSecond = 0f,
                distanceTraveledMeters = 0.0,
                totalDistanceMeters = 0.0,
                progress = 1f,
                remainingSeconds = 0L,
                completed = true
            )
        }
        val safeSpeed = speedMetersPerSecond.coerceAtLeast(0.1f)
        val total = totalDistanceMeters(waypoints)
        val clamped = distanceMeters.coerceIn(0.0, total)
        var accumulated = 0.0

        for (i in 0 until waypoints.lastIndex) {
            val start = waypoints[i]
            val end = waypoints[i + 1]
            val segLen = haversineMeters(start, end)
            if (clamped <= accumulated + segLen || i == waypoints.lastIndex - 1) {
                val fraction = if (segLen <= 0.0) 1.0 else ((clamped - accumulated) / segLen).coerceIn(0.0, 1.0)
                val interp = SimulatedCoordinate(
                    latitude = start.latitude + (end.latitude - start.latitude) * fraction,
                    longitude = start.longitude + (end.longitude - start.longitude) * fraction,
                    altitudeMeters = start.altitudeMeters + (end.altitudeMeters - start.altitudeMeters) * fraction,
                    accuracyMeters = start.accuracyMeters
                )
                val remaining = ((total - clamped) / safeSpeed).toLong().coerceAtLeast(0L)
                val done = total <= 0.0 || clamped >= total
                return RouteSnapshot(
                    coordinate = interp,
                    bearingDegrees = bearingDegrees(start, end),
                    speedMetersPerSecond = if (done) 0f else safeSpeed,
                    distanceTraveledMeters = clamped,
                    totalDistanceMeters = total,
                    progress = if (total <= 0.0) 1f else (clamped / total).toFloat().coerceIn(0f, 1f),
                    remainingSeconds = remaining,
                    completed = done
                )
            }
            accumulated += segLen
        }
        return null
    }
}

/**
 * Abstraction for external routing providers (e.g., OSRM). Keeps API endpoints pluggable with
 * zero hardcoded API keys.
 */
interface RoutingProvider {
    suspend fun computeRoute(waypoints: List<SimulatedCoordinate>): Result<List<SimulatedCoordinate>>
}

class StraightLineFallbackRoutingProvider : RoutingProvider {
    override suspend fun computeRoute(waypoints: List<SimulatedCoordinate>): Result<List<SimulatedCoordinate>> {
        if (waypoints.size < 2 || waypoints.any { !it.isValid }) {
            return Result.failure(IllegalArgumentException("At least two valid coordinates are required"))
        }
        return Result.success(waypoints)
    }
}

class LocationSimulationRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSavedLocations(): List<SavedLocation> {
        val raw = prefs.getString(KEY_SAVED, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val coord = SimulatedCoordinate(
                    latitude = o.getDouble("lat"),
                    longitude = o.getDouble("lon"),
                    altitudeMeters = o.optDouble("alt", 0.0),
                    accuracyMeters = o.optDouble("acc", 5.0).toFloat()
                )
                SavedLocation(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    coordinate = coord,
                    isFavorite = o.optBoolean("fav", false),
                    updatedAtMs = o.optLong("ts", 0L)
                )
            }.filter { it.coordinate.isValid }
        }.getOrDefault(emptyList())
    }

    fun saveLocation(item: SavedLocation) {
        if (!item.coordinate.isValid) return
        val updated = loadSavedLocations().filterNot { it.id == item.id } + item
        persistSaved(updated)
    }

    fun renameLocation(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        persistSaved(loadSavedLocations().map { if (it.id == id) it.copy(name = trimmed, updatedAtMs = System.currentTimeMillis()) else it })
    }

    fun deleteLocation(id: String) {
        persistSaved(loadSavedLocations().filterNot { it.id == id })
    }

    fun appendHistory(entry: SimulationHistoryEntry) {
        if (!entry.startCoordinate.isValid) return
        val current = loadHistory()
        val updated = (listOf(entry) + current).take(MAX_HISTORY)
        val arr = JSONArray().apply {
            updated.forEach { e ->
                put(
                    JSONObject()
                        .put("id", e.id)
                        .put("label", e.label)
                        .put("mode", e.mode.name)
                        .put("sLat", e.startCoordinate.latitude)
                        .put("sLon", e.startCoordinate.longitude)
                        .put("ts", e.timestampMs)
                )
            }
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun loadHistory(): List<SimulationHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                SimulationHistoryEntry(
                    id = o.getString("id"),
                    label = o.optString("label", ""),
                    mode = runCatching { LocationSimulationMode.valueOf(o.getString("mode")) }
                        .getOrDefault(LocationSimulationMode.FIXED),
                    startCoordinate = SimulatedCoordinate(o.getDouble("sLat"), o.getDouble("sLon")),
                    timestampMs = o.optLong("ts", 0L)
                )
            }.filter { it.startCoordinate.isValid }
        }.getOrDefault(emptyList())
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun persistSaved(list: List<SavedLocation>) {
        val arr = JSONArray().apply {
            list.forEach { item ->
                put(
                    JSONObject()
                        .put("id", item.id)
                        .put("name", item.name)
                        .put("lat", item.coordinate.latitude)
                        .put("lon", item.coordinate.longitude)
                        .put("alt", item.coordinate.altitudeMeters)
                        .put("acc", item.coordinate.accuracyMeters.toDouble())
                        .put("fav", item.isFavorite)
                        .put("ts", item.updatedAtMs)
                )
            }
        }
        prefs.edit().putString(KEY_SAVED, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "omni_location_simulation_prefs"
        private const val KEY_SAVED = "saved_locations"
        private const val KEY_HISTORY = "history_entries"
        private const val MAX_HISTORY = 100
    }
}

/**
 * Transparent Android test-provider engine.
 * Requires the user to authorize OmniShizuku in Developer Options → Select mock location app.
 * Never conceals mock-location flags or bypasses Android location security.
 */
class LocationSimulationEngine(context: Context) {
    private val locationManager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val registeredProviders = mutableSetOf<String>()

    fun pushLocation(
        coordinate: SimulatedCoordinate,
        bearingDegrees: Float = 0f,
        speedMetersPerSecond: Float = 0f
    ): Result<Unit> {
        if (!coordinate.isValid) {
            return Result.failure(IllegalArgumentException("Invalid coordinates"))
        }
        val lm = locationManager
            ?: return Result.failure(IllegalStateException("LocationManager unavailable"))
        return try {
            ensureTestProvider(lm, LocationManager.GPS_PROVIDER)
            // Also publish to NETWORK_PROVIDER and FUSED_PROVIDER (API 31+) so Maps/apps
            // consuming network or fused fixes receive the simulated location consistently.
            runCatching { ensureTestProvider(lm, LocationManager.NETWORK_PROVIDER) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { ensureTestProvider(lm, LocationManager.FUSED_PROVIDER) }
            }

            val nowMs = System.currentTimeMillis()
            val elapsedNanos = SystemClock.elapsedRealtimeNanos()

            registeredProviders.toList().forEach { provider ->
                val loc = Location(provider).apply {
                    latitude = coordinate.latitude
                    longitude = coordinate.longitude
                    altitude = coordinate.altitudeMeters
                    accuracy = coordinate.accuracyMeters
                    bearing = bearingDegrees
                    speed = speedMetersPerSecond
                    time = nowMs
                    elapsedRealtimeNanos = elapsedNanos
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        verticalAccuracyMeters = 1.0f
                        bearingAccuracyDegrees = 1.0f
                        speedAccuracyMetersPerSecond = 0.5f
                    }
                    if (provider == LocationManager.GPS_PROVIDER) {
                        extras = android.os.Bundle().apply { putInt("satellites", 10) }
                    }
                }
                if (provider == LocationManager.GPS_PROVIDER) {
                    try {
                        lm.setTestProviderLocation(provider, loc)
                    } catch (_: IllegalArgumentException) {
                        registeredProviders.remove(provider)
                        ensureTestProvider(lm, provider)
                        lm.setTestProviderLocation(provider, loc)
                    }
                } else {
                    runCatching {
                        lm.setTestProviderLocation(provider, loc)
                    }.onFailure {
                        if (it is IllegalArgumentException) {
                            registeredProviders.remove(provider)
                            runCatching {
                                ensureTestProvider(lm, provider)
                                lm.setTestProviderLocation(provider, loc)
                            }
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (se: SecurityException) {
            runCatching {
                OmniErrorCollector.capture(
                    module = DiagnosticModule.LOCATION_SIMULATION,
                    operation = "set_mock_location",
                    message = se.message ?: "Mock location permission denied",
                    errorCode = "MOCK_LOCATION_SECURITY_EXCEPTION",
                    throwable = se
                )
            }
            Result.failure(se)
        } catch (e: Exception) {
            runCatching {
                OmniErrorCollector.capture(
                    module = DiagnosticModule.LOCATION_SIMULATION,
                    operation = "set_mock_location",
                    message = e.message ?: e.javaClass.simpleName,
                    throwable = e
                )
            }
            Result.failure(e)
        }
    }

    fun stopAndCleanup() {
        val lm = locationManager ?: return
        registeredProviders.toList().forEach { provider ->
            runCatching { lm.setTestProviderEnabled(provider, false) }
            runCatching { lm.removeTestProvider(provider) }
        }
        registeredProviders.clear()
    }

    private fun ensureTestProvider(lm: LocationManager, providerName: String) {
        if (providerName in registeredProviders) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val props = ProviderProperties.Builder()
                .setHasAltitudeSupport(true)
                .setHasBearingSupport(true)
                .setHasSpeedSupport(true)
                .setAccuracy(
                    if (providerName == LocationManager.NETWORK_PROVIDER) {
                        ProviderProperties.ACCURACY_COARSE
                    } else {
                        ProviderProperties.ACCURACY_FINE
                    }
                )
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .build()
            runCatching { lm.removeTestProvider(providerName) }
            lm.addTestProvider(providerName, props)
        } else {
            runCatching { lm.removeTestProvider(providerName) }
            @Suppress("DEPRECATION")
            lm.addTestProvider(
                providerName,
                false, false, false, false,
                true, true, true,
                android.location.Criteria.POWER_LOW,
                if (providerName == LocationManager.NETWORK_PROVIDER) {
                    android.location.Criteria.ACCURACY_COARSE
                } else {
                    android.location.Criteria.ACCURACY_FINE
                }
            )
        }
        try {
            lm.setTestProviderEnabled(providerName, true)
            registeredProviders += providerName
        } catch (t: Throwable) {
            runCatching { lm.removeTestProvider(providerName) }
            throw t
        }
    }
}

class LocationSimulationController(
    private val engine: LocationSimulationEngine
) {
    private val _state = MutableStateFlow(LocationSimulationState())
    val state: StateFlow<LocationSimulationState> = _state.asStateFlow()

    fun startFixed(coordinate: SimulatedCoordinate, label: String = ""): LocationSimulationState {
        if (!coordinate.isValid) {
            return update(
                LocationSimulationState(
                    status = LocationSimulationStatus.ERROR,
                    errorMessage = "Latitude must be -90..90 and longitude -180..180."
                )
            )
        }
        val res = engine.pushLocation(coordinate)
        return if (res.isSuccess) {
            update(
                LocationSimulationState(
                    status = LocationSimulationStatus.ACTIVE,
                    mode = LocationSimulationMode.FIXED,
                    activeCoordinate = coordinate,
                    activeLabel = label,
                    errorMessage = null
                )
            )
        } else {
            val err = res.exceptionOrNull()
            val status = if (err is SecurityException) {
                LocationSimulationStatus.PERMISSION_REQUIRED
            } else {
                LocationSimulationStatus.ERROR
            }
            val msg = if (err is SecurityException) {
                "Enable Developer Options → Select mock location app → OmniShizuku."
            } else {
                err?.message ?: "Failed to publish mock location."
            }
            update(LocationSimulationState(status = status, errorMessage = msg))
        }
    }

    fun pushRouteSnapshot(snapshot: RouteSnapshot, label: String = ""): LocationSimulationState {
        val res = engine.pushLocation(
            coordinate = snapshot.coordinate,
            bearingDegrees = snapshot.bearingDegrees,
            speedMetersPerSecond = snapshot.speedMetersPerSecond
        )
        return if (res.isSuccess) {
            update(
                LocationSimulationState(
                    status = if (snapshot.completed) LocationSimulationStatus.IDLE else LocationSimulationStatus.ACTIVE,
                    mode = LocationSimulationMode.ROUTE,
                    activeCoordinate = snapshot.coordinate,
                    activeLabel = label,
                    routeProgress = snapshot.progress,
                    speedMetersPerSecond = snapshot.speedMetersPerSecond,
                    bearingDegrees = snapshot.bearingDegrees,
                    remainingSeconds = snapshot.remainingSeconds,
                    errorMessage = null
                )
            )
        } else {
            val err = res.exceptionOrNull()
            val status = if (err is SecurityException) {
                LocationSimulationStatus.PERMISSION_REQUIRED
            } else {
                LocationSimulationStatus.ERROR
            }
            val msg = if (err is SecurityException) {
                "Enable Developer Options → Select mock location app → OmniShizuku."
            } else {
                err?.message ?: "Failed to publish route location."
            }
            update(LocationSimulationState(status = status, mode = LocationSimulationMode.ROUTE, errorMessage = msg))
        }
    }

    fun pause() {
        if (_state.value.status == LocationSimulationStatus.ACTIVE) {
            update(_state.value.copy(status = LocationSimulationStatus.PAUSED))
        }
    }

    fun stop() {
        engine.stopAndCleanup()
        update(LocationSimulationState(status = LocationSimulationStatus.IDLE))
    }

    private fun update(next: LocationSimulationState): LocationSimulationState {
        _state.value = next
        LocationSimulationStateStore.update(next)
        return next
    }
}
