package com.gpsspoofer.app.data

import android.content.Context
import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.movement.SpeedMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Everything the UI, the service and the overlay share. */
data class SpoofState(
    val position: LatLng = LatLng(40.7580, -73.9855),
    val running: Boolean = false,
    val speedMode: SpeedMode = SpeedMode.WALK,
    val bearingDeg: Float = 0f,
    val speedMps: Float = 0f,
    val overlayVisible: Boolean = false,
    val lastError: String? = null,
)

/**
 * Single source of truth, held in process memory and backed by SharedPreferences for the
 * last position and speed mode, so they survive restarts.
 */
object SpoofRepository {
    private const val PREFS = "spoof_state"
    private val _state = MutableStateFlow(SpoofState())
    val state: StateFlow<SpoofState> = _state.asStateFlow()

    /** Joystick deflection, x right/east and y up/north, each -1..1. Written at touch rate. */
    @Volatile var stickX: Float = 0f
    @Volatile var stickY: Float = 0f

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.contains("lat")) {
            val pos = LatLng(
                java.lang.Double.longBitsToDouble(p.getLong("lat", 0)),
                java.lang.Double.longBitsToDouble(p.getLong("lng", 0)),
            )
            val mode = runCatching { SpeedMode.valueOf(p.getString("mode", null) ?: "") }
                .getOrDefault(SpeedMode.WALK)
            _state.update { it.copy(position = pos, speedMode = mode) }
        }
    }

    fun save(context: Context) {
        val s = _state.value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("lat", java.lang.Double.doubleToRawLongBits(s.position.lat))
            .putLong("lng", java.lang.Double.doubleToRawLongBits(s.position.lng))
            .putString("mode", s.speedMode.name)
            .apply()
    }

    fun teleport(to: LatLng) = _state.update { it.copy(position = to, speedMps = 0f) }

    fun move(to: LatLng, bearingDeg: Float, speedMps: Float) =
        _state.update { it.copy(position = to, bearingDeg = bearingDeg, speedMps = speedMps) }

    fun stopMoving() = _state.update { it.copy(speedMps = 0f) }

    fun setRunning(running: Boolean) =
        _state.update { it.copy(running = running, lastError = if (running) null else it.lastError) }

    fun setOverlayVisible(visible: Boolean) = _state.update { it.copy(overlayVisible = visible) }

    fun cycleSpeed() = _state.update { it.copy(speedMode = it.speedMode.next()) }

    fun setSpeed(mode: SpeedMode) = _state.update { it.copy(speedMode = mode) }

    fun setError(message: String?) = _state.update { it.copy(lastError = message) }
}
