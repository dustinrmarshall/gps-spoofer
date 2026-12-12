package com.gpsspoofer.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.gpsspoofer.app.data.AppSettings
import com.gpsspoofer.app.data.Place
import com.gpsspoofer.app.data.PlacesStore
import com.gpsspoofer.app.data.SettingsStore
import com.gpsspoofer.app.data.SpoofRepository
import com.gpsspoofer.app.data.SpoofState
import com.gpsspoofer.app.location.RealLocation
import com.gpsspoofer.app.route.RoadRouter
import com.gpsspoofer.app.route.TrackFiles
import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.service.SpoofService
import com.gpsspoofer.app.share.LanShare
import com.gpsspoofer.app.share.Peer
import com.gpsspoofer.app.share.SharedRoute
import com.gpsspoofer.app.setup.SetupChecks
import com.gpsspoofer.app.setup.SetupStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SearchResult(val name: String, val position: LatLng)

/** Where sending a route to another phone stands. */
sealed interface SendStatus {
    data object Idle : SendStatus
    data class Sending(val to: String) : SendStatus
    data class Sent(val to: String) : SendStatus
    data class Failed(val message: String) : SendStatus
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val spoof: StateFlow<SpoofState> = SpoofRepository.state
    val settings: StateFlow<AppSettings> = SettingsStore.settings
    val favorites: StateFlow<List<Place>> = PlacesStore.favorites
    val history: StateFlow<List<Place>> = PlacesStore.history

    private val _busy = MutableStateFlow<String?>(null)
    /** A short description of a background job in progress, such as road snapping. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _missingSteps = MutableStateFlow<List<SetupStep>>(emptyList())
    val missingSteps: StateFlow<List<SetupStep>> = _missingSteps.asStateFlow()

    private val _results = MutableStateFlow<List<SearchResult>>(emptyList())
    val results: StateFlow<List<SearchResult>> = _results.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val lan = LanShare(app, viewModelScope)
    /** Phones on this network with the app open, while the share sheet is showing. */
    val peers: StateFlow<List<Peer>> = lan.peers
    /** A route another phone sent, waiting for Accept or Decline. */
    val incomingRoute: StateFlow<SharedRoute?> = lan.incoming

    private val _sendStatus = MutableStateFlow<SendStatus>(SendStatus.Idle)
    val sendStatus: StateFlow<SendStatus> = _sendStatus.asStateFlow()

    init {
        SpoofRepository.load(app)
        SettingsStore.load(app)
        PlacesStore.load(app)
        refreshSetup()
    }

    fun refreshSetup() {
        _missingSteps.value = SetupChecks.missing(getApplication())
    }

    fun teleport(to: LatLng, name: String? = null) {
        SpoofRepository.teleport(to)
        SpoofRepository.save(getApplication())
        PlacesStore.recordVisit(getApplication(), Place(name ?: formatLatLng(to), to))
    }

    // Settings

    fun updateSettings(transform: (AppSettings) -> AppSettings) = SettingsStore.update(getApplication(), transform)

    fun clearCooldown() = SpoofRepository.clearCooldown()

    fun dismissError() = SpoofRepository.setError(null)

    // Places

    fun saveFavorite(name: String) {
        val pos = spoof.value.position
        PlacesStore.addFavorite(getApplication(), Place(name.ifBlank { formatLatLng(pos) }, pos))
    }

    fun removeFavorite(place: Place) = PlacesStore.removeFavorite(getApplication(), place)

    fun clearHistory() = PlacesStore.clearHistory(getApplication())

    // Routes

    fun addWaypoint(p: LatLng) = SpoofRepository.addWaypoint(p)

    fun undoWaypoint() = SpoofRepository.undoWaypoint()

    fun clearRoute() = SpoofRepository.clearRoute()

    fun cycleRepeat() = SpoofRepository.cycleRepeat()

    fun resetRoute() = SpoofRepository.resetRoute()

    // Sharing routes over the local network

    /** Listen for routes from other phones. Called while the app is in the foreground. */
    fun setShareReceiving(on: Boolean) = if (on) lan.startReceiving() else lan.stopReceiving()

    fun openShareSheet() {
        _sendStatus.value = SendStatus.Idle
        lan.startDiscovery()
    }

    fun closeShareSheet() {
        lan.stopDiscovery()
        _sendStatus.value = SendStatus.Idle
    }

    fun sendRoute(peer: Peer) {
        val r = spoof.value.route
        if (r.points.size < 2 || _sendStatus.value is SendStatus.Sending) return
        val payload = SharedRoute(lan.deviceName, r.waypoints, r.points, r.snapped, r.repeat)
        viewModelScope.launch {
            _sendStatus.value = SendStatus.Sending(peer.name)
            _sendStatus.value = runCatching { lan.send(peer, payload) }.fold(
                onSuccess = { SendStatus.Sent(peer.name) },
                onFailure = { SendStatus.Failed(it.message ?: "Couldn't send the route") },
            )
        }
    }

    fun acceptIncomingRoute() {
        val r = lan.incoming.value ?: return
        SpoofRepository.setSharedRoute(r.waypoints, r.points, r.snapped, r.repeat)
        lan.dismissIncoming()
    }

    fun declineIncomingRoute() = lan.dismissIncoming()

    override fun onCleared() {
        lan.stopDiscovery()
        lan.stopReceiving()
    }

    fun toggleRoutePlaying() {
        val s = spoof.value
        if (s.route.playing) {
            SpoofRepository.setRoutePlaying(false)
            return
        }
        if (s.route.points.size < 2) return
        // Start from the route's first point unless we're resuming part-way through.
        if (s.route.progress <= 0.0 || s.route.progress >= s.route.lengthM - 0.5) {
            SpoofRepository.teleport(s.route.points.first())
        }
        SpoofRepository.setRoutePlaying(true)
        if (!s.running) SpoofService.start(getApplication())
    }

    fun snapRouteToRoads() {
        val s = spoof.value
        if (s.route.waypoints.size < 2) {
            SpoofRepository.setError("Add at least two points to snap a route.")
            return
        }
        viewModelScope.launch {
            _busy.value = "Snapping to roads..."
            runCatching { withContext(Dispatchers.IO) { RoadRouter.route(s.route.waypoints, s.speedMode) } }
                .onSuccess { SpoofRepository.setRoutePoints(it, snapped = true) }
                .onFailure { SpoofRepository.setError("Road snapping failed: ${it.message}") }
            _busy.value = null
        }
    }

    fun importTrack(uri: Uri) {
        viewModelScope.launch {
            _busy.value = "Importing..."
            runCatching {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { TrackFiles.parse(it) }
                }
            }.onSuccess {
                if (it.size < 2) SpoofRepository.setError("No track points found in that file.")
                else SpoofRepository.setRoutePoints(simplify(it), snapped = false, asWaypoints = true)
            }.onFailure { SpoofRepository.setError("Import failed: ${it.message}") }
            _busy.value = null
        }
    }

    fun exportTrack(uri: Uri) {
        val points = spoof.value.route.points
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)!!.use {
                        it.write(TrackFiles.toGpx(points).toByteArray())
                    }
                }
            }.onFailure { SpoofRepository.setError("Export failed: ${it.message}") }
        }
    }

    /** Big tracks make the waypoint list unusable; keep at most ~2000 points. */
    private fun simplify(points: List<LatLng>): List<LatLng> {
        if (points.size <= 2000) return points
        val stride = points.size / 2000 + 1
        return points.filterIndexed { i, _ -> i % stride == 0 || i == points.lastIndex }
    }

    /**
     * Moves the spoofed position to where the phone really is. While spoofing, the service has
     * to pause its fake providers to read the real position, so it does the work.
     */
    fun jumpToRealLocation() {
        if (spoof.value.running) {
            SpoofService.jumpToRealLocation(getApplication())
            return
        }
        viewModelScope.launch {
            SpoofRepository.setStatus("Finding your real location...")
            val real = RealLocation.current(getApplication())
            SpoofRepository.setStatus(null)
            if (real != null) teleport(real, "My real location")
            else SpoofRepository.setError("Couldn't get your real location. Is location turned on?")
        }
    }

    fun toggleSpoofing() {
        if (spoof.value.running) SpoofService.stop(getApplication()) else SpoofService.start(getApplication())
    }

    fun toggleJoystick() {
        if (spoof.value.overlayVisible) SpoofService.hideJoystick(getApplication())
        else SpoofService.showJoystick(getApplication())
    }

    fun cycleSpeed() = SpoofRepository.cycleSpeed()

    fun setSpeed(mode: com.gpsspoofer.app.movement.SpeedMode) = SpoofRepository.setSpeed(mode)

    fun clearResults() {
        _results.value = emptyList()
    }

    /** Looks a place up with OpenStreetMap Nominatim, or parses "lat, lng" typed directly. */
    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        parseCoordinates(q)?.let {
            teleport(it)
            _results.value = emptyList()
            return
        }
        viewModelScope.launch {
            _searching.value = true
            _results.value = runCatching { withContext(Dispatchers.IO) { nominatim(q) } }
                .getOrElse {
                    SpoofRepository.setError("Search failed: ${it.message}")
                    emptyList()
                }
            _searching.value = false
        }
    }

    private fun nominatim(q: String): List<SearchResult> {
        val url = URL(
            "https://nominatim.openstreetmap.org/search?format=json&limit=6&q=" +
                URLEncoder.encode(q, "UTF-8"),
        )
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.setRequestProperty("User-Agent", "GpsSpoofer-Android/0.1")
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SearchResult(
                    o.optString("display_name"),
                    LatLng(o.getString("lat").toDouble(), o.getString("lon").toDouble()),
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun formatLatLng(p: LatLng) = String.format(java.util.Locale.US, "%.5f, %.5f", p.lat, p.lng)

        private val COORDS = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*[, ]\s*(-?\d+(?:\.\d+)?)\s*$""")

        fun parseCoordinates(text: String): LatLng? {
            val m = COORDS.matchEntire(text) ?: return null
            val lat = m.groupValues[1].toDouble()
            val lng = m.groupValues[2].toDouble()
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
            return LatLng(lat, lng)
        }
    }
}
