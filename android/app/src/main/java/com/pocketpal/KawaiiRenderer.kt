package com.pocketpal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.pocketpal.character.CharacterSimulation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The "kawaii rig": one shared skeleton (big head, egg body, stubby limbs) with per-animal features, driven by the same poses
 * and state machine as the hero. Port of web/kawaii.ts; keep the two in sync. Procedural placeholder-quality art, not sprites.
 */
class KawaiiRenderer(private val id: String) : CharRenderer {
    private class Spec(val body: Int, val shade: Int, val belly: Int, val limb: Int, val accent: Int, val line: Int, val eye: Int)

    private fun spec(i: String): Spec = when (i) {
        "panda" -> Spec(c("#FFFFFF"), c("#E9ECF2"), c("#FFFFFF"), c("#2E2E3A"), c("#FFB3BE"), c("#2E2E3A"), c("#2A2A33"))
        "penguin" -> Spec(c("#4A5A80"), c("#394868"), c("#FFFFFF"), c("#4A5A80"), c("#FFB347"), c("#26324F"), c("#1D2438"))
        "dragon" -> Spec(c("#8EE3B6"), c("#6FCB9C"), c("#FFF3CE"), c("#8EE3B6"), c("#FFB86B"), c("#3F7A62"), c("#23473A"))
        "robot" -> Spec(c("#D5E4F5"), c("#B6CCE4"), c("#F2F8FF"), c("#B6CCE4"), c("#35E0FF"), c("#51657F"), c("#35E0FF"))
        "bunny" -> Spec(c("#FFF1F6"), c("#F7D9E4"), c("#FFFFFF"), c("#FFF1F6"), c("#FFB3C8"), c("#7A5566"), c("#3A2A33"))
        "dino" -> Spec(c("#B3E57A"), c("#93CF5B"), c("#F6FBD0"), c("#B3E57A"), c("#FFA94D"), c("#4F7A2E"), c("#27401A"))
        "astronaut" -> Spec(c("#F7F9FD"), c("#DDE5F1"), c("#FFFFFF"), c("#F7F9FD"), c("#FF9E4A"), c("#5B6B86"), c("#FFFFFF"))
        else -> Spec(c("#FFF4E6"), c("#F1DCC2"), c("#FFFFFF"), c("#FFF4E6"), c("#FFB3BE"), c("#6B4A4A"), c("#3A2A2A"))
    }

    private fun c(h: String) = Color.parseColor(h)

    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val mtx = Matrix()
    private val fx = Fx()
    private val sideLimbs = SideLimbPainter()
    private val sp = spec(id)
    private val kid = if (id in setOf("cat", "panda", "penguin", "dragon", "robot", "bunny", "dino", "astronaut")) id else "cat"

    override fun draw(cv: Canvas, w: Float, sim: CharacterSimulation, t: Float) {
        val sm = sim.sm
        val pose = poseFor(sm.previous, t).lerp(poseFor(sm.current, t), sm.blend)
        val u = w * 0.78f
        val out = 0.024f * u
        val state = sm.current.name
        val blink = pose.eye.toInt() == 0 && t % 3.7f < 0.13f
        val wag = sin(t * 3.2f) * 0.12f
        val airborne = state == "JUMP" || state == "FALL" || state == "HAPPY" || state == "CELEBRATING"
        val flap = if (airborne) sin(t * 14f) * 0.35f else sin(t * 2.4f) * 0.08f
        val earWig = sin(t * 2.1f) * 0.03f

        cv.save()
        cv.translate(w / 2f, w / 2f + 0.08f * u)
        cv.rotate(sim.rotation)
        cv.scale(sim.facing.toFloat(), 1f)
        cv.translate(0f, pose.bob * u)
        cv.rotate(pose.tilt)
        cv.scale(1f, pose.squash)

        // ---- helpers (all coordinates are fractions of u, like the web version) ----
        fun ell(x: Float, y: Float, rx: Float, ry: Float, rot: Float = 0f) {
            path.reset(); rect.set((x - rx) * u, (y - ry) * u, (x + rx) * u, (y + ry) * u); path.addOval(rect, Path.Direction.CW)
            if (rot != 0f) { mtx.setRotate(rot * 180f / PI.toFloat(), x * u, y * u); path.transform(mtx) }
        }
        fun tri(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            path.reset(); path.moveTo(x1 * u, y1 * u); path.lineTo(x2 * u, y2 * u); path.lineTo(x3 * u, y3 * u); path.close()
        }
        fun rrect(x: Float, y: Float, ww: Float, hh: Float, r: Float) {
            path.reset(); rect.set(x * u, y * u, (x + ww) * u, (y + hh) * u); path.addRoundRect(rect, r * u, r * u, Path.Direction.CW)
        }
        fun strokePath(wd: Float, col: Int = sp.line) { strokeP.color = col; strokeP.strokeWidth = wd; strokeP.pathEffect = null; cv.drawPath(path, strokeP) }
        fun fillPath(col: Int) { fillP.shader = null; fillP.color = col; cv.drawPath(path, fillP) }
        fun fillOut(col: Int, wd: Float = out) { fillPath(col); strokePath(wd) }
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, wd: Float, col: Int) {
            strokeP.color = col; strokeP.strokeWidth = wd; strokeP.pathEffect = null; cv.drawLine(x1 * u, y1 * u, x2 * u, y2 * u, strokeP)
        }

        fun limb(sx: Float, sy: Float, deg: Float, len: Float, side: Int, th: Float, color: Int, hand: Boolean) {
            val a = deg * PI.toFloat() / 180f
            val ex = sx + side * sin(a) * len; val ey = sy + cos(a) * len
            line(sx, sy, ex, ey, th * u + out * 2, sp.line); line(sx, sy, ex, ey, th * u, color)
            if (hand) {
                ell(ex, ey, th * 0.62f, th * 0.58f); fillOut(color)
                if (kid == "cat" || kid == "bunny") { ell(ex, ey + 0.012f, 0.022f, 0.018f); fillPath(sp.accent) }
            } else { ell(ex + side * 0.012f, ey + 0.012f, th * 0.72f, th * 0.5f); fillOut(color) }
        }

        // ---- side view (profile facing +x; the canvas is mirrored for -x). Used while WALK. ----
        fun side() {
            val st = SideView.stride(t)
            cv.translate(0f, st.bob * u); cv.rotate(0.05f * 180f / PI.toFloat())
            val wagS = sin(t * 5f) * 0.08f
            val limbC = if (kid == "penguin") sp.body else sp.limb
            val foot = when (kid) { "penguin" -> c("#FFB347"); "panda" -> c("#2E2E3A"); "astronaut" -> c("#FF9E4A"); else -> sp.limb }
            val cx = 0.04f; val cyH = -0.14f; val rH = 0.33f
            when (kid) {
                "cat" -> {
                    path.reset(); path.moveTo(-0.12f * u, 0.4f * u); path.cubicTo(-0.34f * u, 0.44f * u, -0.46f * u, (0.2f + wagS) * u, -0.34f * u, (0.06f + wagS) * u)
                    strokePath(0.1f * u + out * 2, sp.line); strokePath(0.1f * u, sp.body)
                    strokeP.pathEffect = DashPathEffect(floatArrayOf(0.035f * u, 0.06f * u), 0f); strokeP.color = c("#E8C9A3"); strokeP.strokeWidth = 0.1f * u; cv.drawPath(path, strokeP); strokeP.pathEffect = null
                }
                "dragon" -> {
                    path.reset(); path.moveTo(-0.1f * u, 0.42f * u); path.quadTo(-0.38f * u, (0.48f + wagS) * u, -0.42f * u, (0.3f + wagS) * u)
                    strokePath(0.1f * u + out * 2, sp.line); strokePath(0.1f * u, sp.body)
                    tri(-0.38f, 0.32f + wagS, -0.5f, 0.22f + wagS, -0.44f, 0.38f + wagS); fillOut(sp.accent)
                    cv.save(); cv.translate(-0.1f * u, 0.18f * u); cv.rotate((-0.5f + sin(t * 6f) * 0.25f) * 180f / PI.toFloat())
                    path.reset(); path.moveTo(0f, 0f); path.quadTo(-0.2f * u, -0.22f * u, -0.34f * u, -0.04f * u); path.quadTo(-0.2f * u, 0f, -0.12f * u, 0.1f * u); path.close(); fillOut(c("#F4A6C8")); cv.restore()
                }
                "dino" -> {
                    path.reset(); path.moveTo(-0.1f * u, 0.4f * u); path.quadTo(-0.38f * u, 0.5f * u, -0.46f * u, (0.3f + wagS) * u)
                    strokePath(0.13f * u + out * 2, sp.line); strokePath(0.13f * u, sp.body)
                    for (p2 in arrayOf(floatArrayOf(-0.2f, 0.44f), floatArrayOf(-0.32f, 0.42f), floatArrayOf(-0.4f, 0.34f))) { tri(p2[0] - 0.03f, p2[1], p2[0] - 0.01f, p2[1] - 0.07f, p2[0] + 0.03f, p2[1] - 0.01f); fillOut(sp.accent, out * 0.8f) }
                }
                "bunny" -> { ell(-0.2f, 0.4f, 0.07f, 0.07f); fillOut(Color.WHITE) }
                "astronaut" -> { rrect(-0.27f, 0.1f, 0.2f, 0.3f, 0.06f); fillOut(c("#C9D3E3")) }
            }
            sideLimbs.draw(cv, -0.05f * u, 0.43f * u, st.legF, 0.125f * u, 0.115f * u, SideView.shade(foot, 0.82f), false, sp.line, out, st.liftF * u)
            sideLimbs.draw(cv, -0.02f * u, 0.22f * u, st.armF, 0.17f * u, 0.1f * u, SideView.shade(limbC, 0.82f), true, sp.line, out, 0f)

            // body
            ell(0f, 0.27f, 0.18f, 0.21f); fillOut(sp.body)
            cv.save(); ell(0f, 0.27f, 0.18f, 0.21f); cv.clipPath(path)
            fillP.shader = RadialGradient(-0.05f * u, 0.15f * u, 0.24f * u, intArrayOf(Color.argb(90, 255, 255, 255), Color.argb(26, 0, 0, 0)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(-0.3f * u, 0f, 0.3f * u, 0.6f * u, fillP); fillP.shader = null; cv.restore()
            when (kid) {
                "penguin" -> { ell(0.06f, 0.3f, 0.1f, 0.17f); fillPath(Color.WHITE) }
                "dragon", "dino" -> { ell(0.06f, 0.3f, 0.09f, 0.15f); fillPath(sp.belly) }
                "cat", "bunny" -> { ell(0.07f, 0.31f, 0.08f, 0.13f); fillPath(sp.belly) }
                "robot" -> { rrect(0f, 0.2f, 0.15f, 0.15f, 0.04f); fillPath(sp.belly); strokePath(out * 0.7f); ell(0.075f, 0.275f, 0.03f, 0.03f); fillPath(sp.accent) }
                "astronaut" -> { rrect(0.02f, 0.2f, 0.13f, 0.14f, 0.03f); fillPath(c("#8FA6C9")); strokePath(out * 0.7f); line(-0.17f, 0.4f, 0.17f, 0.4f, 0.05f * u, sp.accent) }
            }

            // head parts behind the head
            when (kid) {
                "cat" -> for (dx in floatArrayOf(0.1f, -0.1f)) {
                    tri(cx + dx - 0.12f, -0.3f, cx + dx - 0.04f, -0.62f, cx + dx + 0.12f, -0.4f); fillOut(if (dx > 0) SideView.shade(sp.body, 0.9f) else sp.body)
                    if (dx < 0) { tri(cx + dx - 0.07f, -0.34f, cx + dx - 0.03f, -0.54f, cx + dx + 0.06f, -0.41f); fillPath(sp.accent) }
                }
                "panda" -> { ell(cx + 0.12f, -0.45f, 0.095f, 0.095f); fillOut(c("#1C1C26")); ell(cx - 0.1f, -0.43f, 0.105f, 0.105f); fillOut(c("#2E2E3A")) }
                "bunny" -> for (e in arrayOf(floatArrayOf(0.06f, -0.55f, 0.92f), floatArrayOf(-0.04f, -0.75f, 1f))) {
                    cv.save(); cv.translate((cx + e[0]) * u, -0.42f * u); cv.rotate(e[1] * 180f / PI.toFloat())
                    rect.set(-0.075f * u, (-0.13f - 0.17f) * u, 0.075f * u, (-0.13f + 0.17f) * u); path.reset(); path.addOval(rect, Path.Direction.CW); fillOut(SideView.shade(sp.body, e[2]))
                    rect.set(-0.035f * u, (-0.12f - 0.12f) * u, 0.035f * u, (-0.12f + 0.12f) * u); path.reset(); path.addOval(rect, Path.Direction.CW); fillPath(sp.accent)
                    cv.restore()
                }
                "dragon" -> { tri(cx + 0.02f, -0.38f, cx + 0.04f, -0.62f, cx + 0.16f, -0.42f); fillOut(c("#EFD79A")); tri(cx - 0.12f, -0.36f, cx - 0.1f, -0.6f, cx + 0.02f, -0.4f); fillOut(c("#FFE3A6")) }
                "dino" -> for (x in floatArrayOf(-0.14f, 0.02f, 0.18f)) { tri(cx + x - 0.06f, -0.4f, cx + x, -0.55f, cx + x + 0.06f, -0.4f); fillOut(sp.accent) }
                "robot" -> { line(cx, -0.4f, cx, -0.56f, 0.032f * u, sp.line); ell(cx, -0.59f, 0.04f, 0.04f); fillOut(c("#FF6B6B")) }
                "astronaut" -> { ell(cx, cyH, rH + 0.035f, rH + 0.035f); fillOut(c("#E3EAF5")) }
            }
            // head
            fun headShape() { if (kid == "robot") rrect(cx - 0.3f, -0.43f, 0.62f, 0.5f, 0.17f) else ell(cx, cyH, rH, rH) }
            headShape(); fillOut(sp.body)
            cv.save(); headShape(); cv.clipPath(path)
            fillP.shader = RadialGradient((cx - 0.1f) * u, -0.26f * u, rH * u * 1.2f, intArrayOf(Color.argb(115, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(30, 0, 0, 0)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(-0.4f * u, -0.5f * u, 0.5f * u, 0.3f * u, fillP); fillP.shader = null
            if (kid == "cat") for (x in floatArrayOf(-0.04f, 0.03f, 0.1f)) line(cx + x, -0.46f, cx + x, -0.38f, 0.03f * u, c("#E8C9A3"))
            if (kid == "penguin") { ell(cx + 0.12f, -0.07f, 0.17f, 0.2f); fillPath(Color.WHITE) }
            cv.restore()
            headShape(); strokePath(out)

            // face: near eye at the front, far eye half hidden at the edge
            val ex = if (kid == "astronaut") cx + 0.2f else cx + 0.12f; val ey = cyH + 0.04f
            when (kid) {
                "panda" -> { ell(ex, ey, 0.085f, 0.1f, 0.3f); fillPath(c("#2E2E3A")) }
                "robot" -> { rrect(cx - 0.02f, -0.35f, 0.32f, 0.34f, 0.12f); fillPath(c("#1F2A44")); strokePath(out * 0.8f) }
                "astronaut" -> {
                    ell(cx + 0.1f, cyH + 0.01f, 0.21f, 0.23f)
                    fillP.shader = LinearGradient(0f, (cyH - 0.2f) * u, 0f, (cyH + 0.25f) * u, c("#3C4F86"), c("#1A2447"), Shader.TileMode.CLAMP); cv.drawPath(path, fillP); fillP.shader = null; strokePath(out)
                }
                "dragon" -> { ell(cx + 0.3f, -0.04f, 0.085f, 0.065f); fillPath(c("#B6F0D2")); strokePath(out * 0.8f); ell(cx + 0.34f, -0.06f, 0.01f, 0.012f); fillPath(sp.line) }
                "dino" -> { ell(cx + 0.3f, -0.03f, 0.1f, 0.075f); fillPath(c("#D6F3A4")); strokePath(out * 0.8f); ell(cx + 0.35f, -0.05f, 0.01f, 0.013f); fillPath(sp.line) }
            }
            fun eye(x: Float, w: Float, h: Float, clipHead: Boolean) {
                cv.save(); if (clipHead) { headShape(); cv.clipPath(path) }
                ell(x, ey, w, h); fillPath(sp.eye)
                ell(x - 0.02f * (w / 0.07f), ey - 0.03f * (h / 0.092f), 0.026f * (w / 0.07f), 0.03f * (h / 0.092f)); fillPath(Color.WHITE)
                ell(x + 0.022f * (w / 0.07f), ey + 0.03f * (h / 0.092f), 0.012f, 0.013f); fillPath(Color.WHITE); cv.restore()
            }
            if (blink) { path.reset(); path.moveTo((ex - 0.055f) * u, ey * u); path.quadTo(ex * u, (ey + 0.05f) * u, (ex + 0.055f) * u, ey * u); strokePath(0.028f * u, sp.eye) }
            else { eye(ex + 0.15f, 0.045f, 0.075f, true); eye(ex, 0.07f, 0.092f, false) }
            if (kid != "robot") { ell(ex + 0.06f, ey + 0.08f, 0.05f, 0.032f); fillPath(Color.argb(140, 255, 140, 165)) }
            val nx = cx + rH - 0.005f; val ny = ey + 0.07f
            if (kid == "cat" || kid == "bunny") { tri(nx - 0.02f, ny - 0.035f, nx + 0.03f, ny - 0.012f, nx - 0.02f, ny + 0.01f); fillPath(sp.accent); strokePath(0.012f * u) }
            if (kid == "panda") { ell(nx - 0.01f, ny - 0.02f, 0.032f, 0.026f); fillPath(c("#2E2E3A")) }
            if (kid == "penguin") { tri(nx - 0.04f, ey, nx - 0.04f, ey + 0.1f, nx + 0.1f, ey + 0.05f); fillOut(sp.accent, out * 0.8f) }
            if (kid != "penguin") {
                val mc = when (kid) { "robot" -> sp.eye; "astronaut" -> Color.WHITE; else -> sp.line }
                path.reset(); path.moveTo((nx - 0.06f) * u, (ny + 0.045f) * u); path.quadTo((nx - 0.03f) * u, (ny + 0.085f) * u, nx * u, (ny + 0.045f) * u); strokePath(0.02f * u, mc)
            }
            if (kid == "cat") for (dy in floatArrayOf(-0.012f, 0.018f)) line(nx - 0.04f, ny + dy, nx + 0.11f, ny - 0.01f + dy * 2.2f, 0.011f * u, Color.argb(140, 107, 74, 74))
            if (kid == "astronaut") {
                cv.save(); ell(cx + 0.1f, cyH + 0.01f, 0.21f, 0.23f); cv.clipPath(path)
                rect.set((cx - 0.11f) * u, (cyH - 0.14f) * u, (cx + 0.07f) * u, (cyH - 0.06f) * u); path.reset(); path.addOval(rect, Path.Direction.CW)
                fillP.color = Color.argb(72, 255, 255, 255); cv.drawPath(path, fillP); cv.restore()
            }
            sideLimbs.draw(cv, 0.05f * u, 0.43f * u, st.legN, 0.125f * u, 0.115f * u, foot, false, sp.line, out, st.liftN * u)
            sideLimbs.draw(cv, 0.02f * u, 0.22f * u, st.armN, 0.17f * u, 0.1f * u, limbC, true, sp.line, out, 0f)
        }
        val (isSide, sxTurn) = SideView.of(sm.previous, sm.current, sm.blend)
        if (sxTurn < 1f) cv.scale(sxTurn, 1f)
        if (isSide) { side(); cv.restore(); return }

        // ---- behind the body ----
        when (kid) {
            "cat" -> {
                path.reset(); path.moveTo(0.12f * u, 0.4f * u); path.cubicTo(0.36f * u, 0.42f * u, 0.42f * u, (0.2f + wag) * u, 0.3f * u, (0.08f + wag) * u)
                strokePath(0.1f * u + out * 2, sp.line); strokePath(0.1f * u, sp.body)
                strokeP.pathEffect = DashPathEffect(floatArrayOf(0.035f * u, 0.06f * u), 0f); strokeP.color = c("#E8C9A3"); strokeP.strokeWidth = 0.1f * u; cv.drawPath(path, strokeP); strokeP.pathEffect = null
            }
            "dragon" -> {
                for (side in intArrayOf(-1, 1)) {
                    cv.save(); cv.translate(side * 0.14f * u, 0.2f * u); cv.rotate((side * (0.5f + flap)) * 180f / PI.toFloat())
                    path.reset(); path.moveTo(0f, 0f); path.quadTo(side * 0.3f * u, -0.12f * u, side * 0.34f * u, 0.1f * u)
                    path.quadTo(side * 0.2f * u, 0.04f * u, side * 0.14f * u, 0.12f * u); path.quadTo(side * 0.08f * u, 0.06f * u, 0f, 0.1f * u); path.close()
                    fillOut(c("#F4A6C8")); cv.restore()
                }
                path.reset(); path.moveTo(0.1f * u, 0.42f * u); path.quadTo(0.36f * u, (0.46f + wag) * u, 0.38f * u, (0.28f + wag) * u)
                strokePath(0.1f * u + out * 2, sp.line); strokePath(0.1f * u, sp.body)
                tri(0.34f, 0.3f + wag, 0.46f, 0.22f + wag, 0.4f, 0.36f + wag); fillOut(sp.accent)
            }
            "dino" -> {
                path.reset(); path.moveTo(0.1f * u, 0.4f * u); path.quadTo(0.36f * u, 0.5f * u, 0.42f * u, (0.3f + wag) * u)
                strokePath(0.13f * u + out * 2, sp.line); strokePath(0.13f * u, sp.body)
                for (p in arrayOf(floatArrayOf(0.2f, 0.46f), floatArrayOf(0.3f, 0.42f), floatArrayOf(0.37f, 0.34f))) { tri(p[0] - 0.03f, p[1], p[0], p[1] - 0.07f, p[0] + 0.03f, p[1]); fillOut(sp.accent, out * 0.8f) }
            }
            "bunny" -> { ell(0.2f, 0.42f, 0.07f, 0.07f); fillOut(Color.WHITE) }
            "astronaut" -> { rrect(-0.2f, 0.1f, 0.4f, 0.3f, 0.08f); fillOut(c("#C9D3E3")) }
        }

        // ---- legs & arms ----
        val foot = when (kid) { "penguin" -> c("#FFB347"); "panda" -> c("#2E2E3A"); "astronaut" -> c("#FF9E4A"); else -> sp.limb }
        for (d in intArrayOf(-1, 1)) limb(d * 0.09f, 0.4f, if (d < 0) pose.legL else pose.legR, 0.1f, d, 0.115f, foot, false)
        val armC = if (kid == "penguin") sp.body else sp.limb
        for (d in intArrayOf(-1, 1)) limb(d * 0.17f, 0.22f, if (d < 0) pose.armL else pose.armR, 0.15f, d, 0.1f, armC, true)

        // ---- torso ----
        ell(0f, 0.27f, 0.2f, 0.21f); fillOut(sp.body)
        cv.save(); ell(0f, 0.27f, 0.2f, 0.21f); cv.clipPath(path)
        fillP.shader = RadialGradient(-0.07f * u, 0.15f * u, 0.24f * u, intArrayOf(Color.argb(90, 255, 255, 255), Color.argb(26, 0, 0, 0)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(-0.3f * u, 0f, 0.3f * u, 0.6f * u, fillP); fillP.shader = null
        cv.restore()
        when (kid) {
            "penguin" -> { ell(0f, 0.3f, 0.14f, 0.17f); fillPath(sp.belly) }
            "dragon", "dino" -> {
                ell(0f, 0.3f, 0.12f, 0.15f); fillPath(sp.belly)
                for (y in floatArrayOf(0.22f, 0.28f, 0.34f, 0.4f)) { path.reset(); path.moveTo(-0.09f * u, y * u); path.quadTo(0f, (y + 0.025f) * u, 0.09f * u, y * u); strokePath(0.012f * u, sp.shade) }
            }
            "cat", "bunny" -> { ell(0f, 0.31f, 0.11f, 0.13f); fillPath(sp.belly) }
            "robot" -> {
                rrect(-0.1f, 0.2f, 0.2f, 0.15f, 0.04f); fillPath(sp.belly); strokePath(out * 0.7f)
                ell(0f, 0.275f, 0.06f, 0.06f); fillP.color = Color.argb(70, 53, 224, 255); cv.drawPath(path, fillP)
                ell(0f, 0.275f, 0.035f, 0.035f); fillPath(sp.accent)
            }
            "astronaut" -> {
                rrect(-0.1f, 0.2f, 0.2f, 0.14f, 0.03f); fillPath(c("#8FA6C9")); strokePath(out * 0.7f)
                val cols = intArrayOf(c("#FF5A5F"), c("#FFD166"), c("#4ADE80")); val xs = floatArrayOf(-0.05f, 0f, 0.05f)
                for (i in 0..2) { ell(xs[i], 0.27f, 0.017f, 0.017f); fillPath(cols[i]) }
                line(-0.2f, 0.4f, 0.2f, 0.4f, 0.05f * u, sp.accent)
            }
        }

        // ---- ears / head parts behind head ----
        val cy = -0.14f; val r = 0.33f
        when (kid) {
            "cat" -> for (d in intArrayOf(-1, 1)) {
                tri(d * 0.31f, -0.28f, d * 0.27f, -0.6f - earWig * d, d * 0.07f, -0.43f); fillOut(sp.body)
                tri(d * 0.27f, -0.33f, d * 0.25f, -0.53f, d * 0.13f, -0.42f); fillPath(sp.accent)
            }
            "panda" -> for (d in intArrayOf(-1, 1)) { ell(d * 0.25f, -0.42f, 0.11f, 0.11f); fillOut(c("#2E2E3A")) }
            "bunny" -> for (d in intArrayOf(-1, 1)) {
                cv.save(); cv.translate(d * 0.14f * u, -0.46f * u); cv.rotate((d * (0.12f + earWig)) * 180f / PI.toFloat())
                // drawn in a local frame centred on the ear base, so build the shapes manually in u-units
                rect.set(-0.08f * u, (-0.11f - 0.16f) * u, 0.08f * u, (-0.11f + 0.16f) * u); path.reset(); path.addOval(rect, Path.Direction.CW); fillOut(sp.body)
                rect.set(-0.04f * u, (-0.1f - 0.12f) * u, 0.04f * u, (-0.1f + 0.12f) * u); path.reset(); path.addOval(rect, Path.Direction.CW); fillPath(sp.accent)
                cv.restore()
            }
            "dragon" -> for (d in intArrayOf(-1, 1)) { tri(d * 0.2f, -0.38f, d * 0.26f, -0.6f, d * 0.1f, -0.44f); fillOut(c("#FFE3A6")) }
            "dino" -> for (x in floatArrayOf(-0.16f, 0f, 0.16f)) { tri(x - 0.06f, -0.42f, x, if (x == 0f) -0.6f else -0.57f, x + 0.06f, -0.42f); fillOut(sp.accent) }
            "robot" -> {
                line(0f, -0.38f, 0f, -0.55f, 0.032f * u, sp.line)
                val pulse = 0.03f + sin(t * 5f) * 0.02f
                ell(0f, -0.58f, 0.04f + pulse, 0.04f + pulse); fillP.color = Color.argb(70, 255, 107, 107); cv.drawPath(path, fillP)
                ell(0f, -0.58f, 0.04f, 0.04f); fillOut(c("#FF6B6B"))
                for (d in intArrayOf(-1, 1)) { ell(d * 0.33f, -0.13f, 0.04f, 0.07f); fillOut(c("#9FB6D1")) }
            }
            "astronaut" -> { ell(0f, cy, r + 0.035f, r + 0.035f); fillOut(c("#E3EAF5")) }
        }

        // ---- head ----
        fun headShape() { if (kid == "robot") rrect(-0.32f, -0.43f, 0.64f, 0.5f, 0.17f) else ell(0f, cy, r, r) }
        headShape(); fillOut(sp.body)
        cv.save(); headShape(); cv.clipPath(path)
        fillP.shader = RadialGradient(-0.1f * u, -0.26f * u, r * u * 1.2f, intArrayOf(Color.argb(115, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(30, 0, 0, 0)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(-0.4f * u, -0.5f * u, 0.4f * u, 0.3f * u, fillP); fillP.shader = null
        when (kid) {
            "cat" -> for (x in floatArrayOf(-0.07f, 0f, 0.07f)) line(x, -0.46f, x, -0.37f + (if (x == 0f) 0.05f else 0f), 0.03f * u, c("#E8C9A3"))
            "penguin" -> { fillP.color = Color.WHITE; for (p in arrayOf(floatArrayOf(-0.1f, -0.06f, 0.15f, 0.17f), floatArrayOf(0.1f, -0.06f, 0.15f, 0.17f), floatArrayOf(0f, -0.02f, 0.15f, 0.15f))) { ell(p[0], p[1], p[2], p[3]); cv.drawPath(path, fillP) } }
            "dino" -> for (p in arrayOf(floatArrayOf(-0.2f, -0.3f, 0.03f), floatArrayOf(0.2f, -0.26f, 0.025f), floatArrayOf(0.12f, -0.38f, 0.02f))) { ell(p[0], p[1], p[2], p[2]); fillPath(sp.shade) }
        }
        cv.restore()
        headShape(); strokePath(out)

        // ---- face ----
        val ey = cy + 0.035f
        when (kid) {
            "panda" -> for (d in intArrayOf(-1, 1)) { ell(d * 0.14f, ey - 0.005f, 0.085f, 0.1f, d * -0.45f); fillPath(c("#2E2E3A")) }
            "robot" -> { rrect(-0.27f, -0.34f, 0.54f, 0.34f, 0.13f); fillPath(c("#1F2A44")); strokePath(out * 0.8f) }
            "astronaut" -> {
                ell(0f, cy + 0.01f, 0.26f, 0.23f)
                fillP.shader = LinearGradient(0f, (cy - 0.2f) * u, 0f, (cy + 0.25f) * u, c("#3C4F86"), c("#1A2447"), Shader.TileMode.CLAMP); cv.drawPath(path, fillP); fillP.shader = null
                strokePath(out)
            }
            "dragon" -> { ell(0f, 0f, 0.1f, 0.07f); fillPath(c("#B6F0D2")); for (d in intArrayOf(-1, 1)) { ell(d * 0.035f, -0.015f, 0.01f, 0.012f); fillPath(sp.line) } }
            "dino" -> { ell(0f, -0.005f, 0.12f, 0.08f); fillPath(c("#D6F3A4")); for (d in intArrayOf(-1, 1)) { ell(d * 0.045f, -0.02f, 0.01f, 0.013f); fillPath(sp.line) } }
        }
        val eyeX = when (kid) { "robot" -> 0.125f; "astronaut" -> 0.11f; else -> 0.14f }
        val ew = if (kid == "robot") 0.06f else 0.07f; val eh = if (kid == "robot") 0.075f else 0.092f
        val inkC = when (kid) { "robot" -> sp.eye; "astronaut" -> Color.WHITE; else -> sp.line }
        for (d in intArrayOf(-1, 1)) {
            val x = d * eyeX; val k = if (blink) 2 else pose.eye.toInt()
            if (kid == "robot" && k != 1 && k != 2) { ell(x, ey, ew * 1.5f, eh * 1.4f); fillP.color = Color.argb(56, 53, 224, 255); cv.drawPath(path, fillP) }
            if (k == 1) { path.reset(); path.moveTo((x - 0.06f) * u, (ey + 0.03f) * u); path.quadTo(x * u, (ey - 0.07f) * u, (x + 0.06f) * u, (ey + 0.03f) * u); strokePath(0.03f * u, sp.eye) }
            else if (k == 2 || (k == 9 && d == 1)) { path.reset(); path.moveTo((x - 0.055f) * u, (ey - 0.005f) * u); path.quadTo(x * u, (ey + 0.05f) * u, (x + 0.055f) * u, (ey - 0.005f) * u); strokePath(0.028f * u, sp.eye) }
            else if (k == 10 || k == 11) {
                ell(x, ey, 0.075f, 0.085f); fillPath(Color.WHITE); strokePath(out * 0.8f)
                if (k == 10) {
                    path.reset(); var a2 = 0f; var first = true
                    while (a2 < 12f) { val rr = a2 / 12f * 0.062f * u; val th = a2 + t * 6f; val px = x * u + cos(th) * rr; val py = ey * u + sin(th) * rr; if (first) { path.moveTo(px, py); first = false } else path.lineTo(px, py); a2 += 0.3f }
                    strokePath(0.014f * u, c("#2A2A33"))
                } else { ell(x + sin(t * 40f) * 0.008f, ey, 0.018f, 0.02f); fillPath(c("#2A2A33")) }
            } else {
                val big = when (k) { 4 -> 1.15f; 8 -> 1.22f; 13 -> 1.18f; else -> 1f }; val sq = if (k == 5) 0.78f else 1f
                ell(x, ey, ew * big, eh * big * sq); fillPath(sp.eye)
                if (k == 3) {
                    cv.save(); ell(x, ey, ew, eh); cv.clipPath(path)
                    fillP.color = if (kid == "robot") c("#1F2A44") else sp.body; cv.drawRect((x - 0.1f) * u, (ey - 0.12f) * u, (x + 0.1f) * u, ey * u, fillP); cv.restore()
                }
                val hs = if (k == 13) 1.25f else 1f
                ell(x - 0.022f, ey - 0.03f, 0.026f * hs, 0.03f * hs); fillPath(Color.WHITE)
                ell(x + 0.025f, ey + 0.032f, 0.012f, 0.013f); fillPath(Color.WHITE)
                if (k == 13) { ell(x + 0.035f, ey - 0.012f, 0.009f, 0.009f); fillPath(Color.WHITE) }
                if (k == 6) { ell(x - 0.022f, ey - 0.03f, 0.032f, 0.036f); fillPath(Color.WHITE) }
            }
            if (pose.brow != 0f) {
                val kb = pose.brow.toInt()
                val oy = when (kb) { 1 -> -0.125f; 2 -> -0.085f; else -> -0.145f }; val iy = when (kb) { 1 -> -0.075f; 2 -> -0.135f; else -> -0.145f }
                line(x + d * 0.07f, ey + oy, x - d * 0.06f, ey + iy, 0.026f * u, inkC)
            }
        }
        if (kid != "robot") {
            val cheek = if (kid == "astronaut") Color.argb(90, 255, 150, 170) else Color.argb(if (pose.eye.toInt() == 13) 204 else 140, 255, 140, 165)
            for (d in intArrayOf(-1, 1)) { ell(d * (when (kid) { "astronaut" -> 0.19f; "panda" -> 0.235f; else -> 0.22f }), ey + 0.075f, 0.05f, 0.032f); fillPath(cheek) }
        }

        // nose + mouth
        val my = ey + 0.09f; val m = pose.mouth.toInt()
        if (kid == "cat" || kid == "bunny") { tri(-0.022f, my - 0.035f, 0.022f, my - 0.035f, 0f, my - 0.012f); fillPath(sp.accent); strokePath(0.012f * u) }
        if (kid == "panda") { ell(0f, my - 0.025f, 0.03f, 0.02f); fillPath(c("#2E2E3A")) }
        if (kid == "penguin") { tri(-0.045f, my - 0.04f, 0.045f, my - 0.04f, 0f, my + 0.025f); fillOut(sp.accent, out * 0.8f) }
        if (kid != "penguin") {
            val dark = c("#5A2F3A"); val light = kid == "robot" || kid == "astronaut"
            fun omega() { path.reset(); path.moveTo(-0.045f * u, (my - 0.005f) * u); path.quadTo(-0.022f * u, (my + 0.04f) * u, 0f, (my - 0.005f) * u); path.quadTo(0.022f * u, (my + 0.04f) * u, 0.045f * u, (my - 0.005f) * u); strokePath(0.02f * u, inkC) }
            when {
                m == 1 -> { ell(0f, my + 0.01f, 0.03f, 0.035f); if (!light) fillPath(dark); strokePath(0.02f * u, inkC) }
                m == 2 -> line(-0.03f, my + 0.005f, 0.03f, my + 0.005f, 0.02f * u, inkC)
                m == 3 -> { path.reset(); path.moveTo(-0.045f * u, (my + 0.025f) * u); path.quadTo(0f, (my - 0.025f) * u, 0.045f * u, (my + 0.025f) * u); strokePath(0.02f * u, inkC) }
                m == 4 -> {
                    path.reset(); path.moveTo(-0.06f * u, (my - 0.01f) * u); path.quadTo(0f, (my + 0.1f) * u, 0.06f * u, (my - 0.01f) * u); path.close()
                    fillPath(if (light) Color.argb(230, 255, 255, 255) else dark)
                    if (!light) { ell(0f, my + 0.045f, 0.03f, 0.018f); fillPath(c("#FF8FA5")) }
                }
                m == 5 -> { rrect(-0.055f, my - 0.005f, 0.11f, 0.045f, 0.012f); fillPath(Color.WHITE); strokePath(0.02f * u, inkC); for (x in floatArrayOf(-0.02f, 0.02f)) line(x, my - 0.005f, x, my + 0.04f, 0.008f * u, inkC) }
                m == 6 -> { ell(0f, my + 0.01f, 0.02f, 0.03f); fillPath(if (light) Color.argb(230, 255, 255, 255) else dark) }
                m == 7 -> { path.reset(); for (i in 0..8) { val x = (-0.06f + i * 0.015f) * u; val y = (my + 0.01f + sin(i * 1.4f + t * 20f) * 0.012f) * u; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }; strokePath(0.02f * u, inkC) }
                m == 8 || kid == "cat" || kid == "bunny" -> omega()
                else -> { path.reset(); path.moveTo(-0.045f * u, my * u); path.quadTo(0f, (my + 0.05f) * u, 0.045f * u, my * u); strokePath(0.02f * u, inkC) }
            }
        }
        if (kid == "cat") for (d in intArrayOf(-1, 1)) for (dy in floatArrayOf(-0.012f, 0.018f)) line(d * 0.25f, ey + 0.07f + dy, d * 0.37f, ey + 0.06f + dy * 2.2f, 0.011f * u, Color.argb(140, 107, 74, 74))
        if (kid == "bunny" && (state == "HAPPY" || state == "CELEBRATING" || state == "WAVING")) { rrect(-0.025f, my + 0.02f, 0.05f, 0.04f, 0.01f); fillPath(Color.WHITE); strokePath(out * 0.6f) }
        if (kid == "astronaut") { // visor glint
            cv.save(); ell(0f, cy + 0.01f, 0.26f, 0.23f); cv.clipPath(path)
            rect.set(-0.2f * u, (cy - 0.145f) * u, 0f, (cy - 0.055f) * u); path.reset(); path.addOval(rect, Path.Direction.CW)
            fillP.color = Color.argb(72, 255, 255, 255); cv.drawPath(path, fillP); cv.restore()
        }
        fx.draw(cv, u, state, t, cy * u, r * u)
        if (state == "SLEEPING") { textP.color = sp.line; textP.textSize = 0.14f * u; textP.isFakeBoldText = true; cv.drawText("z", 0.3f * u, -0.45f * u, textP) }
        cv.restore()
    }
}
