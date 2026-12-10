package com.gpsspoofer.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.gpsspoofer.app.R
import com.gpsspoofer.app.data.SettingsStore
import com.gpsspoofer.app.data.SpoofRepository
import com.gpsspoofer.app.location.LocationEngine
import com.gpsspoofer.app.location.MockLocationEngine
import com.gpsspoofer.app.location.RealLocation
import com.gpsspoofer.app.movement.Geo
import com.gpsspoofer.app.movement.Joystick
import com.gpsspoofer.app.movement.Realism
import com.gpsspoofer.app.overlay.JoystickOverlay
import com.gpsspoofer.app.route.Route
import com.gpsspoofer.app.route.RoutePlayer
import com.gpsspoofer.app.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the mock providers. It ticks five times a second: works out the
 * target velocity from the joystick, auto-walk or the playing route, eases toward it, then
 * publishes a (optionally jittered) fix. It also hosts the floating joystick.
 */
class SpoofService : LifecycleService() {

    private var engine: LocationEngine? = null
    private var overlay: JoystickOverlay? = null
    private var tickJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val realism = Realism()

    // Movement state kept between ticks.
    private var currentSpeed = 0.0
    private var heading = 0.0
    private var lockedX = 0f
    private var lockedY = 0f
    private var player: RoutePlayer? = null
    private var playerVersion = -1

    override fun onCreate() {
        super.onCreate()
        SpoofRepository.load(this)
        SettingsStore.load(this)
        overlay = JoystickOverlay(this)
        lifecycleScope.launch {
            SpoofRepository.state.map { it.speedMode to it.autoWalkLocked }.distinctUntilChanged()
                .collect { overlay?.refresh() }
        }
        lifecycleScope.launch {
            SettingsStore.settings.map { Triple(it.joystickSizeDp, it.joystickOpacity, it.compactJoystick) }
                .distinctUntilChanged()
                .collect { overlay?.rebuild() }
        }
        lifecycleScope.launch {
            SpoofRepository.state.map { it.route.playing to (it.route.points.size >= 2) }.distinctUntilChanged()
                .collect { if (tickJob?.isActive == true) updateNotification() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            null -> {
                // Android restarted us after killing the process (START_STICKY).
                if (SettingsStore.settings.value.resumeAfterRestart && SpoofRepository.wasRunning(this)) {
                    startSpoofing()
                } else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            ACTION_STOP -> {
                shutdown()
                return START_NOT_STICKY
            }
            ACTION_SHOW_JOYSTICK -> {
                startSpoofing()
                overlay?.show()
            }
            ACTION_HIDE_JOYSTICK -> {
                overlay?.hide()
                if (tickJob?.isActive != true) {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            ACTION_JUMP_TO_REAL -> {
                startSpoofing()
                jumpToRealLocation()
            }
            ACTION_TOGGLE_ROUTE -> {
                startSpoofing()
                val r = SpoofRepository.state.value.route
                SpoofRepository.setRoutePlaying(!r.playing)
            }
            else -> startSpoofing()
        }
        return START_STICKY
    }

    private fun startSpoofing() {
        if (tickJob?.isActive == true) return
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        } catch (e: Exception) {
            // Usually: location permission missing on Android 14+, or started from the background.
            SpoofRepository.setError("Could not start: ${e.message}")
            stopSelf()
            return
        }

        val e = MockLocationEngine(this)
        try {
            e.start()
        } catch (ex: SecurityException) {
            SpoofRepository.setError("Select GPS Spoofer as the mock location app in Developer options.")
            shutdown()
            return
        }
        engine = e
        SpoofRepository.setRunning(true)
        SpoofRepository.save(this)
        acquireWakeLock()
        tickJob = lifecycleScope.launch { tickLoop() }
    }

    private var jumpJob: Job? = null

    /** Briefly removes the fake providers, reads the real position, then spoofs from there. */
    private fun jumpToRealLocation() {
        if (jumpJob?.isActive == true) return
        jumpJob = lifecycleScope.launch {
            SpoofRepository.setStatus("Finding your real location...")
            val paused = engine
            engine = null
            paused?.stop()
            delay(300)
            val real = RealLocation.current(this@SpoofService)
            if (paused != null) {
                runCatching { paused.start() }
                    .onSuccess { engine = paused }
                    .onFailure { SpoofRepository.setError("Could not restart spoofing: ${it.message}") }
            }
            SpoofRepository.setStatus(null)
            if (real != null) {
                SpoofRepository.teleport(real)
                currentSpeed = 0.0
                publish()
            } else {
                SpoofRepository.setError("Couldn't get your real location. Is location turned on?")
            }
        }
    }

    private suspend fun tickLoop() {
        var last = SystemClock.elapsedRealtime()
        var lastPublish = 0L
        var lastSave = 0L
        while (currentCoroutineContext().isActive) {
            val now = SystemClock.elapsedRealtime()
            val dt = ((now - last) / 1000.0).coerceAtMost(2.0)
            last = now
            val moving = tick(dt)

            // Publish at least once a second, and on every tick while moving.
            if (moving || now - lastPublish >= 1000) {
                publish()
                lastPublish = now
            }
            if (now - lastSave > 5000) {
                SpoofRepository.save(this)
                lastSave = now
            }
            delay(TICK_MS)
        }
    }

    /** Advances one tick. Returns true when the position changed. */
    private fun tick(dt: Double): Boolean {
        val s = SpoofRepository.state.value
        val settings = SettingsStore.settings.value
        val accel = Realism.accelerationFor(s.speedMode)

        // 1. Joystick, either held or locked by auto-walk.
        val sx = SpoofRepository.stickX
        val sy = SpoofRepository.stickY
        var stick = Joystick.step(sx, sy, s.speedMode, 1.0)
        if (stick != null) {
            lockedX = sx
            lockedY = sy
            if (settings.autoWalk && !s.autoWalkLocked) SpoofRepository.setAutoWalkLocked(true)
        } else if (settings.autoWalk && s.autoWalkLocked) {
            stick = Joystick.step(lockedX, lockedY, s.speedMode, 1.0)
        }
        if (stick != null) {
            if (s.route.playing) SpoofRepository.setRoutePlaying(false)
            heading = stick.bearingDeg
            return moveFreely(s.position, stick.speedMps, accel, dt, settings.smoothSpeed)
        }

        // 2. Route playback.
        if (s.route.playing && s.route.points.size >= 2) {
            val p = playerFor(s.route.points, s.route.version, s.route.progress)
            p.repeat = s.route.repeat
            val target = s.speedMode.metersPerSecond
            currentSpeed = if (settings.smoothSpeed) Realism.easeSpeed(currentSpeed, target, accel, dt) else target
            val sample = p.advance(currentSpeed * dt)
            heading = sample.bearingDeg
            SpoofRepository.move(sample.position, heading.toFloat(), currentSpeed.toFloat())
            SpoofRepository.setRouteProgress(p.progress, p.finished)
            if (p.finished) currentSpeed = 0.0
            return true
        }

        // 3. Idle: coast to a stop.
        if (currentSpeed > 0.0) return moveFreely(s.position, 0.0, accel * 2, dt, settings.smoothSpeed)
        if (s.speedMps != 0f) SpoofRepository.stopMoving()
        return false
    }

    private fun moveFreely(from: com.gpsspoofer.app.movement.LatLng, target: Double, accel: Double, dt: Double, smooth: Boolean): Boolean {
        currentSpeed = if (smooth) Realism.easeSpeed(currentSpeed, target, accel, dt) else target
        if (currentSpeed <= 0.0) {
            SpoofRepository.stopMoving()
            return false
        }
        val next = Geo.offset(from, heading, currentSpeed * dt)
        SpoofRepository.move(next, heading.toFloat(), currentSpeed.toFloat())
        return true
    }

    private fun playerFor(points: List<com.gpsspoofer.app.movement.LatLng>, version: Int, progress: Double): RoutePlayer {
        val existing = player
        if (existing != null && playerVersion == version) return existing
        return RoutePlayer(Route(points)).also {
            if (progress > 0.0) it.advance(progress)
            player = it
            playerVersion = version
        }
    }

    private fun publish() {
        val cur = SpoofRepository.state.value
        if (SettingsStore.settings.value.jitter) {
            val fix = realism.jitter(cur.position)
            engine?.publish(fix.position, cur.bearingDeg, cur.speedMps, fix.accuracy, fix.altitude)
        } else {
            engine?.publish(cur.position, cur.bearingDeg, cur.speedMps, 4f, 10.0)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GpsSpoofer:spoof").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun shutdown() {
        tickJob?.cancel()
        tickJob = null
        overlay?.hide()
        engine?.stop()
        engine = null
        currentSpeed = 0.0
        wakeLock?.takeIf { it.isHeld }?.release()
        SpoofRepository.setRoutePlaying(false)
        SpoofRepository.setRunning(false)
        SpoofRepository.save(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (engine != null) {
            // Killed without an explicit stop: keep wasRunning so a restart can resume.
            tickJob?.cancel()
            overlay?.hide()
            engine?.stop()
            engine = null
            wakeLock?.takeIf { it.isHeld }?.release()
        }
        super.onDestroy()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification()) }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, intent(this, ACTION_STOP), flags)
        val joystick = PendingIntent.getService(this, 2, intent(this, ACTION_SHOW_JOYSTICK), flags)
        val route = SpoofRepository.state.value.route
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (route.playing) "Walking route" else "Spoofing location")
            .setContentText("Tap to open the map")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Joystick", joystick)
        if (route.points.size >= 2) {
            val toggle = PendingIntent.getService(this, 3, intent(this, ACTION_TOGGLE_ROUTE), flags)
            b.addAction(0, if (route.playing) "Pause route" else "Play route", toggle)
        }
        return b.addAction(0, "Stop", stop).build()
    }

    companion object {
        const val ACTION_START = "com.gpsspoofer.app.START"
        const val ACTION_STOP = "com.gpsspoofer.app.STOP"
        const val ACTION_SHOW_JOYSTICK = "com.gpsspoofer.app.SHOW_JOYSTICK"
        const val ACTION_HIDE_JOYSTICK = "com.gpsspoofer.app.HIDE_JOYSTICK"
        const val ACTION_TOGGLE_ROUTE = "com.gpsspoofer.app.TOGGLE_ROUTE"
        const val ACTION_JUMP_TO_REAL = "com.gpsspoofer.app.JUMP_TO_REAL"
        private const val CHANNEL_ID = "spoof"
        private const val NOTIFICATION_ID = 1
        private const val TICK_MS = 200L

        private fun intent(context: Context, action: String) =
            Intent(context, SpoofService::class.java).setAction(action)

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, intent(context, ACTION_START))

        fun showJoystick(context: Context) =
            ContextCompat.startForegroundService(context, intent(context, ACTION_SHOW_JOYSTICK))

        fun hideJoystick(context: Context) {
            context.startService(intent(context, ACTION_HIDE_JOYSTICK))
        }

        fun jumpToRealLocation(context: Context) {
            context.startService(intent(context, ACTION_JUMP_TO_REAL))
        }

        fun stop(context: Context) {
            context.startService(intent(context, ACTION_STOP))
        }
    }
}
