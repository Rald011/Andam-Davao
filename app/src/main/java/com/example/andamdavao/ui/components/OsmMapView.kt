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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.example.andamdavao.BuildConfig
import com.example.andamdavao.R
import com.example.andamdavao.data.model.EvacuationCenter
import com.example.andamdavao.ui.screens.EmergencyFacility
import com.example.andamdavao.ui.theme.StatusColors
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
    val userLocationTitle = stringResource(R.string.map_user_location_title)

    // Required by OpenStreetMap's tile usage policy: identify the app, and keep the tile
    // cache in app-private storage so no storage permission is needed.
    remember {
        Configuration.getInstance().apply {
            userAgentValue = "AndamDavao/${BuildConfig.VERSION_NAME} " +
                "(andamdavao@gmail.com; +https://github.com/Rald011/Andam-Davao)"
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

    // Pins are kept between recompositions and diffed by stable id, so only what changed is touched.
    val pins = remember { MapPins() }
    val currentOnCenterClick = rememberUpdatedState(onCenterClick)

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
        modifier = modifier.clipToBounds(),
        factory = { mapView },
        update = { map ->
            if (map.overlays.none { it is CopyrightOverlay }) {
                map.overlays.add(CopyrightOverlay(map.context)) // "© OpenStreetMap contributors" is required
            }

            val centerIds = centers.mapTo(mutableSetOf()) { it.id }
            pins.centers.keys.filterNot { it in centerIds }.forEach { id ->
                pins.centers.remove(id)?.let { map.overlays.remove(it.marker) }
            }
            centers.forEach { center ->
                val pin = pins.centers[center.id]
                if (pin == null) {
                    val marker = Marker(map).apply {
                        setOnMarkerClickListener { _, _ ->
                            currentOnCenterClick.value(center.id)
                            true
                        }
                    }
                    pins.centers[center.id] = CenterPin(marker, center)
                    map.overlays.add(marker)
                    applyCenter(marker, center, map)
                } else if (pin.center != center) {
                    applyCenter(pin.marker, center, map)
                    pin.center = center
                }
            }

            val facilityNames = if (showFacilities) {
                facilities.mapTo(mutableSetOf()) { it.name }
            } else {
                emptySet<String>()
            }
            pins.facilities.keys.filterNot { it in facilityNames }.forEach { name ->
                pins.facilities.remove(name)?.let { map.overlays.remove(it) }
            }
            if (showFacilities) {
                facilities.forEach { facility ->
                    val marker = pins.facilities.getOrPut(facility.name) {
                        Marker(map).apply {
                            icon = dot(map, AndroidColor.parseColor("#1565C0"), 12)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        }.also { map.overlays.add(it) }
                    }
                    marker.position = GeoPoint(facility.latitude, facility.longitude)
                    marker.title = facility.name
                    marker.snippet = facility.type
                }
            }

            val locationPin = pins.userLocation
            userLocation?.let { (lat, lng) ->
                if (locationPin == null) {
                    val marker = Marker(map).apply {
                        position = GeoPoint(lat, lng)
                        title = userLocationTitle
                        icon = dot(map, AndroidColor.parseColor("#2196F3"), 10)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                    pins.userLocation = marker
                    map.overlays.add(marker)
                } else {
                    locationPin.position = GeoPoint(lat, lng)
                }
            }
            if (userLocation == null && locationPin != null) {
                map.overlays.remove(locationPin)
                pins.userLocation = null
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

/** A marker currently on the map for a center id, plus the center data it was drawn from. */
private class CenterPin(val marker: Marker, var center: EvacuationCenter)

/** The markers currently on the map, so a recomposition can diff them instead of rebuilding. */
private class MapPins {
    val centers = mutableMapOf<String, CenterPin>()
    val facilities = mutableMapOf<String, Marker>()
    var userLocation: Marker? = null
}

/** Updates an existing center marker in place, so the pin is not recreated. */
private fun applyCenter(marker: Marker, center: EvacuationCenter, map: MapView) {
    marker.position = GeoPoint(center.latitude, center.longitude)
    marker.title = center.centerName
    marker.snippet = map.context.getString(R.string.map_center_snippet, center.barangay, center.status)
    marker.icon = dot(map, StatusColors.forStatus(center.status).toArgb(), 16)
    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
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
