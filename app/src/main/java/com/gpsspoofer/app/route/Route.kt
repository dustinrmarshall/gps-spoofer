package com.gpsspoofer.app.route

import com.gpsspoofer.app.movement.Geo
import com.gpsspoofer.app.movement.LatLng
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class RepeatMode(val label: String) {
    ONCE("Once"), LOOP("Loop"), PING_PONG("Back and forth");

    fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}

/** A polyline with cumulative distances, so a position can be looked up by distance travelled. */
class Route(val points: List<LatLng>) {
    /** cumulative[i] = distance from points[0] to points[i], in metres. */
    val cumulative: DoubleArray = DoubleArray(points.size).also { c ->
        for (i in 1 until points.size) c[i] = c[i - 1] + Geo.distance(points[i - 1], points[i])
    }
    val length: Double get() = if (cumulative.isEmpty()) 0.0 else cumulative.last()

    data class Sample(val position: LatLng, val bearingDeg: Double)

    /** Position and heading at [distance] metres along the route, clamped to the ends. */
    fun sample(distance: Double): Sample {
        require(points.isNotEmpty()) { "Empty route" }
        if (points.size == 1) return Sample(points[0], 0.0)
        val d = distance.coerceIn(0.0, length)
        var i = cumulative.indexOfFirst { it >= d }
        if (i <= 0) i = 1
        val a = points[i - 1]
        val b = points[i]
        val seg = cumulative[i] - cumulative[i - 1]
        val t = if (seg <= 0.0) 0.0 else (d - cumulative[i - 1]) / seg
        val pos = LatLng(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t)
        return Sample(pos, bearing(a, b))
    }

    companion object {
        fun bearing(a: LatLng, b: LatLng): Double {
            val lat1 = Math.toRadians(a.lat)
            val lat2 = Math.toRadians(b.lat)
            val dLng = Math.toRadians(b.lng - a.lng)
            val y = sin(dLng) * cos(lat2)
            val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
            return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
        }
    }
}

/**
 * Walks a [Route] over time. [progress] is metres along the route; [forward] flips in
 * ping-pong mode. Pure state so it can be tested without Android.
 */
class RoutePlayer(val route: Route, var repeat: RepeatMode = RepeatMode.ONCE) {
    var progress = 0.0
        private set
    var forward = true
        private set
    var finished = false
        private set

    /** Advances by [meters]. Returns the new sample, with bearing flipped when walking backwards. */
    fun advance(meters: Double): Route.Sample {
        if (!finished && route.length > 0.0) {
            var p = progress + if (forward) meters else -meters
            val len = route.length
            when (repeat) {
                RepeatMode.ONCE -> if (p >= len) { p = len; finished = true }
                RepeatMode.LOOP -> if (p >= len) p %= len
                RepeatMode.PING_PONG -> {
                    if (p >= len) { p = len - (p - len); forward = false }
                    if (p <= 0.0) { p = -p; forward = true }
                    p = p.coerceIn(0.0, len)
                }
            }
            progress = p
        }
        val s = route.sample(progress)
        return if (forward) s else s.copy(bearingDeg = (s.bearingDeg + 180.0) % 360.0)
    }

    fun restart() {
        progress = 0.0
        forward = true
        finished = false
    }
}
