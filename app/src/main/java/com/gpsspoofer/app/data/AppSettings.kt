package com.gpsspoofer.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    /** Wander the reported point a few metres and vary accuracy and altitude. */
    val jitter: Boolean = true,
    /** Ease speed up and down instead of jumping. */
    val smoothSpeed: Boolean = true,
    val joystickSizeDp: Int = 140,
    /** 0.3..1.0 */
    val joystickOpacity: Float = 0.9f,
    /** Releasing the stick keeps walking in the last direction until tapped again. */
    val autoWalk: Boolean = false,
    /** Hide the speed bar; the stick alone, dragged by a long press. */
    val compactJoystick: Boolean = false,
    /** Show a suggested wait after long teleports. */
    val showCooldown: Boolean = true,
    /** Restart spoofing if Android kills and restarts the service. */
    val resumeAfterRestart: Boolean = true,
)

object SettingsStore {
    private const val PREFS = "app_settings"
    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val d = AppSettings()
        _settings.value = AppSettings(
            jitter = p.getBoolean("jitter", d.jitter),
            smoothSpeed = p.getBoolean("smoothSpeed", d.smoothSpeed),
            joystickSizeDp = p.getInt("joystickSizeDp", d.joystickSizeDp),
            joystickOpacity = p.getFloat("joystickOpacity", d.joystickOpacity),
            autoWalk = p.getBoolean("autoWalk", d.autoWalk),
            compactJoystick = p.getBoolean("compactJoystick", d.compactJoystick),
            showCooldown = p.getBoolean("showCooldown", d.showCooldown),
            resumeAfterRestart = p.getBoolean("resumeAfterRestart", d.resumeAfterRestart),
        )
    }

    fun update(context: Context, transform: (AppSettings) -> AppSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("jitter", s.jitter)
            .putBoolean("smoothSpeed", s.smoothSpeed)
            .putInt("joystickSizeDp", s.joystickSizeDp)
            .putFloat("joystickOpacity", s.joystickOpacity)
            .putBoolean("autoWalk", s.autoWalk)
            .putBoolean("compactJoystick", s.compactJoystick)
            .putBoolean("showCooldown", s.showCooldown)
            .putBoolean("resumeAfterRestart", s.resumeAfterRestart)
            .apply()
    }
}
