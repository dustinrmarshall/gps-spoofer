package com.gpsspoofer.app.movement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RealismTest {
    private val here = LatLng(51.5007, -0.1246)

    @Test fun jitterStaysWithinBound() {
        val r = Realism(Random(42))
        repeat(2000) {
            val fix = r.jitter(here, maxOffsetM = 3.0)
            // Two clamped axes of 3 m each: at most ~4.25 m away.
            assertTrue(Geo.distance(here, fix.position) <= 4.3)
            assertTrue(fix.accuracy in 3f..9f)
            assertTrue(fix.altitude in 5.0..15.0)
        }
    }

    @Test fun jitterActuallyMoves() {
        val r = Realism(Random(7))
        val distances = (0 until 50).map { Geo.distance(here, r.jitter(here).position) }
        assertTrue(distances.any { it > 0.1 })
    }

    @Test fun easeSpeedRespectsAcceleration() {
        assertEquals(1.0, Realism.easeSpeed(0.0, 5.0, accel = 2.0, dt = 0.5), 1e-9)
        assertEquals(5.0, Realism.easeSpeed(4.5, 5.0, accel = 2.0, dt = 0.5), 1e-9)
        assertEquals(3.0, Realism.easeSpeed(4.0, 0.0, accel = 2.0, dt = 0.5), 1e-9)
    }

    @Test fun cooldownTable() {
        assertEquals(0.0, Cooldown.minutesFor(0.0), 1e-9)
        assertEquals(0.5, Cooldown.minutesFor(0.8), 1e-9)
        assertEquals(6.0, Cooldown.minutesFor(10.0), 1e-9)
        assertEquals(35.0, Cooldown.minutesFor(90.0), 1e-9)
        assertEquals(120.0, Cooldown.minutesFor(9000.0), 1e-9)
    }
}
