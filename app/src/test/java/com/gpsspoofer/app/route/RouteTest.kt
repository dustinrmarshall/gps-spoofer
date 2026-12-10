package com.gpsspoofer.app.route

import com.gpsspoofer.app.movement.Geo
import com.gpsspoofer.app.movement.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    private val a = LatLng(40.0, -74.0)
    private val b = Geo.offset(a, 0.0, 100.0)   // 100 m north
    private val c = Geo.offset(b, 90.0, 100.0)  // then 100 m east
    private val route = Route(listOf(a, b, c))

    @Test fun lengthIsSumOfSegments() {
        assertEquals(200.0, route.length, 0.05)
    }

    @Test fun sampleInterpolatesAndReportsBearing() {
        val mid = route.sample(50.0)
        assertEquals(50.0, Geo.distance(a, mid.position), 0.5)
        assertEquals(0.0, mid.bearingDeg, 0.5)
        val second = route.sample(150.0)
        assertEquals(90.0, second.bearingDeg, 0.5)
    }

    @Test fun onceStopsAtEnd() {
        val p = RoutePlayer(route, RepeatMode.ONCE)
        p.advance(150.0)
        assertFalse(p.finished)
        p.advance(100.0)
        assertTrue(p.finished)
        assertEquals(route.length, p.progress, 1e-9)
    }

    @Test fun loopWrapsAround() {
        val p = RoutePlayer(route, RepeatMode.LOOP)
        p.advance(250.0)
        assertEquals(50.0, p.progress, 0.1)
        assertFalse(p.finished)
    }

    @Test fun pingPongReversesAndFlipsBearing() {
        val p = RoutePlayer(route, RepeatMode.PING_PONG)
        val s = p.advance(250.0)
        assertFalse(p.forward)
        assertEquals(150.0, p.progress, 0.1)
        // Walking back along the east leg means heading west.
        assertEquals(270.0, s.bearingDeg, 0.5)
        p.advance(200.0)
        assertTrue(p.forward)
        assertEquals(50.0, p.progress, 0.1)
    }

    @Test fun restartResets() {
        val p = RoutePlayer(route, RepeatMode.ONCE)
        p.advance(500.0)
        p.restart()
        assertEquals(0.0, p.progress, 1e-9)
        assertFalse(p.finished)
    }
}
