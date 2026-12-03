package com.example.andamdavao.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.example.andamdavao.data.model.EvacuationCenter
import com.example.andamdavao.ui.screens.EmergencyFacility
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker

/**
 * Map built on OpenStreetMap through osmdroid. Needs no API key and no billing account.
 * Tiles are downloaded from the public OpenStreetMap servers, so this is meant for light
 * (demo / small-scale) use. For heavy traffic switch to a paid or self-hosted tile provider.
 */
@Composable
fun OsmMapView(
    modifier: Modifier = Modifier,
    centers: List<EvacuationCenter>,
    facilities: List<EmergencyFacility>,
    showFacilities: Boolean,
    userLocation: Pair<Double, Double>?,
    recenterRequest: Int = 0,
    onCenterClick: (String) -> Unit
) {
    val context = LocalContext.current

    // Required by OpenStreetMap's tile usage policy: identify the app, and keep the tile
    // cache in app-private storage so no storage permission is needed.
    remember {
        Configuration.getInstance().apply {
            userAgentValue = "AndamDavao/1.0 (+https://github.com/Rald011/Andam-Davao)"
            osmdroidBasePath = context.filesDir
            osmdroidTileCache = context.cacheDir.resolve("osmdroid")
        }
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 5.0
            controller.setZoom(12.0)
            controller.setCenter(GeoPoint(7.0722, 125.6131)) // Davao City
        }
    }

    val handledRecenter = remember { mutableIntStateOf(0) }
    LaunchedEffect(recenterRequest, userLocation) {
        val loc = userLocation ?: return@LaunchedEffect
        if (recenterRequest > handledRecenter.intValue) {
            handledRecenter.intValue = recenterRequest
            mapView.controller.setCenter(GeoPoint(loc.first, loc.second))
        }
    }

    // Fit the first set of centers once, then leave the camera to the user.
    val hasFittedCenters = remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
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
        modifier = modifier,
        factory = { mapView },
        update = { map ->
            // Rebuilt on every data change. The camera is not touched, so the user's pan/zoom stays.
            map.overlays.clear()
            map.overlays.add(CopyrightOverlay(map.context)) // "© OpenStreetMap contributors" is required

            centers.forEach { center ->
                map.overlays.add(
                    Marker(map).apply {
                        position = GeoPoint(center.latitude, center.longitude)
                        title = center.centerName
                        snippet = "${center.barangay} \u00B7 ${center.status}"
                        icon = dot(map, statusColor(center.status), 16)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setOnMarkerClickListener { _, _ ->
                            onCenterClick(center.id)
                            true
                        }
                    }
                )
            }

            if (showFacilities) {
                facilities.forEach { f ->
                    map.overlays.add(
                        Marker(map).apply {
                            position = GeoPoint(f.latitude, f.longitude)
                            title = f.name
                            snippet = f.type
                            icon = dot(map, AndroidColor.parseColor("#1565C0"), 12)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        }
                    )
                }
            }

            userLocation?.let { (lat, lng) ->
                map.overlays.add(
                    Marker(map).apply {
                        position = GeoPoint(lat, lng)
                        title = "You are here"
                        icon = dot(map, AndroidColor.parseColor("#2196F3"), 10)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                )
            }

            if (!hasFittedCenters.value && centers.isNotEmpty()) {
                hasFittedCenters.value = true
                val points = centers.map { GeoPoint(it.latitude, it.longitude) }
                map.post {
                    if (points.size == 1) {
                        map.controller.setZoom(15.0)
                        map.controller.setCenter(points.first())
                    } else {
                        val padding = (48 * map.resources.displayMetrics.density).toInt()
                        map.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, padding)
                    }
                }
            }
            map.invalidate()
        }
    )
}

private fun statusColor(status: String): Int = when (status.lowercase()) {
    "open" -> AndroidColor.parseColor("#2E7D32")
    "full" -> AndroidColor.parseColor("#EF6C00")
    "closed" -> AndroidColor.parseColor("#C62828")
    else -> AndroidColor.parseColor("#6A1B9A")
}

/** A filled circle with a white ring, drawn in code so no image assets are needed. */
private fun dot(view: View, color: Int, dp: Int): GradientDrawable {
    val density = view.resources.displayMetrics.density
    val size = (dp * 2 * density).toInt()
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke((2 * density).toInt(), AndroidColor.WHITE)
        setSize(size, size)
    }
}
