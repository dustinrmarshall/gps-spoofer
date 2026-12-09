package com.gpsspoofer.app.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.gpsspoofer.app.movement.LatLng
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Gets the device's real position straight from the platform providers. Callers must remove
 * this app's test providers first, or they would just read back the fake position.
 */
object RealLocation {

    @SuppressLint("MissingPermission")
    suspend fun current(context: Context, timeoutMs: Long = 20_000): LatLng? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

        fun lastKnownReal() = providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filterNot(::isMock)
            .maxByOrNull { it.time }

        // A real fix from the last minute is good enough and instant.
        lastKnownReal()?.takeIf { System.currentTimeMillis() - it.time < 60_000 }?.let {
            return LatLng(it.latitude, it.longitude)
        }

        // Otherwise a fresh fix from whichever provider answers first.
        val fresh = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val listeners = mutableListOf<LocationListener>()
                val signals = mutableListOf<CancellationSignal>()
                fun finish(loc: Location?) {
                    if (!cont.isActive) return
                    if (loc == null || isMock(loc)) return
                    listeners.forEach { runCatching { lm.removeUpdates(it) } }
                    signals.forEach { it.cancel() }
                    cont.resume(loc)
                }
                for (p in providers) {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val signal = CancellationSignal()
                        signals += signal
                        lm.getCurrentLocation(p, signal, ContextCompat.getMainExecutor(context)) { finish(it) }
                    } else {
                        val l = LocationListener { finish(it) }
                        listeners += l
                        @Suppress("DEPRECATION")
                        lm.requestSingleUpdate(p, l, Looper.getMainLooper())
                    }
                }
                cont.invokeOnCancellation {
                    listeners.forEach { runCatching { lm.removeUpdates(it) } }
                    signals.forEach { it.cancel() }
                }
            }
        }
        val best = fresh ?: lastKnownReal()
        return best?.let { LatLng(it.latitude, it.longitude) }
    }

    private fun isMock(loc: Location): Boolean =
        if (Build.VERSION.SDK_INT >= 31) loc.isMock else @Suppress("DEPRECATION") loc.isFromMockProvider
}
