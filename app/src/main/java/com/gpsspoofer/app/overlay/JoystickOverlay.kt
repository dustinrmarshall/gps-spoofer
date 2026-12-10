package com.gpsspoofer.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.gpsspoofer.app.data.SettingsStore
import com.gpsspoofer.app.data.SpoofRepository
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The floating joystick window. The top bar shows the speed mode: tap it to cycle the speed,
 * drag it to move the window, ✕ hides the overlay but keeps spoofing. In compact mode there is
 * no bar: long-press the stick to drag it. With auto-walk on, a tap on the stick stops walking.
 */
class JoystickOverlay(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: View? = null
    private var speedLabel: TextView? = null
    private var stick: JoystickView? = null
    private var lastX: Int? = null
    private var lastY: Int? = null

    val isShowing get() = root != null

    fun show() {
        if (root != null || !Settings.canDrawOverlays(context)) return
        val settings = SettingsStore.settings.value
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()
        val size = dp(settings.joystickSizeDp.coerceIn(80, 260))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastX ?: dp(16)
            y = lastY ?: (context.resources.displayMetrics.heightPixels / 2)
            alpha = settings.joystickOpacity.coerceIn(0.3f, 1f)
        }

        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val joystick = JoystickView(context).apply {
            onMove = { x, y ->
                SpoofRepository.stickX = x
                SpoofRepository.stickY = y
            }
            onTap = { SpoofRepository.setAutoWalkLocked(false) }
            locked = SpoofRepository.state.value.autoWalkLocked
        }

        if (!settings.compactJoystick) {
            val bar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.argb(200, 20, 20, 20))
                }
                setPadding(dp(10), dp(4), dp(4), dp(4))
            }
            val label = TextView(context).apply {
                setTextColor(Color.WHITE)
                textSize = 13f
                text = labelText()
            }
            val close = TextView(context).apply {
                setTextColor(Color.WHITE)
                textSize = 15f
                text = "  ✕  "
                setOnClickListener { hide() }
            }
            bar.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            bar.addView(close)
            container.addView(bar, LinearLayout.LayoutParams(size, LinearLayout.LayoutParams.WRAP_CONTENT))
            label.setOnTouchListener(DragOrTap(params, container) {
                SpoofRepository.cycleSpeed()
                label.text = labelText()
            })
            speedLabel = label
        } else {
            joystick.setOnTouchListener(CompactDrag(params, container))
        }
        container.addView(joystick, LinearLayout.LayoutParams(size, size).apply { topMargin = dp(6) })

        wm.addView(container, params)
        root = container
        stick = joystick
        SpoofRepository.setOverlayVisible(true)
    }

    fun refresh() {
        speedLabel?.text = labelText()
        stick?.locked = SpoofRepository.state.value.autoWalkLocked
    }

    /** Re-creates the window after a settings change, keeping its place. */
    fun rebuild() {
        if (root == null) return
        removeWindow()
        show()
    }

    fun hide() {
        removeWindow()
        SpoofRepository.stickX = 0f
        SpoofRepository.stickY = 0f
        SpoofRepository.setAutoWalkLocked(false)
        SpoofRepository.setOverlayVisible(false)
    }

    private fun removeWindow() {
        root?.let { v ->
            (v.layoutParams as? WindowManager.LayoutParams)?.let { lastX = it.x; lastY = it.y }
            runCatching { wm.removeView(v) }
        }
        root = null
        speedLabel = null
        stick = null
    }

    private fun labelText(): String {
        val s = SpoofRepository.state.value
        return "⠿ ${s.speedMode.label}" + if (s.autoWalkLocked) " · auto" else ""
    }

    private inner class DragOrTap(
        private val params: WindowManager.LayoutParams,
        private val window: View,
        private val onTap: () -> Unit,
    ) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var dragging = false
        private val slop = 10 * context.resources.displayMetrics.density

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - touchX
                    val dy = e.rawY - touchY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        runCatching { wm.updateViewLayout(window, params) }
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragging) onTap()
            }
            return true
        }
    }

    /** Compact mode: hold still for half a second on the stick, then drag to move the window. */
    private inner class CompactDrag(
        private val params: WindowManager.LayoutParams,
        private val window: View,
    ) : View.OnTouchListener {
        private var downAt = 0L
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var dragging = false
        private var moved = false
        private val slop = 10 * context.resources.displayMetrics.density

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downAt = e.eventTime
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                    dragging = false
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - touchX
                    val dy = e.rawY - touchY
                    if (!moved && !dragging && (abs(dx) > slop || abs(dy) > slop)) {
                        if (e.eventTime - downAt > 500) dragging = true else moved = true
                    }
                    if (dragging) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        runCatching { wm.updateViewLayout(window, params) }
                        return true
                    }
                }
            }
            val ending = e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL
            // Not dragging: let the stick handle the touch. Always pass the release so it re-centres.
            return if (dragging && !ending) true else v.onTouchEvent(e)
        }
    }
}
