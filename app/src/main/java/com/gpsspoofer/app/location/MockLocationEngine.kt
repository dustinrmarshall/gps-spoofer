package com.gpsspoofer.app.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.gpsspoofer.app.movement.LatLng

/**
 * Feeds fake fixes into both the platform providers (GPS and network) and the Google Play
 * fused provider, so apps see the spoofed position whichever API they use.
 */
class MockLocationEngine(context: Context) : LocationEngine {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fused: FusedLocationProviderClient? =
        runCatching { LocationServices.getFusedLocationProviderClient(context) }.getOrNull()
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val added = mutableSetOf<String>()

    @Suppress("DEPRECATION")
    override fun start() {
        for (name in providers) {
            // A stale provider from a crash would make addTestProvider throw, so clear it first.
            runCatching { lm.removeTestProvider(name) }
            try {
                lm.addTestProvider(
                    name,
                    /* requiresNetwork = */ name == LocationManager.NETWORK_PROVIDER,
                    /* requiresSatellite = */ name == LocationManager.GPS_PROVIDER,
                    /* requiresCell = */ false,
                    /* hasMonetaryCost = */ false,
                    /* supportsAltitude = */ true,
                    /* supportsSpeed = */ true,
                    /* supportsBearing = */ true,
                    Criteria.POWER_LOW,
                    Criteria.ACCURACY_FINE,
                )
                lm.setTestProviderEnabled(name, true)
                added += name
            } catch (e: SecurityException) {
                throw e
            } catch (e: IllegalArgumentException) {
                // Some devices do not have a network provider; GPS alone is enough.
                Log.w(TAG, "Could not add test provider $name", e)
            }
        }
        if (added.isEmpty()) throw SecurityException("No mock providers could be registered")
        setFusedMockMode(true)
    }

    @SuppressLint("MissingPermission")
    private fun setFusedMockMode(enabled: Boolean) {
        val client = fused ?: return
        runCatching { client.setMockMode(enabled) }
            .onFailure { Log.w(TAG, "Fused mock mode unavailable", it) }
    }

    @SuppressLint("MissingPermission")
    override fun publish(position: LatLng, bearingDeg: Float, speedMps: Float, accuracyM: Float, altitudeM: Double) {
        for (name in added) {
            val loc = buildLocation(name, position, bearingDeg, speedMps, accuracyM, altitudeM)
            runCatching { lm.setTestProviderLocation(name, loc) }
                .onFailure { Log.w(TAG, "setTestProviderLocation failed for $name", it) }
        }
        val client = fused ?: return
        runCatching {
            client.setMockLocation(buildLocation(LocationManager.GPS_PROVIDER, position, bearingDeg, speedMps, accuracyM, altitudeM))
        }
    }

    override fun stop() {
        setFusedMockMode(false)
        for (name in added) {
            runCatching { lm.setTestProviderEnabled(name, false) }
            runCatching { lm.removeTestProvider(name) }
        }
        added.clear()
    }

    private fun buildLocation(
        provider: String, p: LatLng, bearingDeg: Float, speedMps: Float, accuracyM: Float, altitudeM: Double,
    ) =
        Location(provider).apply {
            latitude = p.lat
            longitude = p.lng
            altitude = altitudeM
            accuracy = if (provider == LocationManager.GPS_PROVIDER) accuracyM else accuracyM * 3f
            bearing = bearingDeg
            speed = speedMps
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            verticalAccuracyMeters = 3f
            speedAccuracyMetersPerSecond = 0.5f
            bearingAccuracyDegrees = 10f
        }

    private companion object {
        const val TAG = "MockLocationEngine"
    }
}
