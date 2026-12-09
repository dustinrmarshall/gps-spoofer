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
import com.gpsspoofer.app.data.SpoofRepository
import com.gpsspoofer.app.location.LocationEngine
import com.gpsspoofer.app.location.MockLocationEngine
import com.gpsspoofer.app.movement.Geo
import com.gpsspoofer.app.movement.Joystick
import com.gpsspoofer.app.overlay.JoystickOverlay
import com.gpsspoofer.app.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the mock providers. It ticks a few times a second: applies the
 * joystick to the position, then publishes the fix. It also hosts the floating joystick.
 */
class SpoofService : LifecycleService() {

    private var engine: LocationEngine? = null
    private var overlay: JoystickOverlay? = null
    private var tickJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastSave = 0L

    override fun onCreate() {
        super.onCreate()
        SpoofRepository.load(this)
        overlay = JoystickOverlay(this)
        lifecycleScope.launch {
            SpoofRepository.state.distinctUntilChangedBy { it.speedMode }.collect { overlay?.refresh() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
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
            // Usually: location permission missing on Android 14+.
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
        acquireWakeLock()
        tickJob = lifecycleScope.launch { tickLoop() }
    }

    private suspend fun tickLoop() {
        var last = SystemClock.elapsedRealtime()
        var lastPublish = 0L
        while (currentCoroutineContext().isActive) {
            val now = SystemClock.elapsedRealtime()
            val dt = (now - last) / 1000.0
            last = now

            val s = SpoofRepository.state.value
            val step = Joystick.step(SpoofRepository.stickX, SpoofRepository.stickY, s.speedMode, dt)
            if (step != null) {
                val next = Geo.offset(s.position, step.bearingDeg, step.meters)
                SpoofRepository.move(next, step.bearingDeg.toFloat(), step.speedMps.toFloat())
            } else if (s.speedMps != 0f) {
                SpoofRepository.stopMoving()
            }

            // Publish at least once a second, and on every tick while moving.
            if (step != null || now - lastPublish >= 1000) {
                val cur = SpoofRepository.state.value
                engine?.publish(cur.position, cur.bearingDeg, cur.speedMps)
                lastPublish = now
            }
            if (now - lastSave > 5000) {
                SpoofRepository.save(this@SpoofService)
                lastSave = now
            }
            delay(TICK_MS)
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
        wakeLock?.takeIf { it.isHeld }?.release()
        SpoofRepository.save(this)
        SpoofRepository.setRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (engine != null) shutdown()
        super.onDestroy()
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
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Spoofing location")
            .setContentText("Tap to open the map")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Joystick", joystick)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        const val ACTION_START = "com.gpsspoofer.app.START"
        const val ACTION_STOP = "com.gpsspoofer.app.STOP"
        const val ACTION_SHOW_JOYSTICK = "com.gpsspoofer.app.SHOW_JOYSTICK"
        const val ACTION_HIDE_JOYSTICK = "com.gpsspoofer.app.HIDE_JOYSTICK"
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

        fun stop(context: Context) {
            context.startService(intent(context, ACTION_STOP))
        }
    }
}
