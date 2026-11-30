package com.pocketpal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.pocketpal.character.CharState
import com.pocketpal.character.CharacterSimulation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural vector renderer for the chibi web-slinger. NOT a sprite asset: every pose is computed from the simulation
 * state, so each animation state has its own limb configuration (arms/legs/eyes/mouth), and poses cross-fade using the
 * state machine's blend value. The art is original code-drawn artwork; user-supplied sprite packs can replace it through
 * the character manifest (loader not implemented yet — see docs).
 */
class CharacterRenderer {
    private class Pose(
        var armL: Float = 20f, var armR: Float = 20f, var legL: Float = 8f, var legR: Float = 8f,
        var bob: Float = 0f, var squash: Float = 1f, var tilt: Float = 0f, var eye: Float = 0f, var mouth: Float = 0f,
    ) {
        fun lerp(o: Pose, k: Float): Pose = Pose(
            armL + (o.armL - armL) * k, armR + (o.armR - armR) * k, legL + (o.legL - legL) * k, legR + (o.legR - legR) * k,
            bob + (o.bob - bob) * k, squash + (o.squash - squash) * k, tilt + (o.tilt - tilt) * k,
            if (k < 0.5f) eye else o.eye, if (k < 0.5f) mouth else o.mouth,
        )
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val oval = RectF()
    private val red = Color.parseColor("#D8323A")
    private val blue = Color.parseColor("#2257B8")
    private val ink = Color.parseColor("#1B1B2A")

    private fun poseFor(st: CharState, t: Float): Pose {
        val breathe = sin(t * 2.2f) * 0.012f
        val alt = sin(t * 9f)
        return when (st) {
            CharState.IDLE, CharState.SITTING -> Pose(bob = breathe).also { if (st == CharState.SITTING) { it.legL = 80f; it.legR = 72f; it.bob = 0.05f } }
            CharState.WEB_SHOOT -> Pose(armR = 125f, armL = 25f, eye = 4f, tilt = -6f)
            CharState.WEB_SWING_LEFT, CharState.WEB_SWING_RIGHT -> Pose(armR = 168f, armL = 60f, legL = 28f, legR = 34f, eye = 4f, mouth = 1f)
            CharState.WEB_PULL -> Pose(armR = 165f, armL = 165f, legL = 14f, legR = 22f, eye = 4f)
            CharState.HANG_UPSIDE_DOWN, CharState.HANG_IDLE -> Pose(armL = 35f + sin(t * 2f) * 8f, armR = 35f - sin(t * 2f) * 8f, legL = 6f, legR = 6f, eye = 4f)
            CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN, CharState.CEILING_CRAWL ->
                Pose(armL = 120f + alt * 30f, armR = 120f - alt * 30f, legL = 40f - alt * 25f, legR = 40f + alt * 25f, bob = abs(alt) * 0.012f)
            CharState.JUMP -> Pose(armL = 150f, armR = 150f, legL = 40f, legR = 48f, squash = 1.06f, eye = 4f)
            CharState.FALL -> Pose(armL = 95f, armR = 100f, legL = 28f, legR = 34f, eye = 4f, mouth = 1f)
            CharState.SUPERHERO_LANDING -> Pose(armL = 22f, armR = 125f, legL = 70f, legR = 20f, squash = 0.82f, bob = 0.10f, tilt = 10f)
            CharState.SLEEPING -> Pose(armL = 15f, armR = 15f, tilt = 16f, eye = 2f, bob = 0.05f + breathe)
            CharState.WAVING -> Pose(armR = 145f + sin(t * 12f) * 22f, eye = 1f, bob = breathe)
            CharState.HAPPY -> Pose(armL = 150f, armR = 150f, eye = 1f, bob = -abs(sin(t * 7f)) * 0.06f, mouth = 1f)
            CharState.CELEBRATING -> Pose(armL = 155f + alt * 10f, armR = 155f - alt * 10f, eye = 1f, bob = -abs(sin(t * 8f)) * 0.08f, mouth = 1f)
            CharState.DRINKING_WATER -> Pose(armR = 128f + sin(t * 3f) * 6f, tilt = -8f + sin(t * 3f) * 3f, eye = 2f)
            CharState.STRETCHING -> Pose(armL = 172f, armR = 172f, tilt = sin(t * 2f) * 6f, eye = 1f, legL = 12f, legR = 12f)
            CharState.TIRED -> Pose(armL = 6f, armR = 6f, tilt = 9f, eye = 3f, bob = 0.04f, mouth = 2f)
            CharState.THINKING -> Pose(armR = 112f, armL = 20f, tilt = -6f, eye = 0f, mouth = 2f)
        }
    }

    /** Draw the character centred in a [w] x [w] box. Rotation / facing come from [sim]; [t] is animation time in seconds. */
    fun draw(c: Canvas, w: Float, sim: CharacterSimulation, t: Float) {
        val sm = sim.sm
        val pose = poseFor(sm.previous, t).lerp(poseFor(sm.current, t), sm.blend)
        c.save()
        c.translate(w / 2f, w / 2f)
        c.rotate(sim.rotation)
        c.scale(sim.facing.toFloat(), 1f)
        val u = w * 0.85f
        c.translate(0f, pose.bob * u)
        c.rotate(pose.tilt)
        c.scale(1f, pose.squash)
        stroke.strokeWidth = u * 0.03f
        stroke.color = ink

        // legs
        for (s in intArrayOf(-1, 1)) limb(c, s * 0.07f * u, 0.27f * u, if (s < 0) pose.legL else pose.legR, 0.22f * u, s, blue, u * 0.075f)
        // torso
        fill.color = blue; oval.set(-0.15f * u, 0.02f * u, 0.15f * u, 0.32f * u); c.drawRoundRect(oval, 0.1f * u, 0.1f * u, fill)
        fill.color = red; oval.set(-0.15f * u, 0.02f * u, -0.07f * u, 0.32f * u); c.drawRoundRect(oval, 0.05f * u, 0.05f * u, fill)
        oval.set(0.07f * u, 0.02f * u, 0.15f * u, 0.32f * u); c.drawRoundRect(oval, 0.05f * u, 0.05f * u, fill)
        fill.color = ink; c.drawCircle(0f, 0.14f * u, 0.032f * u, fill) // chest emblem (simple dot + legs)
        for (a in intArrayOf(-1, 1)) c.drawLine(0f, 0.14f * u, a * 0.07f * u, 0.10f * u, stroke)
        // arms
        for (s in intArrayOf(-1, 1)) limb(c, s * 0.13f * u, 0.07f * u, if (s < 0) pose.armL else pose.armR, 0.27f * u, s, red, u * 0.07f)
        // head: large, mask red, big white eyes
        fill.color = red; c.drawCircle(0f, -0.17f * u, 0.27f * u, fill)
        stroke.strokeWidth = u * 0.012f
        for (i in -2..2) { path.reset(); path.moveTo(0f, -0.44f * u); path.quadTo(i * 0.16f * u, -0.17f * u, i * 0.19f * u, 0.0f); c.drawPath(path, stroke) }
        for (r in floatArrayOf(0.1f, 0.18f)) { oval.set(-r * 1.5f * u, -0.17f * u - r * u, r * 1.5f * u, -0.17f * u + r * u); c.drawOval(oval, stroke) }
        stroke.strokeWidth = u * 0.03f
        drawEyes(c, u, pose)
        c.restore()
    }

    private fun limb(c: Canvas, sx: Float, sy: Float, angleDeg: Float, len: Float, side: Int, color: Int, thick: Float) {
        val a = Math.toRadians(angleDeg.toDouble()).toFloat()
        val ex = sx + side * sin(a) * len
        val ey = sy + cos(a) * len
        val p = Paint(stroke).apply { this.color = ink; strokeWidth = thick + stroke.strokeWidth * 1.6f }
        c.drawLine(sx, sy, ex, ey, p)
        p.color = color; p.strokeWidth = thick
        c.drawLine(sx, sy, ex, ey, p)
        fill.color = color; c.drawCircle(ex, ey, thick * 0.62f, fill)
    }

    private fun drawEyes(c: Canvas, u: Float, p: Pose) {
        val ey = -0.17f * u
        for (s in intArrayOf(-1, 1)) {
            val cx = s * 0.115f * u
            when (p.eye.toInt()) {
                1 -> { path.reset(); path.moveTo(cx - 0.07f * u, ey + 0.03f * u); path.lineTo(cx, ey - 0.05f * u); path.lineTo(cx + 0.07f * u, ey + 0.03f * u); stroke.color = Color.WHITE; stroke.strokeWidth = u * 0.045f; c.drawPath(path, stroke) }
                2 -> { stroke.color = Color.WHITE; stroke.strokeWidth = u * 0.04f; c.drawLine(cx - 0.07f * u, ey, cx + 0.07f * u, ey, stroke) }
                else -> {
                    val h = when (p.eye.toInt()) { 3 -> 0.045f; 4 -> 0.115f; else -> 0.09f }
                    fill.color = Color.WHITE; oval.set(cx - 0.085f * u, ey - h * u, cx + 0.085f * u, ey + h * u); c.drawOval(oval, fill)
                    fill.color = ink; stroke.color = ink; stroke.strokeWidth = u * 0.015f; c.drawOval(oval, stroke.apply { style = Paint.Style.STROKE })
                }
            }
        }
        stroke.color = ink; stroke.strokeWidth = u * 0.03f
        path.reset(); val my = -0.04f * u
        when (p.mouth.toInt()) {
            1 -> { oval.set(-0.035f * u, my - 0.015f * u, 0.035f * u, my + 0.05f * u); fill.color = ink; c.drawOval(oval, fill) }
            2 -> c.drawLine(-0.04f * u, my + 0.01f * u, 0.04f * u, my + 0.01f * u, stroke)
            else -> { path.moveTo(-0.05f * u, my); path.quadTo(0f, my + 0.06f * u, 0.05f * u, my); c.drawPath(path, stroke) }
        }
    }

}
