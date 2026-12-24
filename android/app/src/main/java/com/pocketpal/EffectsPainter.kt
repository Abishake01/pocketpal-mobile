package com.pocketpal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.pocketpal.character.CharacterSimulation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws the engine's power effects (arrows with a bullseye, repulsor bolts, beams, thrown shield / hammer, lightning, shockwaves, impacts,
 * portals, sparkles) in screen coordinates. Used by the click-through effects window and by the in-app preview. Port of drawEffects in web/marvel.ts.
 */
class EffectsPainter {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val rect = RectF()
    private val ink = Color.parseColor("#1B1B2A")

    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
    private fun fillC(c: Int, a: Float = 1f) { fill.color = c; fill.alpha = (a.coerceIn(0f, 1f) * 255).toInt() }
    private fun strokeC(c: Int, w: Float, a: Float = 1f) { stroke.color = c; stroke.strokeWidth = w; stroke.alpha = (a.coerceIn(0f, 1f) * 255).toInt() }

    private fun burst(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        path.reset()
        for (i in 0 until 16) { val ang = i * 2f * PI.toFloat() / 16f; val rr = if (i % 2 == 1) r * 0.45f else r; val px = x + cos(ang) * rr; val py = y + sin(ang) * rr; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        path.close(); fillC(color, a); c.drawPath(path, fill)
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        path.reset()
        for (i in 0 until 10) { val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f; val rr = if (i % 2 == 1) r * 0.45f else r; val px = x + cos(a) * rr; val py = y + sin(a) * rr; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        path.close(); fillC(color); c.drawPath(path, fill)
    }

    private fun sparkle4(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        path.reset()
        for (i in 0 until 8) { val ang = i * PI.toFloat() / 4f; val rr = if (i % 2 == 1) r * 0.3f else r; val px = x + cos(ang) * rr; val py = y + sin(ang) * rr; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        path.close(); fillC(color, a); c.drawPath(path, fill)
    }

    private fun drawShield(c: Canvas, r: Float) {
        fillC(Color.parseColor("#B3222B")); c.drawCircle(0f, 0f, r, fill); strokeC(ink, 3f); c.drawCircle(0f, 0f, r, stroke)
        fillC(Color.parseColor("#F4F4F8")); c.drawCircle(0f, 0f, r * 0.72f, fill); fillC(Color.parseColor("#2457B8")); c.drawCircle(0f, 0f, r * 0.5f, fill); star(c, 0f, 0f, r * 0.38f, Color.WHITE)
    }

    /** Repeatable pseudo-random 0..1, so a crack keeps its shape from frame to frame. */
    private fun rnd(seed: Int, i: Int): Float { val v = sin(seed * 0.137f + i * 12.9898f) * 43758.547f; return v - floor(v) }

    /**
     * Hulk's damage: jagged splits that shoot out from the hit, stay for a while and fade. [glass] = the screen was punched (all round, joined by
     * rings like broken glass); otherwise the floor split and the cracks climb upwards. Dark gap + light edge, so it shows on any wallpaper.
     */
    private fun crack(c: Canvas, x: Float, y: Float, size: Float, p: Float, glass: Boolean, seed: Int) {
        val grow = min(1f, p / 0.09f); val fade = if (p > 0.7f) 1f - (p - 0.7f) / 0.3f else 1f
        val n = if (glass) 12 else 9; val segs = 5; val pi = PI.toFloat()
        val px = Array(n) { FloatArray(segs + 1) }; val py = Array(n) { FloatArray(segs + 1) }
        for (b in 0 until n) {
            val base = if (glass) b * 2f * pi / n + (rnd(seed, b) - 0.5f) * 0.3f else -pi * (0.06f + 0.88f * b / (n - 1)) + (rnd(seed, b) - 0.5f) * 0.16f
            val len = size * (if (glass) 1.3f + 0.9f * rnd(seed, b + 40) else 1.5f + 1.3f * rnd(seed, b + 40))
            px[b][0] = x; py[b][0] = y
            for (i in 1..segs) {
                val a = base + (rnd(seed, b * 9 + i + 80) - 0.5f) * 0.55f; val r = len * i / segs * grow
                px[b][i] = x + cos(a) * r; py[b][i] = y + sin(a) * r
            }
        }
        fun lines(dark: Boolean) {
            for (b in 0 until n) for (i in 1..segs) {
                val w = size * (if (dark) 0.075f else 0.03f) * (1f - (i - 1f) / segs * 0.8f); val o = if (dark) 0f else size * 0.014f
                strokeC(if (dark) Color.parseColor("#0B0B12") else Color.WHITE, w, fade * (if (dark) 0.92f else 0.85f))
                c.drawLine(px[b][i - 1] + o, py[b][i - 1] - o, px[b][i] + o, py[b][i] - o, stroke)
                if (i == 3) { // side split
                    val a = atan2(py[b][i] - y, px[b][i] - x) + (if (b % 2 == 0) 0.75f else -0.75f); val r = size * 0.4f * grow
                    strokeC(if (dark) Color.parseColor("#0B0B12") else Color.WHITE, w * 0.7f, fade * 0.85f); c.drawLine(px[b][i] + o, py[b][i] - o, px[b][i] + o + cos(a) * r, py[b][i] - o + sin(a) * r, stroke)
                }
            }
            if (glass) for (ring in intArrayOf(2, 4)) for (b in 0 until n) {
                if (rnd(seed, b + ring * 31) < 0.25f) continue // gaps look more natural than closed rings
                val d = (b + 1) % n; strokeC(if (dark) Color.parseColor("#0B0B12") else Color.WHITE, size * (if (dark) 0.04f else 0.018f), fade * 0.8f); c.drawLine(px[b][ring], py[b][ring], px[d][ring], py[d][ring], stroke)
            }
        }
        lines(true); lines(false)
        if (p < 0.12f) burst(c, x, y, size * (0.3f + 3f * p), Color.WHITE, 1f - p / 0.12f) // flash of the hit
        // chunks thrown out by the hit, falling back down
        val q = p / 0.4f
        if (q < 1f) for (i in 0 until 10) {
            val a = -pi * (0.1f + 0.8f * rnd(seed, i + 200)); val v = size * (1.2f + 1.3f * rnd(seed, i + 220))
            val cx = x + cos(a) * v * q; val cy = y + sin(a) * v * q + size * 2.2f * q * q; val r = size * (0.04f + 0.05f * rnd(seed, i + 240))
            c.save(); c.translate(cx, cy); c.rotate(q * 500f * (if (i % 2 == 0) 1 else -1))
            path.reset(); path.moveTo(-r, -r * 0.6f); path.lineTo(r * 0.8f, -r); path.lineTo(r, r * 0.5f); path.lineTo(-r * 0.4f, r); path.close()
            fillC(Color.parseColor(if (glass) "#CFE6F5" else "#9A8F80"), 1f - q * 0.6f); c.drawPath(path, fill); strokeC(ink, size * 0.012f, 1f - q * 0.6f); c.drawPath(path, stroke)
            c.restore()
        }
    }

    /** Electric waves: crackling rings rolling outwards with short arcs between them (Thor blue, Black Panther purple). */
    private fun thunder(c: Canvas, x: Float, y: Float, size: Float, p: Float, now: Float, purple: Boolean) {
        val glow = Color.parseColor(if (purple) "#A15CFF" else "#4FA8FF"); val core = Color.parseColor(if (purple) "#F0E0FF" else "#EAF7FF")
        val a = 1f - p; val flick = floor(now * 24f); val pi = PI.toFloat()
        for (ring in 0..1) {
            val r = size * 2.4f * p * (1f - ring * 0.35f); if (r < 1f) continue
            path.reset()
            for (i in 0..36) { val ang = i * 2f * pi / 36f; val j = 1f + (if (i == 36) sin(flick) else sin(i * 2.7f * (i + 1) + flick)) * 0.07f; val px = x + cos(ang) * r * j; val py = y + sin(ang) * r * j; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
            path.close()
            strokeC(glow, size * 0.13f, 0.35f * a); c.drawPath(path, stroke); strokeC(glow, size * 0.05f, 0.9f * a); c.drawPath(path, stroke); strokeC(core, size * 0.02f, a); c.drawPath(path, stroke)
        }
        for (b in 0 until 7) {
            val ang = b * 2f * pi / 7f + flick * 0.4f; val r1 = size * 0.35f; val r2 = size * (0.6f + 1.7f * p)
            path.reset()
            for (i in 0..5) { val k = i / 5f; val r = lerp(r1, r2, k); val j = if (i == 0) 0f else sin(i * 9.1f + b * 3f + flick) * 0.16f; val px = x + cos(ang + j) * r; val py = y + sin(ang + j) * r; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
            strokeC(glow, size * 0.05f, 0.7f * a); c.drawPath(path, stroke); strokeC(core, size * 0.018f, a); c.drawPath(path, stroke)
        }
    }

    fun draw(c: Canvas, sim: CharacterSimulation) {
        if (sim.effects.isEmpty()) return
        val size = sim.bounds.size; val now = sim.simTime
        for (e in sim.effects) {
            val p = ((now - e.born) / e.life).coerceIn(0f, 1f)
            c.save()
            when (e.kind) {
                "arrow" -> {
                    val hit = 0.62f; val q = min(1f, p / hit); val ease = q * q * (3f - 2f * q) * 0.5f + q * 0.5f
                    val ax = lerp(e.x, e.x2, ease); val ay = lerp(e.y, e.y2, ease)
                    val a = min(1f, p * 4f) * (1f - max(0f, (p - 0.9f) / 0.1f))
                    val rings = arrayOf(0.9f to Color.WHITE, 0.65f to Color.parseColor("#D6322F"), 0.4f to Color.WHITE, 0.18f to Color.parseColor("#D6322F"))
                    for ((r, col) in rings) { fillC(col, a); c.drawCircle(e.x2, e.y2, r * size * 0.32f, fill); strokeC(ink, 1.5f * 2f, a); c.drawCircle(e.x2, e.y2, r * size * 0.32f, stroke) }
                    val ang = atan2(e.y2 - e.y, e.x2 - e.x)
                    c.save(); c.translate(ax, ay); c.rotate(ang * 180f / PI.toFloat())
                    strokeC(Color.WHITE, 3f, 0.4f); c.drawLine(-size * 0.5f * (1f - q), 0f, -size * 0.35f, 0f, stroke)
                    strokeC(Color.parseColor("#8A5A32"), max(3f, size * 0.03f)); c.drawLine(-size * 0.34f, 0f, 0f, 0f, stroke)
                    path.reset(); path.moveTo(0f, 0f); path.lineTo(-size * 0.07f, -size * 0.045f); path.lineTo(-size * 0.07f, size * 0.045f); path.close(); fillC(Color.parseColor("#C9D2E0")); c.drawPath(path, fill)
                    path.reset(); path.moveTo(-size * 0.34f, 0f); path.lineTo(-size * 0.4f, -size * 0.05f); path.lineTo(-size * 0.28f, 0f); path.lineTo(-size * 0.4f, size * 0.05f); path.close(); fillC(Color.parseColor("#B38AE0")); c.drawPath(path, fill)
                    c.restore()
                    if (p > hit) { val k = (p - hit) / (1f - hit); strokeC(Color.parseColor("#FFD84A"), 4f, 1f - k); c.drawCircle(e.x2, e.y2, size * (0.15f + 0.5f * k), stroke); burst(c, e.x2, e.y2, size * (0.1f + 0.3f * k), Color.parseColor("#FFD84A"), 1f - k) }
                }
                "repulsor", "sting" -> {
                    val q = min(1f, p / 0.7f); val x = lerp(e.x, e.x2, q); val y = lerp(e.y, e.y2, q); val small = e.kind == "sting"; val r = size * (if (small) 0.05f else 0.09f)
                    val a = if (p < 0.7f) 1f else 1f - (p - 0.7f) / 0.3f; val col = Color.parseColor(if (small) "#FFD84A" else "#7FE9FF")
                    strokeC(col, r * 1.3f, 0.6f * a); c.drawLine(lerp(e.x, x, 0.6f), lerp(e.y, y, 0.6f), x, y, stroke)
                    fillC(col, 0.35f * a); c.drawCircle(x, y, r * 2f, fill); fillC(Color.WHITE, a); c.drawCircle(x, y, r, fill)
                    if (p > 0.7f) burst(c, e.x2, e.y2, size * 0.3f * ((p - 0.7f) / 0.3f), col, a)
                }
                "beam" -> {
                    val w = size * 0.2f * sin(min(1f, p) * PI.toFloat())
                    strokeC(Color.parseColor("#FFAA3C"), w * 1.9f, 0.35f); c.drawLine(e.x, e.y, e.x2, e.y2, stroke)
                    strokeC(Color.parseColor("#FFAA3C"), w * 1.5f, 0.85f); c.drawLine(e.x, e.y, e.x2, e.y2, stroke)
                    strokeC(Color.WHITE, w * 0.55f); c.drawLine(e.x, e.y, e.x2, e.y2, stroke)
                }
                "shield", "hammer" -> {
                    val q = if (p < 0.5f) p * 2f else (1f - p) * 2f
                    val x = lerp(e.x, e.x2, q); val y = lerp(e.y, e.y2, q) - sin(q * PI.toFloat()) * size * 0.12f
                    c.translate(x, y); c.rotate(p * 22f * 180f / PI.toFloat())
                    if (e.kind == "shield") {
                        val r = size * 0.18f
                        fillC(Color.parseColor("#B3222B")); c.drawCircle(0f, 0f, r, fill); strokeC(ink, 3f); c.drawCircle(0f, 0f, r, stroke)
                        fillC(Color.parseColor("#F4F4F8")); c.drawCircle(0f, 0f, r * 0.72f, fill); fillC(Color.parseColor("#2457B8")); c.drawCircle(0f, 0f, r * 0.5f, fill); star(c, 0f, 0f, r * 0.38f, Color.WHITE)
                    } else {
                        fillC(Color.parseColor("#6B4A2E")); c.drawRect(-size * 0.015f, 0f, size * 0.015f, size * 0.16f, fill)
                        rect.set(-size * 0.09f, -size * 0.07f, size * 0.09f, size * 0.02f); fillC(Color.parseColor("#AEB6C4")); c.drawRect(rect, fill); strokeC(ink, 3f); c.drawRect(rect, stroke)
                    }
                }
                "lightning" -> {
                    val a = min(1f, (1f - p) * 1.6f) * (0.75f + 0.25f * sin(now * 60f))
                    path.reset(); val segs = 14
                    for (i in 0..segs) {
                        val k = i / segs.toFloat(); val jx = if (i == 0 || i == segs) 0f else (rnd(floor(now * 18f).toInt(), i) - 0.5f) * size * 0.75f
                        val x = lerp(e.x, e.x2, k) + jx; val y = lerp(e.y, e.y2, k); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    strokeC(Color.parseColor("#9FD8FF"), size * 0.2f, 0.3f * a); c.drawPath(path, stroke)
                    strokeC(Color.parseColor("#7FC4FF"), size * 0.1f, a); c.drawPath(path, stroke)
                    strokeC(Color.parseColor("#E6F6FF"), size * 0.045f, a); c.drawPath(path, stroke)
                    strokeC(Color.WHITE, size * 0.025f, a); c.drawPath(path, stroke)
                }
                "shockwave" -> {
                    val big = e.variant == "big"; val rad = size * (if (big) 2.4f else 1.5f) * p; val a = 1f - p
                    val cy = e.y - size * 0.12f // lifted a little so the ring is never cut off by the bottom edge / nav bar
                    // soft dust cloud (filled) under the rings so the landing reads even on a busy screen
                    fillC(Color.parseColor(if (big) "#D8C3A0" else "#E4E4EA"), a * 0.35f)
                    rect.set(e.x - rad, cy - rad * 0.26f, e.x + rad, cy + rad * 0.26f); c.drawOval(rect, fill)
                    for (i in 0 until (if (big) 3 else 2)) {
                        val rr = rad * (1f - i * 0.28f); if (rr <= 0f) continue
                        strokeC(Color.parseColor(if (big) "#F1DDB8" else "#FFFFFF"), size * (if (big) 0.12f else 0.08f) * (1f - p * 0.6f), a * (1f - i * 0.25f))
                        rect.set(e.x - rr, cy - rr * 0.26f, e.x + rr, cy + rr * 0.26f); c.drawOval(rect, stroke)
                    }
                    if (big) { strokeC(Color.parseColor("#6B4A2E"), 6f, a); for (d in intArrayOf(-1, 1)) for (i in 0 until 3) { val k = min(1f, p * 2f); c.drawLine(e.x + d * size * (0.2f + i * 0.25f) * k, cy, e.x + d * size * (0.3f + i * 0.25f) * k, cy + size * 0.08f * (if (i % 2 == 1) 1f else -1f), stroke) } }
                    fillC(Color.parseColor("#F2E6D2"), a * 0.85f)
                    for (i in 0 until 8) { val ang = PI.toFloat() + i * PI.toFloat() / 7f; c.drawCircle(e.x + cos(ang) * rad * 0.8f, cy - sin(ang) * rad * 0.4f - p * size * 0.25f, max(1f, size * 0.05f * (1f - p)), fill) }
                }
                "impact" -> { burst(c, e.x, e.y, size * (0.12f + 0.18f * p), Color.parseColor("#FFD84A"), 1f - p); fillC(Color.WHITE, 1f - p); c.drawCircle(e.x, e.y, size * 0.05f * (1f - p), fill) }
                "portal" -> {
                    val grow = min(1f, p / 0.25f); val fade = if (p > 0.8f) 1f - (p - 0.8f) / 0.2f else 1f; val rad = size * 0.62f * grow
                    strokeC(Color.parseColor("#FF9A2E"), size * 0.14f, 0.3f * fade); c.drawCircle(e.x, e.y, rad, stroke)
                    strokeC(Color.parseColor("#FFB347"), size * 0.07f, fade); c.drawCircle(e.x, e.y, rad, stroke)
                    strokeC(Color.parseColor("#FFE0A3"), size * 0.025f, fade); c.drawCircle(e.x, e.y, rad * 0.8f, stroke)
                    fillC(Color.parseColor("#FFD84A"), fade)
                    for (i in 0 until 12) { val ang = now * 5f + i * 2f * PI.toFloat() / 12f; c.drawCircle(e.x + cos(ang) * rad, e.y + sin(ang) * rad, size * 0.03f, fill) }
                }
                "disc" -> { // Captain America's shield on a straight leg of its flight
                    c.translate(lerp(e.x, e.x2, p), lerp(e.y, e.y2, p)); c.rotate(p * 900f * e.dir)
                    drawShield(c, size * 0.18f)
                }
                "crack" -> crack(c, e.x, e.y, size, p, e.variant == "glass", (e.born * 1000f).toInt())
                "thunder" -> thunder(c, e.x, e.y, size, p, now, e.variant == "purple")
                "jet" -> { // twin boot flames
                    val k = 1f - p
                    for (d in intArrayOf(-1, 1)) {
                        val x = lerp(e.x, e.x2, p) + d * size * 0.09f; val y = lerp(e.y, e.y2, p)
                        fillC(Color.parseColor("#FF7A1A"), 0.55f * k); c.drawCircle(x, y, size * (0.09f * k + 0.02f), fill)
                        fillC(Color.parseColor("#FFD84A"), 0.8f * k); c.drawCircle(x, y, size * 0.055f * k, fill)
                        fillC(Color.parseColor("#E8FDFF"), k); c.drawCircle(x, y, size * 0.028f * k, fill)
                    }
                }
                "spark" -> { // Mjolnir's electric tail
                    path.reset(); path.moveTo(e.x, e.y)
                    for (i in 1..4) { val k = i / 4f; path.lineTo(lerp(e.x, e.x2, k) + sin(i * 7.3f + e.born * 90f) * size * 0.09f, lerp(e.y, e.y2, k) + cos(i * 5.1f + e.born * 70f) * size * 0.09f) }
                    strokeC(Color.parseColor("#5FB4FF"), size * 0.05f, 0.5f * (1f - p)); c.drawPath(path, stroke)
                    strokeC(Color.WHITE, size * 0.016f, 1f - p); c.drawPath(path, stroke)
                }
                "trail" -> {
                    val col = Color.parseColor(when (e.variant) { "captainmarvel" -> "#FFC93C"; "vision" -> "#7DE3A0"; "wasp" -> "#FFE066"; else -> "#FF9A2E" })
                    fillC(col, 0.35f * (1f - p)); c.drawCircle(e.x, e.y, size * (0.16f - 0.08f * p), fill)
                    sparkle4(c, e.x, e.y, size * 0.07f * (1f - p), Color.WHITE, 1f - p)
                }
                "sparkle" -> {
                    val a = sin(min(1f, p) * PI.toFloat())
                    for (i in 0 until 6) { val ang = i * 2f * PI.toFloat() / 6f + now * 3f; val r = size * (0.25f + 0.2f * p); sparkle4(c, e.x + cos(ang) * r, e.y + sin(ang) * r * 0.9f, size * 0.06f, if (i % 2 == 1) Color.WHITE else Color.parseColor("#FFD84A"), a) }
                }
            }
            c.restore()
        }
        stroke.alpha = 255; fill.alpha = 255
    }
}
