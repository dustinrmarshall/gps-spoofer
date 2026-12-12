package com.gpsspoofer.app.ui

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import com.gpsspoofer.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpsspoofer.app.data.CooldownState
import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.movement.SpeedMode
import com.gpsspoofer.app.setup.SetupChecks
import com.gpsspoofer.app.setup.SetupStep
import com.gpsspoofer.app.share.Peer
import com.gpsspoofer.app.share.SharedRoute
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

/**
 * Layout: a search bar on top with banners under it, a column of round map buttons on the
 * right, and one control card at the bottom with status, mode, speed and the main button.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    var centerOnNextMove by remember { mutableStateOf(false) }
    var showShare by rememberSaveable { mutableStateOf(false) }
    val incoming by vm.incomingRoute.collectAsStateWithLifecycle()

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
            isTilesScaledToDpi = true
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(17.0)
        }
    }
    val routeLine = remember {
        Polyline(mapView).apply {
            outlinePaint.color = AndroidColor.argb(220, 30, 136, 229)
            outlinePaint.strokeWidth = 12f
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
                    focus.clearFocus()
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

    fun centerOn(p: LatLng) = mapView.controller.animateTo(GeoPoint(p.lat, p.lng))

    LaunchedEffect(Unit) {
        mapView.controller.setCenter(GeoPoint(state.position.lat, state.position.lng))
    }
    var lastPosition by remember { mutableStateOf(state.position) }
    LaunchedEffect(state.position) {
        val p = GeoPoint(state.position.lat, state.position.lng)
        marker.position = p
        // Follow while walking; for a jump (teleport, real location) animate to the new spot.
        val jumped = com.gpsspoofer.app.movement.Geo.distance(lastPosition, state.position) > 200
        if (jumped || centerOnNextMove) {
            mapView.controller.animateTo(p, 17.0, 600L)
            centerOnNextMove = false
        } else if (state.speedMps > 0f) {
            mapView.controller.setCenter(p)
        }
        lastPosition = state.position
        mapView.invalidate()
    }
    LaunchedEffect(state.route.version) {
        routeLine.setPoints(state.route.points.map { GeoPoint(it.lat, it.lng) })
        waypointMarkers.forEach { mapView.overlays.remove(it) }
        waypointMarkers.clear()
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

        // Top: search and banners.
        Column(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = RoundedCornerShape(28.dp), shadowElevation = 6.dp, tonalElevation = 2.dp) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search places or lat, lng") },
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
                                Icon(Icons.Filled.Star, contentDescription = "Favorites and recent")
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
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            }
            if (results.isNotEmpty()) {
                Surface(shape = MaterialTheme.shapes.large, shadowElevation = 6.dp) {
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(results) { r ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        vm.teleport(r.position, r.name)
                                        vm.clearResults()
                                        query = ""
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text(r.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            state.lastError?.let {
                Banner(it, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer, vm::dismissError)
            }
            (state.status ?: busy)?.let {
                Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 3.dp, shadowElevation = 3.dp) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(it, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (settings.showCooldown) state.cooldown?.let { CooldownBanner(it, vm::clearCooldown) }
        }

        // Bottom: map buttons on the right, then the control card.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(12.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.align(Alignment.End),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The crosshair is the familiar "my location" button: real-world position.
                SmallFloatingActionButton(
                    onClick = {
                        centerOnNextMove = true
                        vm.jumpToRealLocation()
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(painterResource(R.drawable.ic_my_location), contentDescription = "Go to my real location")
                }
                MapButton(
                    if (state.overlayVisible) Icons.Filled.Close else Icons.Filled.Add,
                    if (state.overlayVisible) "Hide joystick" else "Show joystick",
                    highlighted = state.overlayVisible,
                ) {
                    if (SetupChecks.isDone(context, SetupStep.OVERLAY)) vm.toggleJoystick() else onOpenSetup()
                }
            }

            Surface(shape = RoundedCornerShape(24.dp), shadowElevation = 8.dp, tonalElevation = 2.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.clickable { centerOn(state.position) }) {
                        StatusRow(state.running, state.position, state.speedMps)
                    }

                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !routeMode,
                            onClick = { routeMode = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Teleport") }
                        SegmentedButton(
                            selected = routeMode,
                            onClick = { routeMode = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Route") }
                    }

                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SpeedMode.entries.forEachIndexed { i, mode ->
                            SegmentedButton(
                                selected = state.speedMode == mode,
                                onClick = { vm.setSpeed(mode) },
                                shape = SegmentedButtonDefaults.itemShape(i, SpeedMode.entries.size),
                                icon = {},
                            ) { Text(mode.label, maxLines = 1) }
                        }
                    }

                    AnimatedVisibility(visible = routeMode) {
                        RouteControls(
                            vm = vm,
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                            onExport = { exportLauncher.launch("route.gpx") },
                            onShare = {
                                vm.openShareSheet()
                                showShare = true
                            },
                        )
                    }

                    Text(
                        if (routeMode) "Tap the map to add route points." else "Long-press the map to teleport.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = vm::toggleSpoofing,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = if (state.running) ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ) else ButtonDefaults.buttonColors(),
                    ) {
                        Icon(if (state.running) Icons.Filled.Close else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.running) "Stop spoofing" else "Start spoofing", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showShare) {
        val peers by vm.peers.collectAsStateWithLifecycle()
        val status by vm.sendStatus.collectAsStateWithLifecycle()
        ShareRouteDialog(
            peers = peers,
            status = status,
            onSend = vm::sendRoute,
            onDismiss = {
                vm.closeShareSheet()
                showShare = false
            },
        )
    }

    incoming?.let { route ->
        IncomingRouteDialog(
            route = route,
            onAccept = {
                vm.acceptIncomingRoute()
                routeMode = true
                centerOn(route.points.first())
            },
            onDecline = vm::declineIncomingRoute,
        )
    }
}

@Composable
private fun ShareRouteDialog(peers: List<Peer>, status: SendStatus, onSend: (Peer) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Share, null) },
        title = { Text("Share route") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Phones on this Wi-Fi with GPS Spoofer open show up here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (peers.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Looking for nearby phones...", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        LazyColumn(Modifier.heightIn(max = 240.dp)) {
                            items(peers, key = { it.name }) { peer ->
                                val sending = status is SendStatus.Sending && status.to == peer.name
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = status !is SendStatus.Sending) { onSend(peer) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .size(36.dp)
                                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            peer.name.take(1).uppercase(Locale.getDefault()),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        peer.name, Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    if (sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Filled.Share, "Send", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                when (status) {
                    is SendStatus.Sent -> StatusLine(
                        Icons.Filled.CheckCircle,
                        "Sent to ${status.to}. They'll be asked to accept it.",
                        MaterialTheme.colorScheme.primary,
                    )
                    is SendStatus.Failed -> StatusLine(Icons.Filled.Warning, status.message, MaterialTheme.colorScheme.error)
                    else -> Unit
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun StatusLine(icon: ImageVector, text: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = tint)
    }
}

@Composable
private fun IncomingRouteDialog(route: SharedRoute, onAccept: () -> Unit, onDecline: () -> Unit) {
    val km = route.points.zipWithNext().sumOf { (a, b) -> com.gpsspoofer.app.movement.Geo.distance(a, b) } / 1000.0
    AlertDialog(
        // Make the choice explicit, so a stray tap outside doesn't throw the route away.
        onDismissRequest = {},
        icon = { Icon(Icons.Filled.Share, null) },
        title = { Text("Route from ${route.sender}") },
        text = {
            Text(
                String.format(
                    Locale.US, "%d points · %.2f km%s. Accepting replaces your current route.",
                    route.waypoints.size, km, if (route.snapped) " on roads" else "",
                ),
            )
        },
        confirmButton = { Button(onClick = onAccept) { Text("Accept") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Decline") } },
    )
}

@Composable
private fun MapButton(icon: ImageVector, label: String, highlighted: Boolean = false, onClick: () -> Unit) {
    SmallFloatingActionButton(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Icon(icon, contentDescription = label)
    }
}

@Composable
private fun StatusRow(running: Boolean, position: LatLng, speedMps: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(10.dp)
                .background(if (running) Color(0xFF43A047) else Color(0xFF9E9E9E), CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            if (running) "Spoofing" else "Not spoofing",
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.weight(1f))
        Text(
            String.format(Locale.US, "%.5f, %.5f", position.lat, position.lng) +
                if (speedMps > 0f) String.format(Locale.US, " · %.1f m/s", speedMps) else "",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RouteControls(vm: MainViewModel, onImport: () -> Unit, onExport: () -> Unit, onShare: () -> Unit) {
    val state by vm.spoof.collectAsStateWithLifecycle()
    val r = state.route
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (r.points.size < 2) "${r.waypoints.size} point(s). Add at least two."
            else String.format(
                Locale.US, "%d points · %.2f km%s · %.0f%% done",
                r.waypoints.size, r.lengthM / 1000.0, if (r.snapped) " on roads" else "",
                if (r.lengthM > 0) r.progress / r.lengthM * 100 else 0.0,
            ),
            style = MaterialTheme.typography.labelLarge,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(onClick = vm::toggleRoutePlaying, enabled = r.points.size >= 2) {
                Icon(if (r.playing) Icons.Filled.Close else Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (r.playing) "Pause" else "Play")
            }
            // Rewinds to the first point; enabled once the route has been started.
            OutlinedButton(onClick = vm::resetRoute, enabled = r.points.size >= 2 && (r.progress > 0.0 || r.playing)) {
                Icon(painterResource(R.drawable.ic_restart), null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reset")
            }
            OutlinedButton(onClick = vm::cycleRepeat) {
                Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(r.repeat.label)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton(onClick = onShare, enabled = r.points.size >= 2) {
                Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
            TextButton(onClick = vm::snapRouteToRoads, enabled = r.waypoints.size >= 2) { Text("Snap to roads") }
            TextButton(onClick = vm::undoWaypoint, enabled = r.waypoints.isNotEmpty()) { Text("Undo") }
            TextButton(onClick = vm::clearRoute, enabled = r.waypoints.isNotEmpty()) { Text("Clear") }
            TextButton(onClick = onImport) { Text("Import") }
            TextButton(onClick = onExport, enabled = r.points.size >= 2) { Text("Export") }
        }
    }
}

@Composable
private fun Banner(text: String, container: Color, content: Color, onDismiss: () -> Unit) {
    Surface(color = container, shape = RoundedCornerShape(16.dp), shadowElevation = 3.dp) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f).padding(vertical = 10.dp), color = content, style = MaterialTheme.typography.bodyMedium)
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Dismiss", tint = content) }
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
    Banner(
        if (remaining > 0) String.format(
            Locale.US, "Jumped %.1f km. Suggested wait %d:%02d.", cooldown.distanceKm, remaining / 60, remaining % 60,
        ) else String.format(Locale.US, "Cooldown over after a %.1f km jump.", cooldown.distanceKm),
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer,
        onDismiss,
    )
}
