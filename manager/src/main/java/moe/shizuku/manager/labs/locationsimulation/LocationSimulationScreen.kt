// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.locationsimulation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import moe.shizuku.manager.ui.compose.SlidingPillTabBar
import java.util.Locale

/**
 * Native Material 3 Location Simulation Lab screen matching OmniShizuku's design system.
 * Checks runtime location permission (including on ON_RESUME), allows signed coordinates,
 * wires Route simulation controls, and keeps mock status transparent.
 */
@Composable
fun LocationSimulationScreen(
    state: LocationSimulationState,
    savedLocations: List<SavedLocation>,
    onStartFixed: (SimulatedCoordinate, String) -> Unit,
    onStop: () -> Unit,
    onSaveLocation: (SavedLocation) -> Unit,
    onStartRoute: (SimulatedCoordinate, SimulatedCoordinate, Float, String) -> Unit = { _, _, _, _ -> },
    onPause: () -> Unit = {},
    onDeleteLocation: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var latText by remember { mutableStateOf(state.activeCoordinate?.latitude?.toString().orEmpty()) }
    var lonText by remember { mutableStateOf(state.activeCoordinate?.longitude?.toString().orEmpty()) }
    var labelText by remember { mutableStateOf(state.activeLabel) }
    var routeStartLat by remember { mutableStateOf("") }
    var routeStartLon by remember { mutableStateOf("") }
    var routeEndLat by remember { mutableStateOf("") }
    var routeEndLon by remember { mutableStateOf("") }
    var routeSpeedMps by remember { mutableFloatStateOf(1.4f) }
    var routeTapSetsEnd by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var hasLocationPerm by remember { mutableStateOf(LocationSimulationService.hasLocationPermission(context)) }
    var pendingStart by remember { mutableStateOf<Pair<SimulatedCoordinate, String>?>(null) }

    // Refresh runtime permission whenever user returns from Android Settings.
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocationPerm = LocationSimulationService.hasLocationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPerm = granted || LocationSimulationService.hasLocationPermission(context)
        if (hasLocationPerm) {
            validationError = null
            pendingStart?.let { (coord, label) ->
                pendingStart = null
                onStartFixed(coord, label)
            }
        } else {
            pendingStart = null
            validationError = "Location permission is required by Android before starting Location Simulation."
        }
    }

    val requestLocationPermission = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    val isActive = state.status == LocationSimulationStatus.ACTIVE
    val statusText = when (state.status) {
        LocationSimulationStatus.ACTIVE -> "Active"
        LocationSimulationStatus.PAUSED -> "Paused"
        LocationSimulationStatus.PERMISSION_REQUIRED -> "Setup Needed"
        LocationSimulationStatus.PROVIDER_UNAVAILABLE -> "Unavailable"
        LocationSimulationStatus.ERROR -> "Error"
        LocationSimulationStatus.IDLE -> "Idle"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Location Simulation",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Transparent mock-location testing lab",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Setup Checklist",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Location Permission",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = if (hasLocationPerm) "Granted (required for Android 14+ foreground service)" else "Required before starting simulation",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasLocationPerm) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    if (!hasLocationPerm) {
                        FilledTonalButton(onClick = requestLocationPermission) {
                            Text("Grant")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Mock Location App",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                    Text(
                        text = "Open Developer Options → Select mock location app → choose OmniShizuku. Mock status is never concealed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { openDeveloperOptions(context) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Open Developer Options")
                    }
                }

                state.errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        val currentPin = remember(latText, lonText, state.activeCoordinate) {
            val lat = latText.trim().toDoubleOrNull()
            val lon = lonText.trim().toDoubleOrNull()
            when {
                lat != null && lon != null -> SimulatedCoordinate(lat, lon).takeIf { it.isValid }
                else -> state.activeCoordinate
            }
        }
        val routeStartCoord = remember(routeStartLat, routeStartLon) {
            val lat = routeStartLat.trim().toDoubleOrNull()
            val lon = routeStartLon.trim().toDoubleOrNull()
            if (lat != null && lon != null) SimulatedCoordinate(lat, lon).takeIf { it.isValid } else null
        }
        val routeEndCoord = remember(routeEndLat, routeEndLon) {
            val lat = routeEndLat.trim().toDoubleOrNull()
            val lon = routeEndLon.trim().toDoubleOrNull()
            if (lat != null && lon != null) SimulatedCoordinate(lat, lon).takeIf { it.isValid } else null
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OsmLocationMapView(
                    selectedCoordinate = if (selectedTab == 1) state.activeCoordinate else currentPin,
                    routeStart = routeStartCoord,
                    routeEnd = routeEndCoord,
                    isRouteMode = selectedTab == 1,
                    onMapTap = { tapped ->
                        if (selectedTab == 1) {
                            if (routeTapSetsEnd) {
                                routeEndLat = "%.6f".format(Locale.ROOT, tapped.latitude)
                                routeEndLon = "%.6f".format(Locale.ROOT, tapped.longitude)
                                routeError = null
                            } else {
                                routeStartLat = "%.6f".format(Locale.ROOT, tapped.latitude)
                                routeStartLon = "%.6f".format(Locale.ROOT, tapped.longitude)
                                routeError = null
                            }
                            routeTapSetsEnd = !routeTapSetsEnd
                        } else {
                            latText = "%.6f".format(Locale.ROOT, tapped.latitude)
                            lonText = "%.6f".format(Locale.ROOT, tapped.longitude)
                            validationError = null
                        }
                    }
                )
                Text(
                    text = if (selectedTab == 1) {
                        if (routeTapSetsEnd) "Tap map to set destination pin (OpenStreetMap)" else "Tap map to set start pin (OpenStreetMap)"
                    } else {
                        "Tap anywhere on map to pick coordinates (OpenStreetMap)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        SlidingPillTabBar(
            tabs = listOf("Fixed", "Route", "Saved"),
            selectedIndex = selectedTab,
            onTabSelected = { selectedTab = it },
            modifier = Modifier.fillMaxWidth()
        )

        when (selectedTab) {
            0 -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = labelText,
                            onValueChange = { labelText = it },
                            label = { Text("Place label (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = latText,
                                onValueChange = { latText = it; validationError = null },
                                label = { Text("Latitude") },
                                singleLine = true,
                                // KeyboardType.Text ensures minus (-) key is available on all Android keyboards.
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = lonText,
                                onValueChange = { lonText = it; validationError = null },
                                label = { Text("Longitude") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        validationError?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    val lat = latText.trim().toDoubleOrNull()
                                    val lon = lonText.trim().toDoubleOrNull()
                                    val coord = if (lat != null && lon != null) SimulatedCoordinate(lat, lon) else null
                                    if (coord == null || !coord.isValid) {
                                        validationError = "Enter valid latitude (-90..90) and longitude (-180..180)."
                                    } else if (!LocationSimulationService.hasLocationPermission(context)) {
                                        hasLocationPerm = false
                                        pendingStart = coord to labelText.trim()
                                        requestLocationPermission()
                                    } else {
                                        hasLocationPerm = true
                                        validationError = null
                                        onStartFixed(coord, labelText.trim())
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Start")
                            }
                            OutlinedButton(
                                onClick = onStop,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Stop")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val lat = latText.trim().toDoubleOrNull()
                                val lon = lonText.trim().toDoubleOrNull()
                                val coord = if (lat != null && lon != null) SimulatedCoordinate(lat, lon) else null
                                if (coord == null || !coord.isValid) {
                                    validationError = "Enter valid coordinates before saving."
                                } else {
                                    val name = labelText.trim().ifBlank { "%.4f, %.4f".format(lat, lon) }
                                    onSaveLocation(
                                        SavedLocation(
                                            id = "loc_${System.currentTimeMillis()}",
                                            name = name,
                                            coordinate = coord
                                        )
                                    )
                                    validationError = null
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Location")
                        }
                    }
                }
            }
            1 -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Start Point",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = routeStartLat,
                                onValueChange = { routeStartLat = it; routeError = null },
                                label = { Text("Start Lat") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = routeStartLon,
                                onValueChange = { routeStartLon = it; routeError = null },
                                label = { Text("Start Lon") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Destination",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = routeEndLat,
                                onValueChange = { routeEndLat = it; routeError = null },
                                label = { Text("End Lat") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = routeEndLon,
                                onValueChange = { routeEndLon = it; routeError = null },
                                label = { Text("End Lon") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                "Walk" to 1.4f,
                                "Bike" to 5.0f,
                                "Drive" to 15.0f
                            ).forEach { (title, mps) ->
                                FilterChip(
                                    selected = routeSpeedMps == mps,
                                    onClick = { routeSpeedMps = mps },
                                    label = { Text(title) }
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { state.routeProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Progress: ${(state.routeProgress * 100).toInt()}% • Bearing: ${state.bearingDegrees.toInt()}° • ETA: ${state.remainingSeconds}s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        routeError?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    val sLat = routeStartLat.trim().toDoubleOrNull()
                                    val sLon = routeStartLon.trim().toDoubleOrNull()
                                    val eLat = routeEndLat.trim().toDoubleOrNull()
                                    val eLon = routeEndLon.trim().toDoubleOrNull()
                                    val start = if (sLat != null && sLon != null) SimulatedCoordinate(sLat, sLon) else null
                                    val end = if (eLat != null && eLon != null) SimulatedCoordinate(eLat, eLon) else null
                                    if (start == null || !start.isValid || end == null || !end.isValid) {
                                        routeError = "Enter valid start and destination coordinates."
                                    } else if (!LocationSimulationService.hasLocationPermission(context)) {
                                        hasLocationPerm = false
                                        requestLocationPermission()
                                    } else {
                                        routeError = null
                                        onStartRoute(start, end, routeSpeedMps, labelText.trim().ifBlank { "Route" })
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Start")
                            }
                            FilledTonalButton(
                                onClick = onPause,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Pause")
                            }
                            OutlinedButton(
                                onClick = onStop,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Stop")
                            }
                        }
                    }
                }
            }
            else -> {
                if (savedLocations.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No saved locations yet. Save coordinates from the Fixed tab to reuse them here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    savedLocations.forEach { item ->
                        Surface(
                            onClick = {
                                latText = item.coordinate.latitude.toString()
                                lonText = item.coordinate.longitude.toString()
                                labelText = item.name
                                selectedTab = 0
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium)
                                    )
                                    Text(
                                        text = "${"%.5f".format(item.coordinate.latitude)}, ${"%.5f".format(item.coordinate.longitude)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onDeleteLocation(item.id) }) {
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun openDeveloperOptions(context: Context) {
    val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(devIntent)
    } catch (_: Exception) {
        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
