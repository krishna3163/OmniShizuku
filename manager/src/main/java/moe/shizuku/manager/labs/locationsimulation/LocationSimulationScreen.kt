// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.locationsimulation

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.provider.Settings
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.LabsShellHelper
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Android Toolbox dark-charcoal Location Simulation Lab screen.
 * Checks runtime location permission, provides a direct Developer Options shortcut to pick
 * OmniShizuku as the mock location app, and keeps mock status transparent.
 */
@Composable
fun LocationSimulationScreen(
    state: LocationSimulationState,
    savedLocations: List<SavedLocation>,
    onStartFixed: (SimulatedCoordinate, String) -> Unit,
    onStop: () -> Unit,
    onSaveLocation: (SavedLocation) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var latText by remember { mutableStateOf(state.activeCoordinate?.latitude?.toString().orEmpty()) }
    var lonText by remember { mutableStateOf(state.activeCoordinate?.longitude?.toString().orEmpty()) }
    var labelText by remember { mutableStateOf(state.activeLabel) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var hasLocationPerm by remember { mutableStateOf(LocationSimulationService.hasLocationPermission(context)) }
    var pendingStart by remember { mutableStateOf<Pair<SimulatedCoordinate, String>?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var searchingPlace by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var mockGrantStatus by remember { mutableStateOf<String?>(null) }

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
    val darkFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = ToolboxPalette.TextPrimary,
        unfocusedTextColor = ToolboxPalette.TextPrimary,
        focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
        unfocusedBorderColor = ToolboxPalette.Divider,
        focusedLabelColor = ToolboxPalette.BannerText,
        unfocusedLabelColor = ToolboxPalette.TextSecondary,
        focusedPlaceholderColor = ToolboxPalette.TextMuted,
        unfocusedPlaceholderColor = ToolboxPalette.TextMuted,
        focusedLeadingIconColor = ToolboxPalette.BannerText,
        unfocusedLeadingIconColor = ToolboxPalette.TextSecondary,
        focusedTrailingIconColor = ToolboxPalette.TextPrimary,
        unfocusedTrailingIconColor = ToolboxPalette.TextSecondary,
        cursorColor = ToolboxPalette.SwitchOrange,
        focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
        unfocusedContainerColor = ToolboxPalette.SocketHoleDark
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.LocationOn,
                        size = 44.dp,
                        containerColor = if (isActive) {
                            ToolboxPalette.PlugActiveBlueGrey
                        } else {
                            ToolboxPalette.SocketHoleDark
                        },
                        contentColor = ToolboxPalette.TextPrimary,
                        showSocketPins = true
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Location Simulation",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            text = "Transparent mock-location testing lab",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isActive) {
                        ToolboxPalette.ActivePillBg
                    } else {
                        ToolboxPalette.SocketHoleDark
                    }
                ) {
                    Text(
                        text = if (isActive) "Active" else "Idle",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isActive) {
                            ToolboxPalette.ActivePillText
                        } else {
                            ToolboxPalette.TextMuted
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Setup requirements card with direct Developer Options redirect & permission grant button
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Setup Checklist",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ToolboxPalette.TextPrimary
                )
                HorizontalDivider(color = ToolboxPalette.Divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Location Permission",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            text = if (hasLocationPerm) {
                                "Granted (required for Android 14+ foreground service)"
                            } else {
                                "Required before starting simulation"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasLocationPerm) {
                                Color(0xFF86EFAC)
                            } else {
                                ToolboxPalette.SwitchOrange
                            }
                        )
                    }
                    if (!hasLocationPerm) {
                        Button(
                            onClick = requestLocationPermission,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText
                            )
                        ) {
                            Text("Grant", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Mock Location App",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = ToolboxPalette.TextPrimary
                    )
                    Text(
                        text = "Open Developer Options → Select mock location app → choose OmniShizuku. Mock status is never concealed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { openDeveloperOptions(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText
                            )
                        ) {
                            Text(
                                "Developer Options",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val pkg = context.packageName
                                    val cmd = "appops set $pkg android:mock_location allow || cmd appops set --user 0 $pkg android:mock_location allow"
                                    val res = LabOperationEngine.runPrivilegedShell(
                                        context = context,
                                        toolId = LabToolId.LOCATION_SIMULATION,
                                        action = "Grant mock location",
                                        target = pkg,
                                        command = cmd
                                    )
                                    mockGrantStatus = when (res) {
                                        is LabOperationResult.Success -> "Mock location permission granted via Shizuku."
                                        is LabOperationResult.Failure -> {
                                            if (!LabsShellHelper.isShizukuAlive()) {
                                                "Shizuku not running — pick OmniShizuku in Developer Options."
                                            } else {
                                                res.message
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary)
                        ) {
                            Text("Grant via Shizuku", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    mockGrantStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.BannerText
                        )
                    }
                }

                state.errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = ToolboxPalette.SwitchOrange
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = ToolboxPalette.CardSurface,
            border = BorderStroke(1.dp, ToolboxPalette.Divider)
        ) {
            ToolboxSegmentedRow(
                options = listOf("Fixed", "Route", "Saved"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(6.dp)
            )
        }

        when (selectedTab) {
            0 -> {
                val parsedLat = latText.trim().toDoubleOrNull()
                val parsedLon = lonText.trim().toDoubleOrNull()
                val mapLat = state.activeCoordinate?.latitude?.takeIf { isActive }
                    ?: parsedLat?.takeIf { it in -90.0..90.0 }
                    ?: 40.7128
                val mapLon = state.activeCoordinate?.longitude?.takeIf { isActive }
                    ?: parsedLon?.takeIf { it in -180.0..180.0 }
                    ?: -74.0060
                val hasExplicitPin = (isActive && state.activeCoordinate != null) ||
                    (parsedLat != null && parsedLon != null && parsedLat in -90.0..90.0 && parsedLon in -180.0..180.0)

                fun performPlaceSearch() {
                    val q = searchQuery.trim()
                    if (q.isEmpty() || searchingPlace) return
                    searchingPlace = true
                    searchError = null
                    scope.launch {
                        val results = searchPlaces(context, q)
                        searchingPlace = false
                        searchResults = results
                        if (results.isEmpty()) {
                            searchError = "No places found for \"$q\". Check internet or try another name."
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("Search place") },
                                placeholder = { Text("City, address, landmark...") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = {
                                            searchQuery = ""
                                            searchResults = emptyList()
                                            searchError = null
                                        }) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = darkFieldColors,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { performPlaceSearch() })
                            )
                            Button(
                                onClick = { performPlaceSearch() },
                                enabled = searchQuery.isNotBlank() && !searchingPlace,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToolboxPalette.ActivePillBg,
                                    contentColor = ToolboxPalette.ActivePillText,
                                    disabledContainerColor = ToolboxPalette.SocketHoleDark,
                                    disabledContentColor = ToolboxPalette.TextMuted
                                )
                            ) {
                                if (searchingPlace) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ToolboxPalette.SwitchOrange
                                    )
                                } else {
                                    Text("Go", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        searchError?.let { err ->
                            Text(
                                err,
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.SwitchOrange
                            )
                        }
                        searchResults.forEach { place ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        latText = String.format(Locale.US, "%.6f", place.latitude)
                                        lonText = String.format(Locale.US, "%.6f", place.longitude)
                                        labelText = place.shortName
                                        searchResults = emptyList()
                                        validationError = null
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = ToolboxPalette.CardSurfaceElevated
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        place.shortName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ToolboxPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        place.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                OsmMapPickerCard(
                    latitude = mapLat,
                    longitude = mapLon,
                    showMarker = hasExplicitPin,
                    onPickCoordinate = { lat, lon ->
                        latText = String.format(Locale.US, "%.6f", lat)
                        lonText = String.format(Locale.US, "%.6f", lon)
                        validationError = null
                    }
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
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
                            colors = darkFieldColors,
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
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                colors = darkFieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = lonText,
                                onValueChange = { lonText = it; validationError = null },
                                label = { Text("Longitude") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                shape = RoundedCornerShape(12.dp),
                                colors = darkFieldColors,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        validationError?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.SwitchOrange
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
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToolboxPalette.ActivePillBg,
                                    contentColor = ToolboxPalette.ActivePillText
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("Start", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = onStop,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.SwitchOrange),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("Stop", fontWeight = FontWeight.SemiBold)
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
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Text("Save Location", fontWeight = FontWeight.Medium)
                        }
                    }
                }

                HowItWorksCard(
                    text = "Uses Android's official mock location provider API through a transparent foreground service. Apps can always see that coordinates are mocked when checking the mock flag."
                )

                ToolboxTipRow(
                    text = "Tap anywhere on the map or search a landmark to auto-fill latitude and longitude, then save favorites for quick reuse."
                )
            }
            1 -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Route simulation engine ready",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ToolboxPalette.TextPrimary
                        )
                        HorizontalDivider(color = ToolboxPalette.Divider)
                        Text(
                            text = "Progress: ${(state.routeProgress * 100).toInt()}% • Bearing: ${state.bearingDegrees.toInt()}° • ETA: ${state.remainingSeconds}s",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                }
            }
            else -> {
                if (savedLocations.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ToolboxPalette.CardSurface,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No saved locations yet. Save coordinates from the Fixed tab to reuse them here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ToolboxPalette.TextMuted,
                            modifier = Modifier.padding(16.dp)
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
                            shape = RoundedCornerShape(20.dp),
                            color = ToolboxPalette.CardSurface,
                            border = BorderStroke(1.dp, ToolboxPalette.Divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = ToolboxPalette.TextPrimary
                                )
                                Text(
                                    text = "${"%.5f".format(item.coordinate.latitude)}, ${"%.5f".format(item.coordinate.longitude)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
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

private class OsmMapBridge(
    private val webView: WebView,
    private val onPick: (Double, Double) -> Unit
) {
    @JavascriptInterface
    fun onCoordinatePicked(lat: Double, lon: Double) {
        if (!lat.isFinite() || !lon.isFinite()) return
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        webView.post { onPick(lat, lon) }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun OsmMapPickerCard(
    latitude: Double,
    longitude: Double,
    showMarker: Boolean,
    onPickCoordinate: (Double, Double) -> Unit
) {
    val context = LocalContext.current
    var pageLoaded by remember { mutableStateOf(false) }

    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.parseColor("#1C1C20"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.userAgentString = "Mozilla/5.0 (Linux; Android 13) OmniShizuku/3.0"
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            addJavascriptInterface(OsmMapBridge(this, onPickCoordinate), "OmniMapBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    pageLoaded = true
                }
            }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
            loadDataWithBaseURL(
                "https://www.openstreetmap.org/",
                buildLeafletHtml(latitude, longitude, showMarker),
                "text/html",
                "UTF-8",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, latitude, longitude, showMarker) {
        if (pageLoaded) {
            val js = String.format(
                Locale.US,
                "window.setOmniLocation && window.setOmniLocation(%.6f, %.6f, %s);",
                latitude,
                longitude,
                if (showMarker) "true" else "false"
            )
            webView.evaluateJavascript(js, null)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                webView.removeJavascriptInterface("OmniMapBridge")
                webView.destroy()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ToolboxPalette.CardSurface,
        border = BorderStroke(1.dp, ToolboxPalette.Divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Tap map to pick coordinates (OpenStreetMap)",
                style = MaterialTheme.typography.labelMedium,
                color = ToolboxPalette.TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            AndroidView(
                factory = { webView },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
    }
}

private data class PlaceSearchResult(
    val shortName: String,
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

private suspend fun searchPlaces(context: Context, query: String): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
    val nominatim = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://nominatim.openstreetmap.org/search?format=json&limit=5&q=$encoded")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("User-Agent", "OmniShizuku/3.0 (Android)")
            setRequestProperty("Accept", "application/json")
        }
        if (conn.responseCode in 200..299) {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val lat = obj.optString("lat").toDoubleOrNull() ?: return@mapNotNull null
                val lon = obj.optString("lon").toDoubleOrNull() ?: return@mapNotNull null
                val display = obj.optString("display_name", query)
                val short = display.substringBefore(',').trim().ifEmpty { query }
                PlaceSearchResult(short, display, lat, lon)
            }
        } else {
            emptyList()
        }
    }.getOrDefault(emptyList())
    if (nominatim.isNotEmpty()) return@withContext nominatim

    runCatching {
        @Suppress("DEPRECATION")
        val list = Geocoder(context, Locale.getDefault()).getFromLocationName(query, 5).orEmpty()
        list.map { addr ->
            val line = (0..addr.maxAddressLineIndex).mapNotNull { idx -> addr.getAddressLine(idx) }.joinToString(", ")
            val short = addr.locality ?: addr.featureName ?: line.substringBefore(',').ifEmpty { query }
            PlaceSearchResult(short, line.ifEmpty { short }, addr.latitude, addr.longitude)
        }
    }.getOrDefault(emptyList())
}

private fun buildLeafletHtml(initialLat: Double, initialLon: Double, showMarker: Boolean): String {
    val latStr = String.format(Locale.US, "%.6f", initialLat)
    val lonStr = String.format(Locale.US, "%.6f", initialLon)
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
          <style>
            html, body, #map { height: 100vh; min-height: 260px; width: 100%; margin: 0; padding: 0; background: #1c1c20; }
          </style>
        </head>
        <body>
          <div id="map"></div>
          <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
          <script>
            function initOmniMap() {
              if (typeof L === 'undefined') {
                document.getElementById('map').innerHTML = '<div style="padding:16px;font-family:sans-serif;color:#a2a6ae;">Map library could not load. Check internet connection.</div>';
                return;
              }
              var map = L.map('map', { zoomControl: true }).setView([$latStr, $lonStr], ${if (showMarker) 13 else 11});
              var osm = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
                maxZoom: 19,
                attribution: '&copy; OpenStreetMap'
              });
              var cartoDark = L.tileLayer('https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png', {
                maxZoom: 19,
                subdomains: 'abcd',
                attribution: '&copy; OpenStreetMap &copy; CARTO'
              });
              var switchedToOsm = false;
              cartoDark.on('tileerror', function() {
                if (!switchedToOsm) {
                  switchedToOsm = true;
                  map.removeLayer(cartoDark);
                  osm.addTo(map);
                }
              });
              cartoDark.addTo(map);
              var marker = null;
              function placeMarker(lat, lon) {
                if (!marker) {
                  marker = L.marker([lat, lon]).addTo(map);
                } else {
                  marker.setLatLng([lat, lon]);
                }
              }
              if ($showMarker) { placeMarker($latStr, $lonStr); }
              map.on('click', function(e) {
                placeMarker(e.latlng.lat, e.latlng.lng);
                if (window.OmniMapBridge && window.OmniMapBridge.onCoordinatePicked) {
                  window.OmniMapBridge.onCoordinatePicked(e.latlng.lat, e.latlng.lng);
                }
              });
              window.setOmniLocation = function(lat, lon, show) {
                if (show) {
                  placeMarker(lat, lon);
                  map.setView([lat, lon], Math.max(map.getZoom(), 12), { animate: true });
                }
              };
              setTimeout(function() { map.invalidateSize(); }, 250);
            }
            if (typeof L === 'undefined') {
              var s = document.createElement('script');
              s.src = 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.js';
              s.onload = initOmniMap;
              s.onerror = initOmniMap;
              document.head.appendChild(s);
            } else {
              initOmniMap();
            }
          </script>
        </body>
        </html>
    """.trimIndent()
}
