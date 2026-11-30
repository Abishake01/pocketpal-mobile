package com.pocketpal.character

import kotlin.math.abs

/** Web lifecycle (shoot → attach → swing → predictive release → retract). Holds no state the sim doesn't expose. */
class Web(var ax: Float, var ay: Float, var extend: Float = 0f, var retracting: Boolean = false)

class WebSwingController(private val s: CharacterSimulation) {
    private var theta0 = 0f
    private var elapsed = 0f
    private var dir = 1
    private var wallTarget: Surface? = null

    fun shoot(a: Anchor) { s.web = Web(a.x, a.y, 0f) }

    fun begin(direction: Int, wall: Surface?) {
        val w = s.web ?: return
        val p = s.physics
        p.timeScale = s.settings.swingSpeed
        p.attachWeb(w.ax, w.ay, kickOmega = direction * 0.35f)
        s.surface = Surface.WEB
        s.hangingFromWeb = false
        theta0 = abs(p.theta); elapsed = 0f; dir = direction; wallTarget = wall
    }

    /** Returns true once the web has been released. */
    fun update(dt: Float): Boolean {
        val p = s.physics
        if (p.motion != Motion.PENDULUM) return true
        elapsed += dt
        s.enter(if (p.omega >= 0f) CharState.WEB_SWING_RIGHT else CharState.WEB_SWING_LEFT)
        val forward = p.omega * dir > 0f && p.theta * dir > 0f
        val release = when {
            elapsed > 5f -> true
            !forward || abs(p.theta) < 0.5f * theta0 -> false
            wallTarget != null -> reachesWall(wallTarget!!)
            else -> abs(p.theta) >= 0.6f * theta0
        }
        if (release) release()
        return release
    }

    /** Would a ballistic flight from the current state reach the wall within the screen height? */
    private fun reachesWall(w: Surface): Boolean {
        val p = s.physics
        val vx = p.omega * p.timeScale * p.length * kotlin.math.cos(p.theta)
        val vy = -p.omega * p.timeScale * p.length * kotlin.math.sin(p.theta)
        val wx = s.bounds.wallX(w)
        if (vx == 0f || (wx - p.x) / vx <= 0f) return false
        val t = (wx - p.x) / vx
        val yAt = p.y + vy * t + 0.5f * p.gravity * t * t
        return yAt > s.bounds.center.top && yAt < s.bounds.center.bottom - s.bounds.size * 0.5f
    }

    fun release() {
        s.physics.releaseWeb()
        s.physics.timeScale = 1f
        s.web?.retracting = true
        s.surface = Surface.AIR
    }
}
