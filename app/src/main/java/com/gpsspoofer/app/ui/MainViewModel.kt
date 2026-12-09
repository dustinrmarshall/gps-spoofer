package com.gpsspoofer.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gpsspoofer.app.data.SpoofRepository
import com.gpsspoofer.app.data.SpoofState
import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.service.SpoofService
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

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val spoof: StateFlow<SpoofState> = SpoofRepository.state

    private val _missingSteps = MutableStateFlow<List<SetupStep>>(emptyList())
    val missingSteps: StateFlow<List<SetupStep>> = _missingSteps.asStateFlow()

    private val _results = MutableStateFlow<List<SearchResult>>(emptyList())
    val results: StateFlow<List<SearchResult>> = _results.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    init {
        SpoofRepository.load(app)
        refreshSetup()
    }

    fun refreshSetup() {
        _missingSteps.value = SetupChecks.missing(getApplication())
    }

    fun teleport(to: LatLng) {
        SpoofRepository.teleport(to)
        SpoofRepository.save(getApplication())
    }

    fun toggleSpoofing() {
        if (spoof.value.running) SpoofService.stop(getApplication()) else SpoofService.start(getApplication())
    }

    fun toggleJoystick() {
        if (spoof.value.overlayVisible) SpoofService.hideJoystick(getApplication())
        else SpoofService.showJoystick(getApplication())
    }

    fun cycleSpeed() = SpoofRepository.cycleSpeed()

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
