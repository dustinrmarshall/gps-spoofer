package com.gpsspoofer.app.share

import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.route.RepeatMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * A route as it travels between phones: the tapped waypoints plus the walked path (which
 * differs when the route was snapped to roads), so the receiver doesn't need to re-snap.
 */
data class SharedRoute(
    val sender: String,
    val waypoints: List<LatLng>,
    val points: List<LatLng>,
    val snapped: Boolean,
    val repeat: RepeatMode,
) {
    fun toJson(): String = JSONObject()
        .put("v", VERSION)
        .put("sender", sender)
        .put("waypoints", encode(waypoints))
        .put("points", encode(points))
        .put("snapped", snapped)
        .put("repeat", repeat.name)
        .toString()

    companion object {
        const val VERSION = 1
        /** Generous cap for ~2000 waypoints plus a long snapped path. */
        const val MAX_POINTS = 50_000

        /** Parses and validates a payload. Throws [IllegalArgumentException] on anything odd. */
        fun fromJson(text: String): SharedRoute {
            val o = runCatching { JSONObject(text) }.getOrElse { throw IllegalArgumentException("Not a route") }
            require(o.optInt("v", -1) == VERSION) { "Sent from an incompatible app version" }
            val points = decode(o.optJSONArray("points"))
            require(points.size >= 2) { "Route has fewer than two points" }
            val waypoints = decode(o.optJSONArray("waypoints")).ifEmpty { points }
            return SharedRoute(
                sender = o.optString("sender").take(60).ifBlank { "Another phone" },
                waypoints = waypoints,
                points = points,
                snapped = o.optBoolean("snapped", false),
                repeat = runCatching { RepeatMode.valueOf(o.optString("repeat")) }.getOrDefault(RepeatMode.ONCE),
            )
        }

        private fun encode(points: List<LatLng>) = JSONArray().also { a ->
            points.forEach { a.put(JSONArray().put(it.lat).put(it.lng)) }
        }

        private fun decode(a: JSONArray?): List<LatLng> {
            a ?: return emptyList()
            require(a.length() <= MAX_POINTS) { "Route is too large" }
            return (0 until a.length()).map { i ->
                val p = a.getJSONArray(i)
                val lat = p.getDouble(0)
                val lng = p.getDouble(1)
                require(lat in -90.0..90.0 && lng in -180.0..180.0) { "Bad coordinate" }
                LatLng(lat, lng)
            }
        }
    }
}
