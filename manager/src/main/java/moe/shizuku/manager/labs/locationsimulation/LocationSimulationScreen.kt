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
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import moe.shizuku.manager.labs.common.LabsShellHelper
import moe.shizuku.manager.ui.compose.SlidingPillTabBar
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Native Material 3 Location Simulation Lab screen matching OmniShizuku's design system.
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
                    text = if (isActive) "Active" else "Idle",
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

        // Setup requirements card with direct Developer Options redirect & permission grant button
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { openDeveloperOptions(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Developer Options", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Grant via Shizuku", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    mockGrantStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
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

        SlidingPillTabBar(
            tabs = listOf("Fixed", "Route", "Saved"),
            selectedIndex = selectedTab,
            onTabSelected = { selectedTab = it },
            modifier = Modifier.fillMaxWidth()
        )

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

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { performPlaceSearch() })
                            )
                            Button(
                                onClick = { performPlaceSearch() },
                                enabled = searchQuery.isNotBlank() && !searchingPlace,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (searchingPlace) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Go")
                                }
                            }
                        }
                        searchError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        searchResults.forEach { place ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        latText = String.format(Locale.US, "%.6f", place.latitude)
                                        lonText = String.format(Locale.US, "%.6f", place.longitude)
                                        labelText = place.shortName
                                        searchResults = emptyList()
                                        validationError = null
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        place.shortName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        place.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Route simulation engine ready",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Progress: ${(state.routeProgress * 100).toInt()}% • Bearing: ${state.bearingDegrees.toInt()}° • ETA: ${state.remainingSeconds}s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                            Column(modifier = Modifier.padding(14.dp)) {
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
            setBackgroundColor(android.graphics.Color.parseColor("#E8ECEF"))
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

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Tap map to pick coordinates (OpenStreetMap)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            AndroidView(
                factory = { webView },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(12.dp))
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
            html, body, #map { height: 100vh; min-height: 260px; width: 100%; margin: 0; padding: 0; background: #e8ecef; }
          </style>
        </head>
        <body>
          <div id="map"></div>
          <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
          <script>
            function initOmniMap() {
              if (typeof L === 'undefined') {
                document.getElementById('map').innerHTML = '<div style="padding:16px;font-family:sans-serif;color:#444;">Map library could not load. Check internet connection.</div>';
                return;
              }
              var map = L.map('map', { zoomControl: true }).setView([$latStr, $lonStr], ${if (showMarker) 13 else 11});
              var osm = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
                maxZoom: 19,
                attribution: '&copy; OpenStreetMap'
              });
              var carto = L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png', {
                maxZoom: 19,
                subdomains: 'abcd',
                attribution: '&copy; OpenStreetMap &copy; CARTO'
              });
              var switchedToOsm = false;
              carto.on('tileerror', function() {
                if (!switchedToOsm) {
                  switchedToOsm = true;
                  map.removeLayer(carto);
                  osm.addTo(map);
                }
              });
              carto.addTo(map);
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
