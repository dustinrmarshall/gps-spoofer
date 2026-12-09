package com.gpsspoofer.app.route

import com.gpsspoofer.app.movement.LatLng
import org.w3c.dom.Element
import java.io.InputStream
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Reads GPX and KML tracks and writes GPX. Uses javax.xml so it runs in plain JVM tests too. */
object TrackFiles {

    fun parse(input: InputStream): List<LatLng> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setExpandEntityReferences(false) }
        }
        val doc = factory.newDocumentBuilder().parse(input)
        val root = doc.documentElement.tagName.substringAfter(':').lowercase(Locale.US)
        return if (root == "kml") parseKml(doc.documentElement) else parseGpx(doc.documentElement)
    }

    private fun parseGpx(root: Element): List<LatLng> {
        // Prefer track points, then route points, then loose waypoints.
        for (tag in listOf("trkpt", "rtept", "wpt")) {
            val nodes = root.getElementsByTagName(tag)
            if (nodes.length > 0) {
                return (0 until nodes.length).mapNotNull { i ->
                    val e = nodes.item(i) as Element
                    val lat = e.getAttribute("lat").toDoubleOrNull()
                    val lon = e.getAttribute("lon").toDoubleOrNull()
                    if (lat != null && lon != null) LatLng(lat, lon) else null
                }
            }
        }
        return emptyList()
    }

    private fun parseKml(root: Element): List<LatLng> {
        val out = mutableListOf<LatLng>()
        val nodes = root.getElementsByTagName("coordinates")
        for (i in 0 until nodes.length) {
            nodes.item(i).textContent.trim().split(Regex("\\s+")).forEach { tuple ->
                val parts = tuple.split(",")
                if (parts.size >= 2) {
                    val lng = parts[0].toDoubleOrNull()
                    val lat = parts[1].toDoubleOrNull()
                    if (lat != null && lng != null) out += LatLng(lat, lng)
                }
            }
        }
        return out
    }

    fun toGpx(points: List<LatLng>, name: String = "GPS Spoofer route"): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"GPS Spoofer\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("  <trk><name>").append(escape(name)).append("</name><trkseg>\n")
        points.forEach {
            append(String.format(Locale.US, "    <trkpt lat=\"%.7f\" lon=\"%.7f\"/>\n", it.lat, it.lng))
        }
        append("  </trkseg></trk>\n</gpx>\n")
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
