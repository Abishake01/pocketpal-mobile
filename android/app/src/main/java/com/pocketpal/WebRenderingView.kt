package com.pocketpal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import com.pocketpal.character.CharacterSimulation

/**
 * Draws the web line only. It lives in its own window flagged NOT_TOUCHABLE | NOT_FOCUSABLE, so it can never intercept a
 * touch meant for the app underneath; it exists only while a web is attached/extending and is removed shortly after.
 * Coordinates are screen coordinates (the window is laid out in screen space).
 */
class WebRenderingView(context: Context, private val sim: CharacterSimulation) : View(context) {
    var webColor: Int = 0xFFF2F4F8.toInt()
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    private val effects = EffectsPainter()

    override fun onDraw(canvas: Canvas) { drawWeb(canvas, sim, webColor, density, paint); effects.draw(canvas, sim) }

    // Belt and braces: never consume touches even if the window flags were altered.
    override fun onTouchEvent(event: android.view.MotionEvent?): Boolean = false

    companion object {
        /** Draws the web line for [sim] in the canvas' own coordinates (shared with the in-app preview). */
        fun drawWeb(canvas: Canvas, sim: CharacterSimulation, color: Int, density: Float, paint: Paint) {
            val w = sim.web ?: return
            val hx = sim.attachX; val hy = sim.attachY
            // While extending/retracting the line travels from the hand toward the anchor.
            val k = w.extend.coerceIn(0f, 1f)
            val ex = hx + (w.ax - hx) * k; val ey = hy + (w.ay - hy) * k
            paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
            paint.color = color; paint.alpha = 255; paint.strokeWidth = 1.6f * density
            canvas.drawLine(hx, hy, ex, ey, paint)
            paint.alpha = 90; paint.strokeWidth = 3.2f * density
            canvas.drawLine(hx, hy, ex, ey, paint)
        }
    }
}
