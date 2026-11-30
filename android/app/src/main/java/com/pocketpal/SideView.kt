package com.pocketpal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.pocketpal.character.CharState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal class Stride(val legN: Float, val legF: Float, val armN: Float, val armF: Float, val liftN: Float, val liftF: Float, val bob: Float)

/**
 * Walking is drawn in SIDE view (profile facing the direction of travel); every other state is front view. When switching, the
 * figure squashes sideways for a moment (a quick "turn"), swapping views at the narrowest point. Port of sideView/stride in web/render.ts.
 */
internal object SideView {
    const val WALK_RATE = 11f

    /** Returns (isSideView, horizontalScale). */
    fun of(prev: CharState, cur: CharState, blend: Float): Pair<Boolean, Float> {
        val involves = cur == CharState.WALK || prev == CharState.WALK
        if (!involves || blend >= 1f || cur == prev) return Pair(cur == CharState.WALK, 1f)
        val side = if (blend < 0.5f) prev == CharState.WALK else cur == CharState.WALK
        return Pair(side, 0.25f + 0.75f * abs(2f * blend - 1f))
    }

    fun stride(t: Float): Stride {
        val ph = t * WALK_RATE; val sw = sin(ph); val c = cos(ph)
        return Stride(sw * 42f, -sw * 42f, -sw * 32f, sw * 32f, maxOf(0f, c) * 0.06f, maxOf(0f, -c) * 0.06f, abs(sw) * 0.028f)
    }

    fun shade(color: Int, f: Float): Int = Color.rgb((Color.red(color) * f).toInt(), (Color.green(color) * f).toInt(), (Color.blue(color) * f).toInt())
}

/** A limb in profile: angle measured from straight down, positive = swinging FORWARD (+x). Coordinates are already multiplied by u. */
internal class SideLimbPainter {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = android.graphics.RectF()

    fun draw(c: Canvas, sx: Float, sy: Float, deg: Float, len: Float, th: Float, color: Int, fist: Boolean, line: Int, out: Float, lift: Float) {
        val a = deg * Math.PI.toFloat() / 180f
        val ex = sx + sin(a) * len; val ey = sy + cos(a) * len - lift
        stroke.color = line; stroke.strokeWidth = th + out * 2; c.drawLine(sx, sy, ex, ey, stroke)
        stroke.color = color; stroke.strokeWidth = th; c.drawLine(sx, sy, ex, ey, stroke)
        fill.color = color
        if (fist) { c.drawCircle(ex, ey, th * 0.62f, fill); stroke.color = line; stroke.strokeWidth = out; c.drawCircle(ex, ey, th * 0.62f, stroke) }
        else {
            rect.set(ex + th * 0.28f - th * 0.78f, ey + th * 0.2f - th * 0.46f, ex + th * 0.28f + th * 0.78f, ey + th * 0.2f + th * 0.46f)
            c.drawOval(rect, fill); stroke.color = line; stroke.strokeWidth = out; c.drawOval(rect, stroke)
        }
    }
}
