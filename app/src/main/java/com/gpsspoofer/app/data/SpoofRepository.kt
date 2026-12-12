package com.gpsspoofer.app.data

import android.content.Context
import com.gpsspoofer.app.movement.Cooldown
import com.gpsspoofer.app.movement.Geo
import com.gpsspoofer.app.movement.LatLng
import com.gpsspoofer.app.movement.SpeedMode
import com.gpsspoofer.app.route.RepeatMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Route being edited or played. [points] is what gets walked (snapped or straight lines). */
data class RouteState(
    val waypoints: List<LatLng> = emptyList(),
    val points: List<LatLng> = emptyList(),
    val snapped: Boolean = false,
    val playing: Boolean = false,
    val repeat: RepeatMode = RepeatMode.ONCE,
    /** Metres walked along [points]. */
    val progress: Double = 0.0,
    val lengthM: Double = 0.0,
    /** Bumped whenever [points] changes, so the service rebuilds its player. */
    val version: Int = 0,
)

data class CooldownState(val distanceKm: Double, val untilMillis: Long)

/** Everything the UI, the service and the overlay share. */
data class SpoofState(
    val position: LatLng = LatLng(40.7580, -73.9855),
    val running: Boolean = false,
    val speedMode: SpeedMode = SpeedMode.WALK,
    val bearingDeg: Float = 0f,
    val speedMps: Float = 0f,
    val overlayVisible: Boolean = false,
    val autoWalkLocked: Boolean = false,
    val route: RouteState = RouteState(),
    val cooldown: CooldownState? = null,
    /** A short note about something in progress, such as finding the real location. */
    val status: String? = null,
    val lastError: String? = null,
)

/**
 * Single source of truth, held in process memory and backed by SharedPreferences for the
 * last position, speed mode and whether spoofing was on, so they survive restarts.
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
            .putBoolean("wasRunning", s.running)
            .apply()
    }

    fun wasRunning(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("wasRunning", false)

    /** Jumps to [to]. Records a cooldown when the jump is long enough to matter. */
    fun teleport(to: LatLng) = _state.update {
        val km = Geo.distance(it.position, to) / 1000.0
        val minutes = Cooldown.minutesFor(km)
        val cooldown = if (km >= 1.0) {
            CooldownState(km, System.currentTimeMillis() + (minutes * 60_000).toLong())
        } else it.cooldown
        it.copy(position = to, speedMps = 0f, cooldown = cooldown,
            route = it.route.copy(playing = false))
    }

    fun move(to: LatLng, bearingDeg: Float, speedMps: Float) =
        _state.update { it.copy(position = to, bearingDeg = bearingDeg, speedMps = speedMps) }

    fun stopMoving() = _state.update { it.copy(speedMps = 0f) }

    fun setRunning(running: Boolean) =
        _state.update { it.copy(running = running, lastError = if (running) null else it.lastError) }

    fun setOverlayVisible(visible: Boolean) = _state.update { it.copy(overlayVisible = visible) }

    fun cycleSpeed() = _state.update { it.copy(speedMode = it.speedMode.next()) }

    fun setSpeed(mode: SpeedMode) = _state.update { it.copy(speedMode = mode) }

    fun setError(message: String?) = _state.update { it.copy(lastError = message) }

    fun setStatus(message: String?) = _state.update { it.copy(status = message) }

    fun clearCooldown() = _state.update { it.copy(cooldown = null) }

    fun setAutoWalkLocked(locked: Boolean) = _state.update { it.copy(autoWalkLocked = locked) }

    // Routes

    fun addWaypoint(p: LatLng) = _state.update {
        val wps = it.route.waypoints + p
        it.copy(route = straightRoute(it.route, wps))
    }

    fun undoWaypoint() = _state.update {
        it.copy(route = straightRoute(it.route, it.route.waypoints.dropLast(1)))
    }

    fun clearRoute() = _state.update {
        it.copy(route = RouteState(repeat = it.route.repeat, version = it.route.version + 1))
    }

    /** Replaces the walked path, for road snapping and imported tracks. */
    fun setRoutePoints(points: List<LatLng>, snapped: Boolean, asWaypoints: Boolean = false) = _state.update {
        val r = it.route
        it.copy(route = r.copy(
            waypoints = if (asWaypoints) points else r.waypoints,
            points = points, snapped = snapped, playing = false, progress = 0.0,
            lengthM = length(points), version = r.version + 1,
        ))
    }

    fun setRoutePlaying(playing: Boolean) = _state.update {
        val r = it.route
        when {
            playing && r.points.size < 2 -> it
            // Pressing play on a finished one-way route starts it over.
            playing && r.progress >= r.lengthM - 0.5 ->
                it.copy(route = r.copy(playing = true, progress = 0.0, version = r.version + 1))
            else -> it.copy(route = r.copy(playing = playing))
        }
    }

    /**
     * Rewinds the route to its start: stops playback, zeroes progress and puts the spoofed
     * position back on the first point. The waypoints are kept.
     */
    fun resetRoute() = _state.update {
        val r = it.route
        val start = r.points.firstOrNull() ?: return@update it
        it.copy(
            position = start, speedMps = 0f,
            route = r.copy(playing = false, progress = 0.0, version = r.version + 1),
        )
    }

    /** Replaces the route with one received from another phone. */
    fun setSharedRoute(waypoints: List<LatLng>, points: List<LatLng>, snapped: Boolean, repeat: RepeatMode) =
        _state.update {
            it.copy(route = RouteState(
                waypoints = waypoints, points = points, snapped = snapped, repeat = repeat,
                lengthM = length(points), version = it.route.version + 1,
            ))
        }

    fun cycleRepeat() = _state.update { it.copy(route = it.route.copy(repeat = it.route.repeat.next())) }

    fun setRouteProgress(progress: Double, finished: Boolean) = _state.update {
        it.copy(route = it.route.copy(progress = progress, playing = it.route.playing && !finished))
    }

    private fun straightRoute(r: RouteState, wps: List<LatLng>) = r.copy(
        waypoints = wps, points = wps, snapped = false, playing = false, progress = 0.0,
        lengthM = length(wps), version = r.version + 1,
    )

    private fun length(points: List<LatLng>) =
        points.zipWithNext().sumOf { (a, b) -> Geo.distance(a, b) }
}
