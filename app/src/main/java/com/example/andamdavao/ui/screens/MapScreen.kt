package com.example.andamdavao.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andamdavao.R
import com.example.andamdavao.data.model.EvacuationCenter
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.ui.components.DataStatusBanner
import com.example.andamdavao.ui.components.OsmMapView
import com.example.andamdavao.utils.CenterLogic
import com.example.andamdavao.ui.components.EvacuationStatusBadge
import com.example.andamdavao.ui.theme.*
import com.example.andamdavao.utils.LocationUtils

data class EmergencyFacility(
    val name: String,
    val type: String,
    val latitude: Double,
    val longitude: Double
)

@Composable
fun MapScreen(viewModel: AppViewModel = viewModel()) {
    val context = LocalContext.current

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var recenterRequest by remember { mutableStateOf(0) }
    val centersState by viewModel.centers.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    var selectedCenterId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCenter: EvacuationCenter? =
        selectedCenterId?.let { id -> centersState.items.firstOrNull { it.id == id } }
    var isLegendExpanded by remember { mutableStateOf(false) }
    var showBarangaySelector by remember { mutableStateOf(false) }
    val allBarangay = stringResource(R.string.filter_all)
    var selectedBarangay by rememberSaveable { mutableStateOf(allBarangay) }

    var showEmergencyFacilities by remember { mutableStateOf(true) }

    var hasLocationPermission by remember { mutableStateOf(LocationUtils.hasLocationPermission(context)) }

    // Permission can be granted from system settings, so re-check whenever the screen resumes.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocationPermission = LocationUtils.hasLocationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasLocationPermission = (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
                (permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) viewModel.refreshLocation()
    }

    val emergencyFacilities = listOf(
        EmergencyFacility(
            stringResource(R.string.map_facility_spmc_hospital),
            stringResource(R.string.map_facility_hospital),
            7.0988,
            125.6267
        ),
        EmergencyFacility(
            stringResource(R.string.map_facility_bfp_station),
            stringResource(R.string.map_facility_fire_station),
            7.0682,
            125.6095
        ),
        EmergencyFacility(
            stringResource(R.string.map_facility_pnp_station),
            stringResource(R.string.map_facility_police_station),
            7.0631,
            125.6028
        )
    )

    val davaoFilteredCenters = remember(centersState.items, searchQuery, selectedBarangay) {
        CenterLogic.filter(centersState.items, searchQuery)
    }

    val barangayOptions = remember(allBarangay) { listOf(allBarangay) + LocationUtils.davaoBarangays }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        OsmMapView(
            modifier = Modifier.fillMaxSize(),
            centers = davaoFilteredCenters,
            facilities = emergencyFacilities,
            showFacilities = showEmergencyFacilities,
            userLocation = if (hasLocationPermission) userLocation else null,
            recenterRequest = recenterRequest,
            onCenterClick = { selectedCenterId = it }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.map_search_placeholder),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.action_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = RoyalBlue,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = RoyalBlue,
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = CircleShape,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(onClick = { showBarangaySelector = !showBarangaySelector }) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = stringResource(R.string.map_barangay_filter),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (showBarangaySelector) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.map_barangay_selection_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(barangayOptions, key = { it }) { bgy ->
                                FilterChip(
                                    selected = selectedBarangay == bgy,
                                    onClick = {
                                        selectedBarangay = bgy
                                        searchQuery = if (bgy == allBarangay) "" else bgy
                                        showBarangaySelector = false
                                    },
                                    label = {
                                        Text(
                                            bgy,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        DataStatusBanner(
            state = centersState,
            onRetry = { viewModel.refresh() },
            emptyText = stringResource(R.string.map_empty_verified_centers),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 80.dp, start = 16.dp, end = 16.dp)
        )

        if (isLegendExpanded) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp)
                    .width(220.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.map_legend_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { isLegendExpanded = false },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.map_legend_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    MapLegendItem(color = StatusColors.Open, label = stringResource(R.string.map_legend_open))
                    MapLegendItem(color = StatusColors.Full, label = stringResource(R.string.map_legend_full))
                    MapLegendItem(color = StatusColors.Closed, label = stringResource(R.string.map_legend_closed))
                    MapLegendItem(color = StatusColors.Unknown, label = stringResource(R.string.map_legend_unknown))
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isLegendExpanded) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = CircleShape,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(onClick = { isLegendExpanded = true }) {
                        Icon(
                            imageVector = Icons.Default.LegendToggle,
                            contentDescription = stringResource(R.string.map_legend),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                shadowElevation = 4.dp,
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(onClick = {
                    if (!hasLocationPermission) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        viewModel.refreshLocation()
                        recenterRequest++
                    }
                }) {
                    Icon(
                        imageVector = if (hasLocationPermission) Icons.Default.MyLocation else Icons.Default.LocationOff,
                        contentDescription = stringResource(R.string.map_my_location),
                        tint = if (hasLocationPermission) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        selectedCenter?.let { center ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = center.centerName,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    R.string.map_center_location,
                                    center.barangay,
                                    center.distanceKm?.let {
                                        stringResource(R.string.center_distance_away, it)
                                    } ?: stringResource(R.string.center_distance_unknown)
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.toggleFavorite(center.id) }) {
                                Icon(
                                    imageVector = if (center.id in favorites) {
                                        Icons.Default.Favorite
                                    } else {
                                        Icons.Default.FavoriteBorder
                                    },
                                    contentDescription = if (center.id in favorites) {
                                        stringResource(R.string.action_remove_from_favorites)
                                    } else {
                                        stringResource(R.string.action_add_to_favorites)
                                    },
                                    tint = if (center.id in favorites) CrimsonRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            EvacuationStatusBadge(statusText = center.status)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.center_verified_at_by, center.verifiedAt, center.verifiedBy),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            LocationUtils.openExactLocationInMap(
                                context = context,
                                latitude = center.latitude,
                                longitude = center.longitude,
                                label = center.centerName
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Navigation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_get_directions),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MapLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
    }
}
