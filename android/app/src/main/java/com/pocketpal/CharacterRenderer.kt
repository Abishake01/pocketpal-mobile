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

        for (s in intArrayOf(-1, 1)) limb(c, s * 0.085f * u, 0.36f * u, if (s < 0) pose.legL else pose.legR, 0.2f * u, s, blue, 0.1f * u, u, false)
        for (s in intArrayOf(-1, 1)) limb(c, s * 0.19f * u, 0.17f * u, if (s < 0) pose.armL else pose.armR, 0.26f * u, s, red, 0.085f * u, u, true)
        torso(c, u)
        head(c, u, pose)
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

    private fun head(c: Canvas, u: Float, pose: Pose) {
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
        eyes(c, u, pose, cy)
    }

    private fun lens(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, rotDeg: Float, u: Float) {
        c.save(); c.translate(x, y); c.rotate(rotDeg)
        oval.set(-rx, -ry, rx, ry)
        fill.shader = null; fill.style = Paint.Style.FILL; fill.color = Color.WHITE; c.drawOval(oval, fill)
        stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.024f * u; c.drawOval(oval, stroke)
        c.restore()
    }

    private fun eyes(c: Canvas, u: Float, p: Pose, cy: Float) {
        val ey = cy + 0.03f * u; val ex = 0.125f * u; val kind = p.eye.toInt()
        for (s in intArrayOf(-1, 1)) {
            val x = s * ex; val rot = -s * 0.38f * 180f / PI.toFloat()
            when (kind) {
                1 -> { // happy ^ ^
                    path.reset(); path.moveTo(x - 0.085f * u, ey + 0.035f * u); path.quadTo(x, ey - 0.1f * u, x + 0.085f * u, ey + 0.035f * u)
                    stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.075f * u; c.drawPath(path, stroke)
                    stroke.color = Color.WHITE; stroke.strokeWidth = 0.04f * u; c.drawPath(path, stroke)
                }
                2 -> lens(c, x, ey + 0.01f * u, 0.115f * u, 0.02f * u, rot, u)
                3 -> { // tired: heavy lids
                    lens(c, x, ey, 0.12f * u, 0.088f * u, rot, u)
                    c.save(); c.translate(x, ey); c.rotate(rot)
                    oval.set(-0.12f * u, -0.088f * u, 0.12f * u, 0.088f * u); path.reset(); path.addOval(oval, Path.Direction.CW); c.clipPath(path)
                    fill.style = Paint.Style.FILL; fill.color = red; c.drawRect(-0.2f * u, -0.2f * u, 0.2f * u, 0.012f * u, fill)
                    c.restore()
                    c.save(); c.translate(x, ey); c.rotate(rot); stroke.style = Paint.Style.STROKE; stroke.color = ink; stroke.strokeWidth = 0.024f * u; c.drawOval(oval, stroke); c.restore()
                }
                else -> lens(c, x, ey, 0.122f * u, if (kind == 4) 0.1f * u else 0.082f * u, rot, u)
            }
        }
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
}
