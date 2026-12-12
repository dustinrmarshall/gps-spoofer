package com.gpsspoofer.app.share

import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.route.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SharedRouteTest {
    private val route = SharedRoute(
        sender = "Pixel 8",
        waypoints = listOf(LatLng(1.0, 2.0), LatLng(1.1, 2.1)),
        points = listOf(LatLng(1.0, 2.0), LatLng(1.05, 2.02), LatLng(1.1, 2.1)),
        snapped = true,
        repeat = RepeatMode.PING_PONG,
    )

    @Test fun roundTrips() {
        assertEquals(route, SharedRoute.fromJson(route.toJson()))
    }

    @Test fun rejectsGarbage() {
        assertThrows(IllegalArgumentException::class.java) { SharedRoute.fromJson("hello") }
    }

    @Test fun rejectsOtherVersions() {
        val json = route.toJson().replace("\"v\":1", "\"v\":99")
        assertThrows(IllegalArgumentException::class.java) { SharedRoute.fromJson(json) }
    }

    @Test fun rejectsOutOfRangeCoordinates() {
        val json = """{"v":1,"points":[[1,2],[95,2]]}"""
        assertThrows(IllegalArgumentException::class.java) { SharedRoute.fromJson(json) }
    }

    @Test fun fillsDefaults() {
        val r = SharedRoute.fromJson("""{"v":1,"points":[[1,2],[3,4]]}""")
        assertEquals(r.points, r.waypoints)
        assertEquals(RepeatMode.ONCE, r.repeat)
        assertEquals("Another phone", r.sender)
    }
}
