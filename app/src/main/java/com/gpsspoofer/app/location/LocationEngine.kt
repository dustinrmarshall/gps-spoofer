package com.gpsspoofer.app.location

import com.gpsspoofer.app.movement.LatLng

/** Publishes fake fixes to the system. Kept as an interface so the service can be tested with a fake. */
interface LocationEngine {
    /** Registers providers. Throws [SecurityException] if the app is not the selected mock location app. */
    fun start()

    fun publish(position: LatLng, bearingDeg: Float, speedMps: Float, accuracyM: Float = 4f, altitudeM: Double = 10.0)

    fun stop()
}
