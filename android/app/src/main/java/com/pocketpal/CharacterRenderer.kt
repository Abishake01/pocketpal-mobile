package com.pocketpal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.pocketpal.character.CharState
import com.pocketpal.character.CharacterSimulation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural vector renderer for the chibi web-slinger. NOT a sprite asset: every pose is computed from the simulation
 * state, so each animation state has its own limb configuration (arms/legs/eyes/mouth), and poses cross-fade using the
 * state machine's blend value. The art is original code-drawn artwork; user-supplied sprite packs can replace it through
 * the character manifest (loader not implemented yet — see docs).
 */
class CharacterRenderer : CharRenderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val oval = RectF()
    private val red = Color.parseColor("#D9363E")
    private val red2 = Color.parseColor("#A8222B")
    private val blue = Color.parseColor("#2459B8")
    private val ink = Color.parseColor("#14141F")

    /** Draw the character centred in a [w] x [w] box. Rotation / facing come from [sim]; [t] is animation time in seconds. */
    override fun draw(c: Canvas, w: Float, sim: CharacterSimulation, t: Float) {
        val sm = sim.sm
        val pose = poseFor(sm.previous, t).lerp(poseFor(sm.current, t), sm.blend)
        val u = w * 0.85f
        c.save()
        c.translate(w / 2f, w / 2f + 0.02f * u)
        c.rotate(sim.rotation)
        c.scale(sim.facing.toFloat(), 1f)
        c.translate(0f, pose.bob * u)
        c.rotate(pose.tilt)
        c.scale(1f, pose.squash)
        stroke.strokeCap = Paint.Cap.ROUND; stroke.strokeJoin = Paint.Join.ROUND
        val (side, sxTurn) = SideView.of(sm.previous, sm.current, sm.blend)
        if (sxTurn < 1f) c.scale(sxTurn, 1f)
        if (side) { drawSide(c, u, t); c.restore(); return }

        val crouch = when { sm.current == CharState.SUPERHERO_LANDING -> if (sm.previous == CharState.SUPERHERO_LANDING) 1f else sm.blend; sm.previous == CharState.SUPERHERO_LANDING -> 1f - sm.blend; else -> 0f }
        if (crouch >= 0.5f) crouchLegs(c, u)
        else for (s in intArrayOf(-1, 1)) limb(c, s * 0.085f * u, 0.36f * u, if (s < 0) pose.legL else pose.legR, 0.2f * u, s, blue, 0.1f * u, u, false)
        for (s in intArrayOf(-1, 1)) limb(c, s * 0.19f * u, 0.17f * u, if (s < 0) pose.armL else pose.armR, 0.26f * u, s, red, 0.085f * u, u, true)
        torso(c, u)
        head(c, u, pose, t)
        fx.draw(c, u, sm.current.name, t, -0.15f * u, 0.31f * u)
        c.restore()
    }

    private fun outline(c: Canvas, u: Float, p: Path, color: Int) {
        fill.shader = null; fill.style = Paint.Style.FILL; fill.color = color; c.drawPath(p, fill)
        stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.028f * u; c.drawPath(p, stroke)
    }

    private fun torsoPath(u: Float): Path = Path().apply {
        moveTo(-0.19f * u, 0.12f * u); quadTo(0f, 0.07f * u, 0.19f * u, 0.12f * u)
        lineTo(0.14f * u, 0.42f * u); quadTo(0f, 0.46f * u, -0.14f * u, 0.42f * u); close()
    }

    private fun torso(c: Canvas, u: Float) {
        val p = torsoPath(u)
        fill.shader = null; fill.style = Paint.Style.FILL; fill.color = red; c.drawPath(p, fill)
        c.save(); c.clipPath(p)
        fill.color = blue
        c.drawRect(-0.3f * u, 0.30f * u, 0.3f * u, 0.5f * u, fill)
        c.drawRect(-0.3f * u, 0.1f * u, -0.17f * u, 0.5f * u, fill); c.drawRect(0.17f * u, 0.1f * u, 0.3f * u, 0.5f * u, fill)
        stroke.style = Paint.Style.STROKE; stroke.color = red2; stroke.strokeWidth = 0.012f * u
        for (x in floatArrayOf(-0.07f, 0f, 0.07f)) c.drawLine(x * u, 0.08f * u, x * 1.6f * u, 0.46f * u, stroke)
        oval.set(-0.2f * u, -0.14f * u, 0.2f * u, 0.26f * u); c.drawArc(oval, 11f, 158f, false, stroke)
        c.restore()
        stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.028f * u; c.drawPath(p, stroke)
        // spider emblem
        fill.color = ink; stroke.strokeWidth = 0.014f * u
        oval.set(-0.026f * u, 0.175f * u, 0.026f * u, 0.255f * u); c.drawOval(oval, fill)
        c.drawCircle(0f, 0.17f * u, 0.016f * u, fill)
        val legs = arrayOf(floatArrayOf(0.06f, -0.035f), floatArrayOf(0.075f, 0f), floatArrayOf(0.07f, 0.04f), floatArrayOf(0.05f, 0.075f))
        for (s in intArrayOf(-1, 1)) for (l in legs) c.drawLine(s * 0.015f * u, 0.21f * u, s * l[0] * u, 0.21f * u + l[1] * u, stroke)
    }

    private val fx = Fx()

    private fun head(c: Canvas, u: Float, pose: Pose, t: Float) {
        val cy = -0.15f * u; val r = 0.31f * u
        fill.shader = null; fill.style = Paint.Style.FILL; fill.color = red; c.drawCircle(0f, cy, r, fill)
        c.save()
        path.reset(); path.addCircle(0f, cy, r, Path.Direction.CW); c.clipPath(path)
        fill.shader = RadialGradient(-0.08f * u, cy - 0.1f * u, r * 1.4f,
            intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(72, 90, 0, 10)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(-r, cy - r, r, cy + r, fill); fill.shader = null
        stroke.style = Paint.Style.STROKE; stroke.color = red2; stroke.strokeWidth = 0.011f * u
        for (i in -3..3) { path.reset(); path.moveTo(0f, cy - r); path.quadTo(i * 0.12f * u, cy, i * 0.17f * u, cy + r); c.drawPath(path, stroke) }
        for (k in floatArrayOf(0.45f, 0.75f)) { oval.set(-r * k * 1.05f, cy - r * 0.2f - r * k, r * k * 1.05f, cy - r * 0.2f + r * k); c.drawArc(oval, 9f, 162f, false, stroke) }
        c.restore()
        stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.028f * u; c.drawCircle(0f, cy, r, stroke)
        eyes(c, u, pose, cy, t)
    }

    private fun lens(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, rotDeg: Float, u: Float) {
        c.save(); c.translate(x, y); c.rotate(rotDeg)
        oval.set(-rx, -ry, rx, ry)
        fill.shader = null; fill.style = Paint.Style.FILL; fill.color = Color.WHITE; c.drawOval(oval, fill)
        stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.024f * u; c.drawOval(oval, stroke)
        c.restore()
    }

    private fun spiral(c: Canvas, x: Float, y: Float, r: Float, t: Float) {
        path.reset(); var a = 0f; var first = true
        while (a < 12.5f) { val rr = a / 12.5f * r; val th = a + t * 6f; val px = x + cos(th) * rr; val py = y + sin(th) * rr; if (first) { path.moveTo(px, py); first = false } else path.lineTo(px, py); a += 0.3f }
        stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = r * 0.28f; c.drawPath(path, stroke)
    }

    private fun eyes(c: Canvas, u: Float, p: Pose, cy: Float, t: Float) {
        val ey = cy + 0.03f * u; val ex = 0.125f * u; val kind = p.eye.toInt()
        for (s in intArrayOf(-1, 1)) {
            val x = s * ex; var slant = 0.38f; var rx = 0.122f; var ry = 0.082f
            when (kind) {
                5 -> { slant = 0.62f; ry = 0.066f }
                6 -> { slant = -0.3f; ry = 0.088f }
                8, 11 -> { slant = 0.05f; rx = 0.108f; ry = 0.108f }
                4 -> ry = 0.1f
                13 -> { rx = 0.135f; ry = 0.098f; slant = 0.2f }
                10 -> { rx = 0.115f; ry = 0.1f; slant = 0.1f }
            }
            val rot = -s * slant * 180f / PI.toFloat()
            if (kind == 1) { // happy ^ ^
                path.reset(); path.moveTo(x - 0.085f * u, ey + 0.035f * u); path.quadTo(x, ey - 0.1f * u, x + 0.085f * u, ey + 0.035f * u)
                stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.075f * u; c.drawPath(path, stroke)
                stroke.color = Color.WHITE; stroke.strokeWidth = 0.04f * u; c.drawPath(path, stroke)
            } else if (kind == 2 || (kind == 9 && s == -1)) {
                lens(c, x, ey + 0.01f * u, 0.115f * u, 0.02f * u, rot, u)
            } else if (kind == 3) { // tired: heavy lids
                lens(c, x, ey, 0.12f * u, 0.088f * u, rot, u)
                c.save(); c.translate(x, ey); c.rotate(rot)
                oval.set(-0.12f * u, -0.088f * u, 0.12f * u, 0.088f * u); path.reset(); path.addOval(oval, Path.Direction.CW); c.clipPath(path)
                fill.style = Paint.Style.FILL; fill.color = red; c.drawRect(-0.2f * u, -0.2f * u, 0.2f * u, 0.012f * u, fill)
                c.restore()
                c.save(); c.translate(x, ey); c.rotate(rot); stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.024f * u; c.drawOval(oval, stroke); c.restore()
            } else {
                lens(c, x, ey, rx * u, ry * u, rot, u)
                if (kind == 10) spiral(c, x, ey, 0.07f * u, t)
                if (kind == 11) { fill.style = Paint.Style.FILL; fill.color = ink; c.drawCircle(x + sin(t * 40f) * 0.01f * u, ey, 0.02f * u, fill) }
                if (kind == 13) {
                    oval.set(x - 0.06f * u, ey - 0.025f * u, x + 0.06f * u, ey + 0.065f * u); fill.style = Paint.Style.FILL; fill.color = Color.argb(140, 255, 111, 165); c.drawOval(oval, fill)
                    fx.sparkle(c, x - 0.03f * u, ey - 0.03f * u, 0.026f * u, Color.WHITE)
                }
            }
        }
        // the classic mask has no mouth; expressions that need one get a simple painted line
        val my = cy + 0.2f * u; val m = p.mouth.toInt()
        if (m >= 3) mouthPaint(c, u, my, m, t)
        if (p.brow != 0f) {
            val kb = p.brow.toInt(); stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.026f * u
            for (s in intArrayOf(-1, 1)) {
                val x = s * 0.125f * u
                val oy = when (kb) { 1 -> -0.125f; 2 -> -0.07f; else -> -0.135f }; val iy = when (kb) { 1 -> -0.07f; 2 -> -0.125f; else -> -0.135f }
                c.drawLine(x + s * 0.075f * u, ey + oy * u, x - s * 0.07f * u, ey + iy * u, stroke)
            }
        }
    }

    private fun mouthPaint(c: Canvas, u: Float, my: Float, m: Int, t: Float) {
        stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.022f * u; fill.style = Paint.Style.FILL; fill.color = ink
        path.reset()
        when (m) {
            3 -> { path.moveTo(-0.05f * u, my + 0.02f * u); path.quadTo(0f, my - 0.025f * u, 0.05f * u, my + 0.02f * u); c.drawPath(path, stroke) }
            4 -> { path.moveTo(-0.07f * u, my - 0.015f * u); path.quadTo(0f, my + 0.09f * u, 0.07f * u, my - 0.015f * u); path.close(); c.drawPath(path, fill) }
            5 -> c.drawLine(-0.06f * u, my, 0.06f * u, my, stroke)
            6 -> { oval.set(-0.022f * u, my - 0.02f * u, 0.022f * u, my + 0.04f * u); c.drawOval(oval, fill) }
            7 -> { for (i in 0..8) { val x = (-0.06f + i * 0.015f) * u; val y = my + sin(i * 1.4f + t * 20f) * 0.012f * u; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }; c.drawPath(path, stroke) }
        }
    }

    /** Superhero landing legs: left leg kneels (knee on the ground, shin tucked back), right leg bent in front with the foot flat. Same maths as crouchLegs in web/render.ts. */
    private fun crouchLegs(c: Canvas, u: Float) {
        val hx = 0.085f * u; val hy = 0.36f * u; val floor = 0.45f * u; val len = 0.15f * u; val thick = 0.1f * u; val d = floor - hy
        fun seg(ax: Float, ay: Float, bx: Float, by: Float, fx: Float, fy: Float) {
            path.reset(); path.moveTo(ax, ay); path.lineTo(bx, by); path.lineTo(fx, fy)
            stroke.style = Paint.Style.STROKE; stroke.strokeCap = Paint.Cap.ROUND; stroke.strokeJoin = Paint.Join.ROUND
            stroke.color = ink; stroke.strokeWidth = thick + 0.056f * u; c.drawPath(path, stroke)
            stroke.color = blue; stroke.strokeWidth = thick; c.drawPath(path, stroke)
            val cx = fx + thick * 0.15f; val cy = fy + thick * 0.15f
            oval.set(cx - thick * 0.78f, cy - thick * 0.55f, cx + thick * 0.78f, cy + thick * 0.55f)
            path.reset(); path.addOval(oval, Path.Direction.CW); outline(c, u, path, red)
        }
        seg(-hx, hy, -hx - 0.8f * len, hy + d * 0.85f, -hx + 0.15f * len, floor)
        seg(hx, hy, hx + 0.85f * len, hy - 0.02f * u, hx + 0.8f * len, floor)
    }

    private fun limb(c: Canvas, sx: Float, sy: Float, angleDeg: Float, len: Float, side: Int, color: Int, thick: Float, u: Float, fist: Boolean) {
        val a = Math.toRadians(angleDeg.toDouble()).toFloat()
        val ex = sx + side * sin(a) * len; val ey = sy + cos(a) * len
        stroke.style = Paint.Style.STROKE; stroke.strokeCap = Paint.Cap.ROUND
        stroke.color = ink; stroke.strokeWidth = thick + 0.056f * u; c.drawLine(sx, sy, ex, ey, stroke)
        stroke.color = color; stroke.strokeWidth = thick; c.drawLine(sx, sy, ex, ey, stroke)
        path.reset()
        if (fist) path.addCircle(ex, ey, thick * 0.78f, Path.Direction.CW)
        else { oval.set(ex + side * thick * 0.18f - thick * 0.78f, ey + thick * 0.35f - thick * 0.55f, ex + side * thick * 0.18f + thick * 0.78f, ey + thick * 0.35f + thick * 0.55f); path.addOval(oval, Path.Direction.CW) }
        outline(c, u, path, red)
    }

    // ---------------------------------------------------------------- side view
    private val sideLimbs = SideLimbPainter()

    private fun drawSide(c: Canvas, u: Float, t: Float) {
        val st = SideView.stride(t); val out = 0.028f * u
        c.translate(0f, st.bob * u); c.rotate(0.05f * 180f / PI.toFloat())
        sideLimbs.draw(c, -0.03f * u, 0.4f * u, st.legF, 0.2f * u, 0.1f * u, SideView.shade(blue, 0.8f), false, ink, out, st.liftF * u)
        sideLimbs.draw(c, -0.02f * u, 0.21f * u, st.armF, 0.26f * u, 0.085f * u, SideView.shade(red, 0.8f), true, ink, out, 0f)
        // torso (narrow in profile)
        path.reset(); path.moveTo(-0.13f * u, 0.12f * u); path.quadTo(0f, 0.07f * u, 0.14f * u, 0.12f * u)
        path.lineTo(0.1f * u, 0.42f * u); path.quadTo(0f, 0.46f * u, -0.1f * u, 0.42f * u); path.close()
        fill.shader = null; fill.style = Paint.Style.FILL; fill.color = red; c.drawPath(path, fill)
        c.save(); c.clipPath(path)
        fill.color = blue; c.drawRect(-0.3f * u, 0.3f * u, 0.3f * u, 0.5f * u, fill)
        stroke.style = Paint.Style.STROKE; stroke.color = red2; stroke.strokeWidth = 0.012f * u
        for (x in floatArrayOf(-0.05f, 0.02f, 0.08f)) c.drawLine(x * u, 0.08f * u, x * 1.4f * u, 0.46f * u, stroke)
        c.restore()
        stroke.color = ink; stroke.strokeWidth = out; c.drawPath(path, stroke)
        fill.color = ink; oval.set(0.03f * u, 0.168f * u, 0.07f * u, 0.232f * u); c.drawOval(oval, fill)
        // head: slightly forward, eyes toward the front, far eye half hidden
        val cx = 0.04f * u; val cy = -0.15f * u; val r = 0.31f * u
        fill.color = red; c.drawCircle(cx, cy, r, fill)
        c.save(); path.reset(); path.addCircle(cx, cy, r, Path.Direction.CW); c.clipPath(path)
        fill.shader = RadialGradient(cx - 0.08f * u, cy - 0.1f * u, r * 1.4f, intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(72, 90, 0, 10)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(cx - r, cy - r, cx + r, cy + r, fill); fill.shader = null
        stroke.color = red2; stroke.strokeWidth = 0.011f * u
        for (i in -2..3) { path.reset(); path.moveTo(cx - 0.05f * u, cy - r); path.quadTo(cx + (i * 0.1f - 0.02f) * u, cy, cx + i * 0.16f * u, cy + r); c.drawPath(path, stroke) }
        for (k in floatArrayOf(0.5f, 0.8f)) { oval.set(cx - 0.08f * u - r * k, cy - r * 0.1f - r * k * 1.05f, cx - 0.08f * u + r * k, cy - r * 0.1f + r * k * 1.05f); c.drawArc(oval, -23f, 132f, false, stroke) }
        c.restore()
        stroke.color = ink; stroke.strokeWidth = out; c.drawCircle(cx, cy, r, stroke)
        c.save(); path.reset(); path.addCircle(cx, cy, r, Path.Direction.CW); c.clipPath(path)
        lens(c, cx + 0.2f * u, cy + 0.05f * u, 0.075f * u, 0.085f * u, -0.25f * 180f / PI.toFloat(), u)
        c.restore()
        lens(c, cx + 0.04f * u, cy + 0.05f * u, 0.115f * u, 0.082f * u, -0.34f * 180f / PI.toFloat(), u)
        sideLimbs.draw(c, 0.03f * u, 0.4f * u, st.legN, 0.2f * u, 0.1f * u, blue, false, ink, out, st.liftN * u)
        sideLimbs.draw(c, 0.02f * u, 0.21f * u, st.armN, 0.26f * u, 0.085f * u, red, true, ink, out, 0f)
    }
}
