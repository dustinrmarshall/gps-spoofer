package com.gpsspoofer.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.gpsspoofer.app.data.SpoofRepository
import com.gpsspoofer.app.setup.SetupChecks
import com.gpsspoofer.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick Settings tile that starts and stops spoofing at the last position. */
class SpoofTileService : TileService() {
    private var scope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        SpoofRepository.load(this)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch { SpoofRepository.state.collect { render(it.running) } }
        }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (SpoofRepository.state.value.running) {
            SpoofService.stop(this)
            return
        }
        if (SetupChecks.blocking(this).isNotEmpty()) {
            openApp()
            return
        }
        // Starting a location service from a tile is allowed while the tile is visible, but some
        // OEM builds refuse; fall back to opening the app in that case.
        runCatching { SpoofService.start(this) }.onFailure { openApp() }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(running: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "GPS Spoofer"
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (running) "On" else "Off"
        tile.updateTile()
    }
}
