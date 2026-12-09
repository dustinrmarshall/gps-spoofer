package com.gpsspoofer.app.route

import com.gpsspoofer.app.movement.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackFilesTest {
    private fun parse(s: String) = TrackFiles.parse(s.byteInputStream())

    @Test fun parsesGpxTrack() {
        val pts = parse(
            """<?xml version="1.0"?>
            <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><trkseg>
                <trkpt lat="1.5" lon="2.5"><ele>3</ele></trkpt>
                <trkpt lat="1.6" lon="2.6"/>
              </trkseg></trk>
            </gpx>""",
        )
        assertEquals(listOf(LatLng(1.5, 2.5), LatLng(1.6, 2.6)), pts)
    }

    @Test fun fallsBackToRoutePoints() {
        val pts = parse("""<gpx><rte><rtept lat="10" lon="20"/><rtept lat="11" lon="21"/></rte></gpx>""")
        assertEquals(2, pts.size)
    }

    @Test fun parsesKmlLineString() {
        val pts = parse(
            """<kml xmlns="http://www.opengis.net/kml/2.2"><Document><Placemark><LineString>
              <coordinates>
                -74.0,40.0,0 -74.1,40.1,0
                -74.2,40.2
              </coordinates>
            </LineString></Placemark></Document></kml>""",
        )
        assertEquals(listOf(LatLng(40.0, -74.0), LatLng(40.1, -74.1), LatLng(40.2, -74.2)), pts)
    }

    @Test fun gpxRoundTrip() {
        val original = listOf(LatLng(12.3456789, -45.6789012), LatLng(12.35, -45.68))
        val back = parse(TrackFiles.toGpx(original, "a <b> & c"))
        assertEquals(original.size, back.size)
        original.zip(back).forEach { (o, r) ->
            assertEquals(o.lat, r.lat, 1e-7)
            assertEquals(o.lng, r.lng, 1e-7)
        }
    }

    @Test fun parsesOsrmGeoJson() {
        val pts = RoadRouter.parseGeoJson(
            """{"code":"Ok","routes":[{"geometry":{"type":"LineString","coordinates":[[-74.0,40.0],[-74.001,40.002]]}}]}""",
        )
        assertEquals(listOf(LatLng(40.0, -74.0), LatLng(40.002, -74.001)), pts)
    }

    @Test(expected = IllegalStateException::class)
    fun osrmErrorThrows() {
        RoadRouter.parseGeoJson("""{"code":"NoRoute","message":"Impossible route"}""")
    }
}
