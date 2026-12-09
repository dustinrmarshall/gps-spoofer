package com.gpsspoofer.app.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.setup.SetupChecks
import com.gpsspoofer.app.setup.SetupStep
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale

@Composable
fun MapScreen(vm: MainViewModel, onOpenSetup: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val state by vm.spoof.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(17.0)
        }
    }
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
                override fun singleTapConfirmedHelper(p: GeoPoint?) = false
                override fun longPressHelper(p: GeoPoint?): Boolean {
                    p ?: return false
                    vm.teleport(LatLng(p.latitude, p.longitude))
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

    // Center on the spoofed position once when the screen opens.
    LaunchedEffect(Unit) {
        mapView.controller.setCenter(GeoPoint(state.position.lat, state.position.lng))
    }
    // Follow the marker while it moves with the joystick.
    LaunchedEffect(state.position) {
        val p = GeoPoint(state.position.lat, state.position.lng)
        marker.position = p
        if (state.speedMps > 0f) mapView.controller.setCenter(p)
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
                            IconButton(onClick = onOpenSetup) {
                                Icon(Icons.Filled.Settings, contentDescription = "Setup")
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
                                        vm.teleport(r.position)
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
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                    Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 3.dp, shadowElevation = 3.dp) {
                Text(
                    String.format(Locale.US, "%.6f, %.6f", state.position.lat, state.position.lng) +
                        if (state.speedMps > 0f) String.format(Locale.US, "  ·  %.1f m/s", state.speedMps) else "",
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null, Modifier.size(18.dp)) },
                )
            }
            ExtendedFloatingActionButton(
                onClick = vm::toggleSpoofing,
                icon = { Icon(if (state.running) Icons.Filled.Close else Icons.Filled.PlayArrow, null) },
                text = { Text(if (state.running) "Stop spoofing" else "Start spoofing") },
                containerColor = if (state.running) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer,
            )
            Text("Long-press the map to teleport.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
