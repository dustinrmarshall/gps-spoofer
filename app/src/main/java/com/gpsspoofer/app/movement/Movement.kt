package com.gpsspoofer.app.movement

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A plain latitude/longitude pair in degrees, kept free of Android types so it is unit-testable. */
data class LatLng(val lat: Double, val lng: Double)

/** Movement presets for the joystick, in metres per second at full stick deflection. */
enum class SpeedMode(val label: String, val metersPerSecond: Double) {
    WALK("Walk", 1.4),
    JOG("Jog", 3.0),
    BIKE("Bike", 6.0),
    DRIVE("Drive", 13.9);

    fun next(): SpeedMode = entries[(ordinal + 1) % entries.size]
}

object Geo {
    const val EARTH_RADIUS_M = 6_371_008.8

    /**
     * Moves [from] by [meters] along [bearingDeg] (0 = north, 90 = east) on a sphere.
     */
    fun offset(from: LatLng, bearingDeg: Double, meters: Double): LatLng {
        if (meters == 0.0) return from
        val d = meters / EARTH_RADIUS_M
        val brg = Math.toRadians(bearingDeg)
        val lat1 = Math.toRadians(from.lat)
        val lng1 = Math.toRadians(from.lng)
        val lat2 = asin(sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(brg))
        val lng2 = lng1 + atan2(sin(brg) * sin(d) * cos(lat1), cos(d) - sin(lat1) * sin(lat2))
        return LatLng(Math.toDegrees(lat2), normalizeLng(Math.toDegrees(lng2)))
    }

    /** Great-circle distance in metres. */
    fun distance(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(h)))
    }

    fun normalizeLng(lng: Double): Double {
        var x = (lng + 180.0) % 360.0
        if (x < 0) x += 360.0
        return x - 180.0
    }
}

/**
 * Converts a joystick deflection into a step. [x] points right (east) and [y] points up (north),
 * both in -1..1. Returns null when the stick is in the dead zone.
 */
data class Step(val bearingDeg: Double, val meters: Double, val speedMps: Double)

object Joystick {
    const val DEAD_ZONE = 0.12

    fun step(x: Float, y: Float, mode: SpeedMode, dtSeconds: Double): Step? {
        val magnitude = min(1.0, hypot(x.toDouble(), y.toDouble()))
        if (magnitude < DEAD_ZONE) return null
        // Rescale so speed ramps from 0 at the dead zone edge to full at the rim.
        val throttle = (magnitude - DEAD_ZONE) / (1.0 - DEAD_ZONE)
        val speed = mode.metersPerSecond * throttle
        var bearing = Math.toDegrees(atan2(x.toDouble(), y.toDouble()))
        if (bearing < 0) bearing += 360.0
        return Step(bearing, speed * dtSeconds, speed)
    }
}
