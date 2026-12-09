package com.gpsspoofer.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpsspoofer.app.data.Place
import com.gpsspoofer.app.movement.Geo

@Suppress("DEPRECATION")
@Composable
fun PlacesScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val state by vm.spoof.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }

    fun go(place: Place) {
        vm.teleport(place.position, place.name)
        onBack()
    }

    Surface(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
                    Text("Places", style = MaterialTheme.typography.headlineSmall)
                }
                Text("Save the current spot", style = MaterialTheme.typography.titleSmall)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true,
                        placeholder = { Text(MainViewModel.formatLatLng(state.position)) },
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = { vm.saveFavorite(name); name = "" }) { Text("Save") }
                }
                Text("Favorites", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                if (favorites.isEmpty()) Text("No favorites yet.", style = MaterialTheme.typography.bodySmall)
            }
            items(favorites, key = { "f${it.time}${it.name}" }) { place ->
                PlaceRow(place, state.position, onClick = { go(place) }, onDelete = { vm.removeFavorite(place) })
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (history.isNotEmpty()) TextButton(onClick = vm::clearHistory) { Text("Clear") }
                }
                if (history.isEmpty()) Text("Places you teleport to show up here.", style = MaterialTheme.typography.bodySmall)
            }
            items(history, key = { "h${it.time}${it.position}" }) { place ->
                PlaceRow(place, state.position, onClick = { go(place) }, onDelete = null)
            }
        }
    }
}

@Composable
private fun PlaceRow(
    place: Place,
    here: com.gpsspoofer.app.movement.LatLng,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val km = Geo.distance(here, place.position) / 1000.0
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            Text(
                String.format(java.util.Locale.US, "%.1f km away", km),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete") }
    }
    HorizontalDivider()
}
