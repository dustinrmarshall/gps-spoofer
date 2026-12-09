package com.gpsspoofer.app.ui

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpsspoofer.app.data.CooldownState
import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.setup.SetupChecks
import com.gpsspoofer.app.setup.SetupStep
import kotlinx.coroutines.delay
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.Locale

@Composable
fun MapScreen(
    vm: MainViewModel,
    onOpenSetup: () -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val state by vm.spoof.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var routeMode by rememberSaveable { mutableStateOf(false) }
    val routeModeNow by rememberUpdatedState(routeMode)

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importTrack)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri -> uri?.let(vm::exportTrack) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(17.0)
        }
    }
    val routeLine = remember {
        Polyline(mapView).apply {
            outlinePaint.color = AndroidColor.argb(220, 30, 136, 229)
            outlinePaint.strokeWidth = 10f
            mapView.overlays.add(this)
        }
    }
    val waypointMarkers = remember { mutableListOf<Marker>() }
    val marker = remember {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "Spoofed location"
            mapView.overlays.add(this)
        }
    }

    DisposableEffect(mapView) {
        mapView.overlays.add(
            0,
            MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                    if (p == null || !routeModeNow) return false
                    vm.addWaypoint(LatLng(p.latitude, p.longitude))
                    return true
                }

                override fun longPressHelper(p: GeoPoint?): Boolean {
                    p ?: return false
                    if (routeModeNow) vm.addWaypoint(LatLng(p.latitude, p.longitude))
                    else vm.teleport(LatLng(p.latitude, p.longitude))
                    return true
                }
            }),
        )
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    LaunchedEffect(Unit) {
        mapView.controller.setCenter(GeoPoint(state.position.lat, state.position.lng))
    }
    LaunchedEffect(state.position) {
        val p = GeoPoint(state.position.lat, state.position.lng)
        marker.position = p
        if (state.speedMps > 0f) mapView.controller.setCenter(p)
        mapView.invalidate()
    }
    LaunchedEffect(state.route.version) {
        routeLine.setPoints(state.route.points.map { GeoPoint(it.lat, it.lng) })
        waypointMarkers.forEach { mapView.overlays.remove(it) }
        waypointMarkers.clear()
        // Mark the waypoints the user placed, but not every point of a long imported track.
        if (state.route.waypoints.size <= 50) {
            state.route.waypoints.forEachIndexed { i, w ->
                waypointMarkers += Marker(mapView).apply {
                    position = GeoPoint(w.lat, w.lng)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setTextIcon("${i + 1}")
                    mapView.overlays.add(this)
                }
            }
        }
        mapView.invalidate()
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        Column(
            Modifier
                .safeDrawingPadding()
                .padding(12.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge, shadowElevation = 6.dp) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search a place or type lat, lng") },
                    singleLine = true,
                    leadingIcon = {
                        if (searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        Row {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = ""; vm.clearResults() }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear")
                                }
                            }
                            IconButton(onClick = onOpenPlaces) {
                                Icon(Icons.Filled.Star, contentDescription = "Favorites and history")
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Filled.Settings, contentDescription = "Settings")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        vm.search(query)
                        focus.clearFocus()
                    }),
                    shape = MaterialTheme.shapes.extraLarge,
                )
            }
            if (results.isNotEmpty()) {
                Surface(shape = MaterialTheme.shapes.large, shadowElevation = 6.dp) {
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(results) { r ->
                            Text(
                                r.name,
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        vm.teleport(r.position, r.name)
                                        mapView.controller.animateTo(GeoPoint(r.position.lat, r.position.lng))
                                        vm.clearResults()
                                    }
                                    .padding(14.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
            state.lastError?.let {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.clickable { vm.dismissError() },
                ) {
                    Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            if (settings.showCooldown) state.cooldown?.let { CooldownBanner(it, vm::clearCooldown) }
            busy?.let {
                Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 3.dp) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(it, Modifier.padding(start = 8.dp))
                    }
                }
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(12.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 3.dp, shadowElevation = 3.dp) {
                Text(
                    String.format(Locale.US, "%.6f, %.6f", state.position.lat, state.position.lng) +
                        if (state.speedMps > 0f) String.format(Locale.US, "  ·  %.1f m/s", state.speedMps) else "",
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (routeMode) {
                RoutePanel(
                    vm = vm,
                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                    onExport = { exportLauncher.launch("route.gpx") },
                )
            }

            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = routeMode,
                    onClick = { routeMode = !routeMode },
                    label = { Text("Route") },
                    leadingIcon = { Icon(Icons.Filled.Menu, null, Modifier.size(18.dp)) },
                )
                AssistChip(onClick = vm::cycleSpeed, label = { Text(state.speedMode.label) })
                AssistChip(
                    onClick = {
                        if (SetupChecks.isDone(context, SetupStep.OVERLAY)) vm.toggleJoystick() else onOpenSetup()
                    },
                    label = { Text(if (state.overlayVisible) "Hide joystick" else "Joystick") },
                )
                AssistChip(
                    onClick = { mapView.controller.animateTo(GeoPoint(state.position.lat, state.position.lng)) },
                    label = { Text("Center") },
                    leadingIcon = { Icon(Icons.Filled.LocationOn, null, Modifier.size(18.dp)) },
                )
            }
            ExtendedFloatingActionButton(
                onClick = vm::toggleSpoofing,
                icon = { Icon(if (state.running) Icons.Filled.Close else Icons.Filled.PlayArrow, null) },
                text = { Text(if (state.running) "Stop spoofing" else "Start spoofing") },
                containerColor = if (state.running) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer,
            )
            Text(
                if (routeMode) "Tap the map to add route points." else "Long-press the map to teleport.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun RoutePanel(vm: MainViewModel, onImport: () -> Unit, onExport: () -> Unit) {
    val state by vm.spoof.collectAsStateWithLifecycle()
    val r = state.route
    Surface(shape = MaterialTheme.shapes.large, tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (r.points.size < 2) "${r.waypoints.size} point(s). Add at least two."
                else String.format(
                    Locale.US, "%d points · %.2f km%s · %.0f%% done",
                    r.waypoints.size, r.lengthM / 1000.0, if (r.snapped) " on roads" else "",
                    if (r.lengthM > 0) r.progress / r.lengthM * 100 else 0.0,
                ),
                style = MaterialTheme.typography.labelLarge,
            )
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = vm::toggleRoutePlaying, enabled = r.points.size >= 2) {
                    Text(if (r.playing) "Pause" else "Play")
                }
                TextButton(onClick = vm::cycleRepeat) { Text(r.repeat.label) }
                TextButton(onClick = vm::snapRouteToRoads, enabled = r.waypoints.size >= 2) { Text("Snap to roads") }
                TextButton(onClick = vm::undoWaypoint, enabled = r.waypoints.isNotEmpty()) { Text("Undo") }
                TextButton(onClick = vm::clearRoute, enabled = r.waypoints.isNotEmpty()) { Text("Clear") }
                TextButton(onClick = onImport) { Text("Import") }
                TextButton(onClick = onExport, enabled = r.points.size >= 2) { Text("Export") }
            }
        }
    }
}

@Composable
private fun CooldownBanner(cooldown: CooldownState, onDismiss: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(cooldown) {
        while (now < cooldown.untilMillis) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val remaining = ((cooldown.untilMillis - now) / 1000).coerceAtLeast(0)
    Surface(
        color = if (remaining > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.clickable(onClick = onDismiss),
    ) {
        Text(
            if (remaining > 0) String.format(
                Locale.US, "Jumped %.1f km. Suggested wait %d:%02d before acting. Tap to dismiss.",
                cooldown.distanceKm, remaining / 60, remaining % 60,
            ) else String.format(Locale.US, "Cooldown over after %.1f km jump. Tap to dismiss.", cooldown.distanceKm),
            Modifier.padding(12.dp),
        )
    }
}
