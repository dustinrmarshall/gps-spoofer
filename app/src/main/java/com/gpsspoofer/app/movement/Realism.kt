package com.gpsspoofer.app.movement

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Makes published fixes look like a real receiver: the reported point wanders a few metres
 * around the true one, accuracy and altitude drift, and speed changes are eased instead of
 * jumping. Everything here is pure so it can be unit tested with a seeded [Random].
 */
class Realism(private val random: Random = Random.Default) {
    // Slowly wandering offset from the true position, in metres east and north.
    private var east = 0.0
    private var north = 0.0
    private var accuracy = 5.0
    private var altitude = 10.0

    data class Fix(val position: LatLng, val accuracy: Float, val altitude: Double)

    /** Returns a jittered fix for [truePosition]. [maxOffsetM] bounds how far the point wanders. */
    fun jitter(truePosition: LatLng, maxOffsetM: Double = 3.0): Fix {
        east = clamp(east * 0.85 + gaussian() * 0.8, maxOffsetM)
        north = clamp(north * 0.85 + gaussian() * 0.8, maxOffsetM)
        accuracy = (accuracy + gaussian() * 0.4).coerceIn(3.0, 9.0)
        altitude = (altitude + gaussian() * 0.3).coerceIn(5.0, 15.0)
        val p = Geo.offset(Geo.offset(truePosition, 90.0, east), 0.0, north)
        return Fix(p, accuracy.toFloat(), altitude)
    }

    fun offsetMeters(): Double = kotlin.math.hypot(east, north)

    private fun gaussian(): Double {
        // Box-Muller.
        val u1 = max(1e-12, random.nextDouble())
        val u2 = random.nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2 * Math.PI * u2)
    }

    private fun clamp(v: Double, limit: Double) = max(-limit, min(limit, v))

    companion object {
        /**
         * Moves [current] toward [target] speed, changing by at most [accel] m/s² over [dt] seconds.
         */
        fun easeSpeed(current: Double, target: Double, accel: Double, dt: Double): Double {
            val maxChange = accel * dt
            val diff = target - current
            return if (abs(diff) <= maxChange) target else current + Math.signum(diff) * maxChange
        }

        /** Acceleration that feels right for each mode, in m/s². */
        fun accelerationFor(mode: SpeedMode) = when (mode) {
            SpeedMode.WALK -> 1.0
            SpeedMode.JOG -> 1.5
            SpeedMode.BIKE -> 2.0
            SpeedMode.DRIVE -> 3.0
        }
    }
}
