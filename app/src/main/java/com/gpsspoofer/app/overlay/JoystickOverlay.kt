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
import com.gpsspoofer.app.data.SpoofRepository
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The floating joystick window. The top bar shows the speed mode: tap it to cycle the speed,
 * drag it to move the window. The close button hides the overlay but keeps spoofing.
 */
class JoystickOverlay(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: View? = null
    private var speedLabel: TextView? = null

    val isShowing get() = root != null

    fun show() {
        if (root != null || !Settings.canDrawOverlays(context)) return
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = context.resources.displayMetrics.heightPixels / 2
        }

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

        val stick = JoystickView(context).apply {
            onMove = { x, y ->
                SpoofRepository.stickX = x
                SpoofRepository.stickY = y
            }
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(dp(140), LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(stick, LinearLayout.LayoutParams(dp(140), dp(140)).apply { topMargin = dp(6) })
        }

        label.setOnTouchListener(DragOrTap(params, container) {
            SpoofRepository.cycleSpeed()
            label.text = labelText()
        })

        wm.addView(container, params)
        root = container
        speedLabel = label
        SpoofRepository.setOverlayVisible(true)
    }

    fun refresh() {
        speedLabel?.text = labelText()
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        speedLabel = null
        SpoofRepository.stickX = 0f
        SpoofRepository.stickY = 0f
        SpoofRepository.setOverlayVisible(false)
    }

    private fun labelText() = "⠿ ${SpoofRepository.state.value.speedMode.label}"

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
}
