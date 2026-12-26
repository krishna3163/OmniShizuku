// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.locationsimulation

import android.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/**
 * Free OpenStreetMap (osmdroid) interactive map picker for Location Simulation.
 * Requires no API key or billing account. Supports tap-to-pick coordinates,
 * live active marker, and route start/end polyline preview.
 */
@Composable
fun OsmLocationMapView(
    selectedCoordinate: SimulatedCoordinate?,
    routeStart: SimulatedCoordinate?,
    routeEnd: SimulatedCoordinate?,
    isRouteMode: Boolean,
    onMapTap: (SimulatedCoordinate) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember {
        Configuration.getInstance().userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(14.0)
            val defaultPoint = selectedCoordinate?.let { GeoPoint(it.latitude, it.longitude) }
                ?: GeoPoint(28.6139, 77.2090) // New Delhi default center
            controller.setCenter(defaultPoint)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(16.dp)),
        update = { view ->
            view.overlays.clear()

            val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    onMapTap(SimulatedCoordinate(p.latitude, p.longitude))
                    return true
                }

                override fun longPressHelper(p: GeoPoint): Boolean = false
            })
            view.overlays.add(eventsOverlay)

            if (isRouteMode) {
                val startPt = routeStart?.takeIf { it.isValid }?.let { GeoPoint(it.latitude, it.longitude) }
                val endPt = routeEnd?.takeIf { it.isValid }?.let { GeoPoint(it.latitude, it.longitude) }
                if (startPt != null && endPt != null) {
                    val line = Polyline().apply {
                        outlinePaint.color = Color.parseColor("#1E88E5")
                        outlinePaint.strokeWidth = 7f
                        setPoints(listOf(startPt, endPt))
                    }
                    view.overlays.add(line)
                }
                if (startPt != null) {
                    view.overlays.add(Marker(view).apply {
                        position = startPt
                        title = "Start"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    })
                }
                if (endPt != null) {
                    view.overlays.add(Marker(view).apply {
                        position = endPt
                        title = "Destination"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    })
                }
            }

            selectedCoordinate?.takeIf { it.isValid }?.let { coord ->
                val activePt = GeoPoint(coord.latitude, coord.longitude)
                view.overlays.add(Marker(view).apply {
                    position = activePt
                    title = "Simulated Location"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
                view.controller.animateTo(activePt)
            }

            view.invalidate()
        }
    )
}
