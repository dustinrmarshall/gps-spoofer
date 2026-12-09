package com.gpsspoofer.app.movement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementTest {
    private val start = LatLng(40.7128, -74.0060)

    @Test fun offsetNorthIncreasesLatitude() {
        val moved = Geo.offset(start, 0.0, 1000.0)
        assertTrue(moved.lat > start.lat)
        assertEquals(start.lng, moved.lng, 1e-9)
        assertEquals(1000.0, Geo.distance(start, moved), 0.01)
    }

    @Test fun offsetEastIncreasesLongitude() {
        val moved = Geo.offset(start, 90.0, 500.0)
        assertTrue(moved.lng > start.lng)
        assertEquals(500.0, Geo.distance(start, moved), 0.01)
    }

    @Test fun offsetZeroIsIdentity() {
        assertEquals(start, Geo.offset(start, 123.0, 0.0))
    }

    @Test fun longitudeWrapsAtDateLine() {
        assertEquals(-179.0, Geo.normalizeLng(181.0), 1e-9)
        assertEquals(179.0, Geo.normalizeLng(-181.0), 1e-9)
    }

    @Test fun deadZoneProducesNoStep() {
        assertNull(Joystick.step(0.05f, 0.05f, SpeedMode.WALK, 1.0))
    }

    @Test fun fullStickNorthWalksAtWalkingSpeed() {
        val step = Joystick.step(0f, 1f, SpeedMode.WALK, 1.0)!!
        assertEquals(0.0, step.bearingDeg, 1e-6)
        assertEquals(SpeedMode.WALK.metersPerSecond, step.meters, 1e-6)
    }

    @Test fun stickRightIsEastAndLeftIsWest() {
        assertEquals(90.0, Joystick.step(1f, 0f, SpeedMode.JOG, 1.0)!!.bearingDeg, 1e-6)
        assertEquals(270.0, Joystick.step(-1f, 0f, SpeedMode.JOG, 1.0)!!.bearingDeg, 1e-6)
    }

    @Test fun overDeflectionIsClamped() {
        val step = Joystick.step(5f, 5f, SpeedMode.DRIVE, 1.0)!!
        assertEquals(SpeedMode.DRIVE.metersPerSecond, step.meters, 1e-6)
    }

    @Test fun speedModesCycle() {
        assertEquals(SpeedMode.JOG, SpeedMode.WALK.next())
        assertEquals(SpeedMode.WALK, SpeedMode.DRIVE.next())
    }
}
