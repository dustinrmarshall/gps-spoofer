package com.gpsspoofer.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/**
 * A round thumb stick. Reports x to the right and y upward, each -1..1, and snaps back to
 * centre when released.
 */
class JoystickView(context: Context) : View(context) {

    var onMove: (x: Float, y: Float) -> Unit = { _, _ -> }

    private var thumbX = 0f
    private var thumbY = 0f

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 20, 20, 20) }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 3f * resources.displayMetrics.density
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 30, 136, 229) }

    private val radius get() = min(width, height) / 2f
    private val thumbRadius get() = radius * 0.38f
    private val travel get() = radius - thumbRadius

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, radius - ringPaint.strokeWidth, basePaint)
        canvas.drawCircle(cx, cy, radius - ringPaint.strokeWidth, ringPaint)
        canvas.drawCircle(cx + thumbX, cy + thumbY, thumbRadius, thumbPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                var dx = event.x - width / 2f
                var dy = event.y - height / 2f
                val dist = hypot(dx, dy)
                if (dist > travel && dist > 0f) {
                    dx = dx / dist * travel
                    dy = dy / dist * travel
                }
                thumbX = dx
                thumbY = dy
                if (travel > 0f) onMove(dx / travel, -dy / travel)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                thumbX = 0f
                thumbY = 0f
                onMove(0f, 0f)
                invalidate()
            }
        }
        return true
    }
}
