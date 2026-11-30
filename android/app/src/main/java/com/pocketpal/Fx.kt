package com.pocketpal

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Expression effects around the head: dizzy star ring, tears, anger mark, hearts, sweat drop, sparkles. Port of drawFx in web/render.ts. */
internal class Fx {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val rect = RectF()

    fun sparkle(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        path.reset()
        for (i in 0 until 8) { val a = i * PI.toFloat() / 4f; val rr = if (i % 2 == 1) r * 0.3f else r; val px = x + cos(a) * rr; val py = y + sin(a) * rr; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        path.close(); fill.color = color; c.drawPath(path, fill)
    }

    private fun star5(c: Canvas, x: Float, y: Float, r: Float) {
        path.reset()
        for (i in 0 until 10) { val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f; val rr = if (i % 2 == 1) r * 0.45f else r; val px = x + cos(a) * rr; val py = y + sin(a) * rr; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        path.close(); fill.color = 0xFFFFD43B.toInt(); c.drawPath(path, fill)
        stroke.color = 0xFFE08E00.toInt(); stroke.strokeWidth = r * 0.18f; c.drawPath(path, stroke)
    }

    private fun heart(c: Canvas, x: Float, y: Float, s: Float, alpha: Float) {
        path.reset(); path.moveTo(x, y + s * 0.9f)
        path.cubicTo(x - s * 1.6f, y - s * 0.2f, x - s * 0.7f, y - s * 1.1f, x, y - s * 0.35f)
        path.cubicTo(x + s * 0.7f, y - s * 1.1f, x + s * 1.6f, y - s * 0.2f, x, y + s * 0.9f)
        fill.color = 0xFFFF6FA5.toInt(); fill.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt(); c.drawPath(path, fill); fill.alpha = 255
    }

    private fun drop(c: Canvas, x: Float, y: Float, s: Float, alpha: Float) {
        path.reset(); path.moveTo(x, y - s * 1.3f)
        path.cubicTo(x + s, y - s * 0.2f, x + s, y + s, x, y + s); path.cubicTo(x - s, y + s, x - s, y - s * 0.2f, x, y - s * 1.3f)
        fill.color = 0xFF7CC7FF.toInt(); fill.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt(); c.drawPath(path, fill); fill.alpha = 255
    }

    fun draw(c: Canvas, u: Float, state: String, t: Float, cy: Float, r: Float) {
        val top = cy - r - 0.04f * u
        when (state) {
            "DIZZY" -> {
                stroke.color = 0x73FFD43B; stroke.strokeWidth = 0.012f * u
                rect.set(-0.27f * u, top - 0.07f * u, 0.27f * u, top + 0.07f * u); c.drawOval(rect, stroke)
                val xs = FloatArray(4); val ys = FloatArray(4); val zs = FloatArray(4)
                for (k in 0 until 4) { val a = t * 5f + k * PI.toFloat() / 2f; xs[k] = cos(a) * 0.27f * u; ys[k] = top + sin(a) * 0.07f * u; zs[k] = sin(a) }
                for (idx in (0 until 4).sortedBy { zs[it] }) star5(c, xs[idx], ys[idx], (0.042f + 0.012f * zs[idx]) * u)
            }
            "SAD" -> {
                val ph = (t * 0.9f) % 1f; drop(c, 0.19f * u, cy + (0.07f + ph * 0.16f) * u, 0.025f * u, 1f - ph * 0.7f)
                val ph2 = (t * 0.9f + 0.5f) % 1f; drop(c, -0.19f * u, cy + (0.07f + ph2 * 0.16f) * u, 0.02f * u, 1f - ph2 * 0.7f)
            }
            "ANGRY" -> {
                val k = 1f + sin(t * 12f) * 0.12f
                c.save(); c.translate(0.22f * u, cy - 0.27f * u); c.scale(k, k)
                stroke.color = 0xFFE5333B.toInt(); stroke.strokeWidth = 0.028f * u
                for (d in arrayOf(floatArrayOf(-1f, -1f), floatArrayOf(1f, -1f), floatArrayOf(-1f, 1f), floatArrayOf(1f, 1f))) {
                    path.reset(); path.moveTo(d[0] * 0.016f * u, d[1] * 0.016f * u); path.quadTo(d[0] * 0.03f * u, d[1] * 0.012f * u, d[0] * 0.04f * u, d[1] * 0.04f * u); c.drawPath(path, stroke)
                }
                c.restore()
            }
            "SCARED" -> {
                val ph = (t * 0.7f) % 1f; drop(c, 0.3f * u, cy - 0.1f * u + ph * 0.18f * u, 0.03f * u, 1f - ph * 0.6f)
                drop(c, -0.32f * u, cy - 0.02f * u + ((t * 0.7f + 0.5f) % 1f) * 0.14f * u, 0.02f * u, 0.8f)
            }
            "CUTE" -> for (k in 0 until 3) {
                val ph = (t * 0.6f + k / 3f) % 1f
                heart(c, (k - 1) * 0.2f * u + sin(ph * 6f + k) * 0.03f * u, top + 0.02f * u - ph * 0.26f * u, (0.026f + 0.012f * (k % 2)) * u, 1f - ph)
            }
            "LAUGHING" -> { val k = abs(sin(t * 14f)); drop(c, 0.3f * u, cy + 0.02f * u - k * 0.02f * u, 0.02f * u, 0.9f); drop(c, -0.3f * u, cy + 0.02f * u - k * 0.02f * u, 0.02f * u, 0.9f) }
            "WINK" -> { val k = 0.6f + abs(sin(t * 8f)) * 0.6f; sparkle(c, 0.3f * u, cy - 0.06f * u, 0.05f * u * k, 0xFFFFE066.toInt()) }
            "SURPRISED" -> {
                stroke.color = 0xFFFFFFFF.toInt(); stroke.strokeWidth = 0.018f * u
                for (a in floatArrayOf(-0.5f, 0f, 0.5f)) c.drawLine(sin(a) * 0.4f * u, top - cos(a) * 0.02f * u, sin(a) * 0.46f * u, top - cos(a) * 0.09f * u, stroke)
            }
        }
    }
}
