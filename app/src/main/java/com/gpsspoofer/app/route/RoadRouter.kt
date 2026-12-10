package com.gpsspoofer.app.route

import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.movement.SpeedMode
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Snaps waypoints to streets with the public OSRM servers run by FOSSGIS
 * (routing.openstreetmap.de), which have foot, bike and car profiles. Call off the main thread.
 */
object RoadRouter {
    fun profileFor(mode: SpeedMode) = when (mode) {
        SpeedMode.WALK, SpeedMode.JOG -> "foot"
        SpeedMode.BIKE -> "bike"
        SpeedMode.DRIVE -> "car"
    }

    fun route(waypoints: List<LatLng>, mode: SpeedMode): List<LatLng> {
        require(waypoints.size >= 2) { "Add at least two points" }
        val profile = profileFor(mode)
        val coords = waypoints.joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.lng, it.lat) }
        val url = URL(
            "https://routing.openstreetmap.de/routed-$profile/route/v1/driving/$coords" +
                "?overview=full&geometries=geojson",
        )
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.setRequestProperty("User-Agent", "GpsSpoofer-Android/0.2")
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parseGeoJson(body)
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseGeoJson(body: String): List<LatLng> {
        val json = JSONObject(body)
        if (json.optString("code") != "Ok") error("Routing failed: ${json.optString("message", json.optString("code"))}")
        val coords = json.getJSONArray("routes").getJSONObject(0)
            .getJSONObject("geometry").getJSONArray("coordinates")
        return (0 until coords.length()).map { i ->
            val c = coords.getJSONArray(i)
            LatLng(c.getDouble(1), c.getDouble(0))
        }
    }
}
