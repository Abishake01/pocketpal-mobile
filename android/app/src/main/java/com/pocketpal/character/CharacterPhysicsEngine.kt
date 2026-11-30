package com.pocketpal.character

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class Motion { REST, BALLISTIC, PENDULUM }
enum class Collision { NONE, FLOOR, LEFT, RIGHT, CEILING }

/**
 * Tiny deterministic physics: free flight (gravity + drag) and a damped rigid pendulum.
 * Fixed sub-steps keep it stable on slow frames. Costs a few dozen flops per frame and is only
 * stepped while the character is actually moving.
 */
class CharacterPhysicsEngine(var gravity: Float, private val b: () -> ScreenBoundaryManager) {
    var motion = Motion.REST; private set
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
    var anchorX = 0f; var anchorY = 0f
    var length = 1f; var theta = 0f; var omega = 0f
    var damping = 0.15f      // pendulum angular damping (1/s)
    var airDrag = 0.05f      // free-flight drag (1/s)
    /** Pendulum time scale (swing speed setting). Velocities handed to/from flight stay in real units. */
    var timeScale = 1f
    var lastImpact = 0f; private set

    fun rest(nx: Float, ny: Float) { x = nx; y = ny; vx = 0f; vy = 0f; motion = Motion.REST }
    fun launch(nvx: Float, nvy: Float) { vx = nvx; vy = nvy; motion = Motion.BALLISTIC }

    /** Hang from (ax, ay). Current velocity is converted into angular velocity, so no speed is lost. */
    fun attachWeb(ax: Float, ay: Float, kickOmega: Float = 0f) {
        anchorX = ax; anchorY = ay
        val dx = x - ax; val dy = y - ay
        length = max(hypot(dx, dy), 1f)
        theta = kotlin.math.atan2(dx, dy)
        omega = (vx * cos(theta) - vy * sin(theta)) / (length * timeScale) + kickOmega
        vx = 0f; vy = 0f
        motion = Motion.PENDULUM
    }

    /** Release: tangential speed becomes the launch velocity (momentum carries on). */
    fun releaseWeb() {
        if (motion != Motion.PENDULUM) return
        vx = omega * timeScale * length * cos(theta)
        vy = -omega * timeScale * length * sin(theta)
        motion = Motion.BALLISTIC
    }

    /** Change web length keeping the angle; angular momentum is conserved. */
    fun resizeWeb(newLen: Float) {
        if (motion != Motion.PENDULUM) return
        val l = max(newLen, 1f)
        omega *= length / l
        length = l
        syncFromPendulum()
    }

    /** Hanging sway hit a side wall: reflect softly instead of releasing. */
    fun bounceAtX(bound: Float, restitution: Float = 0.3f) {
        if (motion != Motion.PENDULUM) return
        theta = kotlin.math.asin(((bound - anchorX) / length).coerceIn(-1f, 1f))
        omega = -omega * restitution
        syncFromPendulum()
    }

    private fun syncFromPendulum() { x = anchorX + length * sin(theta); y = anchorY + length * cos(theta) }

    fun step(dt: Float): Collision {
        when (motion) {
            Motion.REST -> return Collision.NONE
            Motion.PENDULUM -> {
                var left = min(dt, 0.05f)
                while (left > 0f) {
                    val real = min(left, 1f / 120f)
                    val h = real * timeScale
                    omega += (-(gravity / length) * sin(theta) - damping * omega) * h
                    theta += omega * h
                    left -= real
                }
                syncFromPendulum()
                val bb = b()
                return when {
                    x <= bb.center.left -> Collision.LEFT
                    x >= bb.center.right -> Collision.RIGHT
                    y >= bb.center.bottom -> Collision.FLOOR
                    else -> Collision.NONE
                }
            }
            Motion.BALLISTIC -> {
                val h = min(dt, 0.05f)
                vy += gravity * h
                val drag = 1f - airDrag * h
                vx *= drag
                x += vx * h; y += vy * h
                val bb = b()
                if (y >= bb.center.bottom) { lastImpact = abs(vy); y = bb.center.bottom; vy = 0f; vx = 0f; motion = Motion.REST; return Collision.FLOOR }
                if (x <= bb.center.left && vx < 0f) { x = bb.center.left; vx = 0f; return Collision.LEFT }
                if (x >= bb.center.right && vx > 0f) { x = bb.center.right; vx = 0f; return Collision.RIGHT }
                if (y <= bb.center.top && vy <= 0f) { y = bb.center.top; vy = 0f; return Collision.CEILING }
                return Collision.NONE
            }
        }
    }
}
