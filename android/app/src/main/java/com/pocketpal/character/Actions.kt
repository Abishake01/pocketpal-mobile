package com.pocketpal.character

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/** One step of a behaviour sequence. [update] returns true when finished. */
abstract class Action(val name: String) {
    open fun start(s: CharacterSimulation) {}
    abstract fun update(s: CharacterSimulation, dt: Float): Boolean
    open fun cancel(s: CharacterSimulation) {}
    /** Mid-air actions must not be interrupted by a new priority sequence. */
    open val interruptible: Boolean get() = true
}

class Hold(private val st: CharState, private val sec: Float) : Action("hold:$st") {
    private var t = 0f
    override fun start(s: CharacterSimulation) { s.enter(st) }
    override fun update(s: CharacterSimulation, dt: Float): Boolean { t += dt; return t >= sec }
}

/** Holds [st] while [cond] is true (e.g. a speech bubble is showing), for at least [minSec] and at most [maxSec]. */
class HoldWhile(private val st: CharState, private val minSec: Float, private val maxSec: Float, private val cond: () -> Boolean) : Action("holdWhile:$st") {
    private var t = 0f
    override fun start(s: CharacterSimulation) { s.enter(st) }
    override fun update(s: CharacterSimulation, dt: Float): Boolean { t += dt; return t >= maxSec || (t >= minSec && !cond()) }
}

class Notify(private val kind: ReminderKind) : Action("notify:$kind") {
    override fun update(s: CharacterSimulation, dt: Float): Boolean { s.listener?.onReminderPose(kind); return true }
}

class CrawlWall(private val up: Boolean, private val dpDistance: Float) : Action("crawlWall") {
    private var moved = 0f; private var skip = false
    override fun start(s: CharacterSimulation) {
        if (s.surface != Surface.LEFT_WALL && s.surface != Surface.RIGHT_WALL) { skip = true; return }
        s.enter(if (up) CharState.WALL_CRAWL_UP else CharState.WALL_CRAWL_DOWN)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        val step = s.crawlSpeed() * dt
        val ny = s.bounds.clampY(s.y + (if (up) -step else step))
        val actual = abs(ny - s.y)
        s.physics.rest(s.x, ny)
        moved += actual
        return moved >= dpDistance * s.settings.density || actual < 1e-4f
    }
}

class CrawlCeiling(private val dir: Int, private val dpDistance: Float) : Action("crawlCeiling") {
    private var moved = 0f; private var skip = false
    override fun start(s: CharacterSimulation) {
        if (s.surface != Surface.CEILING) { skip = true; return }
        s.facing = dir; s.enter(CharState.CEILING_CRAWL)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        val nx = s.bounds.clampX(s.x + dir * s.crawlSpeed() * dt)
        val actual = abs(nx - s.x)
        s.physics.rest(nx, s.y)
        moved += actual
        return moved >= dpDistance * s.settings.density || actual < 1e-4f
    }
}

/** Short walk along the floor. There is no dedicated walk pose in the state list, so IDLE is used while moving. */
class Shuffle(private val dir: Int, private val dpDistance: Float) : Action("shuffle") {
    private var moved = 0f; private var skip = false
    override fun start(s: CharacterSimulation) {
        if (s.surface != Surface.FLOOR || Capability.CAN_WALK !in s.caps) { skip = true; return }
        s.facing = dir; s.enter(CharState.IDLE)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        val nx = s.bounds.clampX(s.x + dir * s.crawlSpeed() * 0.8f * dt)
        val actual = abs(nx - s.x)
        s.physics.rest(nx, s.y)
        moved += actual
        return moved >= dpDistance * s.settings.density || actual < 1e-4f
    }
}

/**
 * Ballistic jump that lands exactly on (tx, ty). If the target is mid-air ([hover]) the character
 * comes to rest there (soft landing) instead of falling to the floor.
 */
class JumpTo(private val tx: Float, private val ty: Float, private val hover: Boolean = false, private val edge: Boolean = false) : Action("jump") {
    override val interruptible get() = false
    private var started = false
    override fun start(s: CharacterSimulation) {
        if (Capability.CAN_JUMP !in s.caps) return
        val g = s.physics.gravity
        val hop = (s.bounds.usable.height * 0.06f * s.settings.jumpForce).coerceAtLeast(30f * s.settings.density)
        val rise = (s.y - ty).coerceAtLeast(0f) + hop
        val vy = -sqrt(2f * g * rise)
        val ta = sqrt(2f * rise / g)
        val drop = ty - (s.y - rise)
        val tb = sqrt(2f * drop.coerceAtLeast(0f) / g)
        val total = (ta + tb).coerceAtLeast(0.2f)
        s.facing = if (tx >= s.x) 1 else -1
        // Aim a little past an edge target so the character reliably reaches (and attaches to) that edge.
        val c = s.bounds.center
        val aim = if (!edge) tx else when { tx <= c.left + 1f -> tx - s.bounds.size * 0.3f; tx >= c.right - 1f -> tx + s.bounds.size * 0.3f; else -> tx }
        s.surface = Surface.AIR
        s.physics.launch((aim - s.x) / total, vy)
        started = true
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (!started) return true
        val p = s.physics
        if (hover && p.motion == Motion.BALLISTIC && p.vy > 0f && p.y >= ty) {
            p.rest(tx, ty); s.surface = Surface.FLOATING; s.enter(CharState.IDLE); return true
        }
        return p.motion == Motion.REST
    }
}

class ShootAt(private val dir: Int, private val pick: (CharacterSimulation, Int) -> Anchor?) : Action("shoot") {
    private var ok = true
    override fun start(s: CharacterSimulation) {
        val a = pick(s, dir)
        if (a == null || !s.enter(CharState.WEB_SHOOT)) { ok = false; s.abortSequence(); return }
        s.swing.shoot(a)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (!ok) return true
        val w = s.web ?: return true
        w.extend = (w.extend + dt / 0.28f).coerceAtMost(1f)
        return w.extend >= 1f
    }
}

class Swing(private val dir: Int, private val wall: Surface? = null) : Action("swing") {
    override val interruptible get() = false
    private var released = false
    override fun start(s: CharacterSimulation) {
        // ApexWeb may already have attached the web; otherwise attach now.
        if (s.physics.motion == Motion.PENDULUM) return
        if (s.web != null) s.swing.begin(dir, wall) else released = true
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (!released) released = s.swing.update(dt)
        return released && s.physics.motion == Motion.REST
    }
}

/** WEB_PULL: reel in toward an edge anchor along a straight line, then attach to that edge. */
class PullTo(private val target: (CharacterSimulation) -> Pair<Anchor, Surface>?) : Action("pull") {
    override val interruptible get() = false
    private var tgt: Pair<Anchor, Surface>? = null
    override fun start(s: CharacterSimulation) {
        tgt = target(s)
        if (tgt == null || !s.enter(CharState.WEB_PULL)) { tgt = null; s.abortSequence(); return }
        s.web = Web(tgt!!.first.x, tgt!!.first.y, 1f)
        s.physics.rest(s.x, s.y); s.surface = Surface.AIR
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        val (a, surf) = tgt ?: return true
        val gx = s.bounds.clampX(a.x); val gy = s.bounds.clampY(a.y)
        val dx = gx - s.x; val dy = gy - s.y
        val dist = hypot(dx, dy)
        val step = s.crawlSpeed() * 3.2f * dt
        if (dist <= step) {
            s.physics.rest(gx, gy)
            s.attach(surf)
            s.web?.retracting = true
            return true
        }
        s.facing = if (dx >= 0) 1 else -1
        s.physics.rest(s.x + dx / dist * step, s.y + dy / dist * step)
        return false
    }
}

/** Lowers from the ceiling on a web and dangles upside down. Leaves the character hanging (HANG_IDLE) when done. */
class LowerHang(private val holdSec: Float) : Action("lowerHang") {
    private var t = 0f; private var l0 = 0f; private var lh = 0f; private var ok = true; private var swayed = false
    override fun start(s: CharacterSimulation) {
        if (s.surface != Surface.CEILING || !s.enter(CharState.HANG_UPSIDE_DOWN)) { ok = false; return }
        s.web = Web(s.x, s.bounds.usable.top, 1f)
        s.physics.timeScale = 1f
        s.physics.attachWeb(s.x, s.bounds.usable.top)
        s.physics.omega = 0f
        l0 = s.physics.length
        lh = (s.bounds.size * 0.5f + s.settings.hangingDepth * s.bounds.usable.height).coerceAtLeast(l0 + s.bounds.size * 0.5f)
        s.surface = Surface.WEB; s.hangingFromWeb = true
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (!ok) return true
        t += dt
        val lowerSec = 1.2f
        s.physics.resizeWeb(l0 + (lh - l0) * (t / lowerSec).coerceAtMost(1f))
        if (t >= lowerSec && !swayed) { swayed = true; s.physics.omega += 0.9f; s.enter(CharState.HANG_IDLE) }
        return t >= lowerSec + holdSec
    }
}

/** Climbs back up the web to the ceiling. */
class ReelUp : Action("reelUp") {
    override val interruptible get() = false
    private var t = 0f; private var from = 0f; private var ok = true
    override fun start(s: CharacterSimulation) {
        if (!s.hangingFromWeb || s.physics.motion != Motion.PENDULUM) { ok = false; return }
        from = s.physics.length
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (!ok) return true
        t += dt
        val target = s.bounds.size * 0.5f
        val k = (t / 1.0f).coerceAtMost(1f)
        s.physics.resizeWeb(from + (target - from) * k)
        s.physics.omega *= 0.97f
        s.physics.theta *= (1f - 4f * dt).coerceAtLeast(0f)
        if (k >= 1f) {
            s.physics.rest(s.physics.x, s.bounds.center.top)
            s.attach(Surface.CEILING)
            return true
        }
        return false
    }
}

class ReleaseWeb : Action("release") {
    override val interruptible get() = false
    private var did = false
    override fun start(s: CharacterSimulation) {
        if (s.physics.motion == Motion.PENDULUM) { s.hangingFromWeb = false; s.swing.release(); did = true }
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean = !did || s.physics.motion == Motion.REST
}

/**
 * Leap, then shoot the web at the top of the jump and attach: used when the character is too low for a pendulum
 * (a rigid web started on the floor would swing below it). Ends with the pendulum running; [Swing] takes over.
 */
class ApexWeb(private val dir: Int, private val wall: Surface?, private val pick: (CharacterSimulation, Int) -> Anchor?) : Action("apexWeb") {
    override val interruptible get() = false
    private var phase = 0; private var ok = true
    override fun start(s: CharacterSimulation) {
        val b = s.bounds
        val rise = minOf(b.usable.height * 0.35f * s.settings.jumpForce, s.y - (b.usable.top + b.size * 1.8f))
        if (Capability.CAN_JUMP !in s.caps || rise < b.usable.height * 0.1f) { ok = false; s.abortSequence(); return }
        s.facing = dir
        s.surface = Surface.AIR
        s.physics.launch(dir * 60f * s.settings.density, -sqrt(2f * s.physics.gravity * rise))
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (!ok) return true
        when (phase) {
            0 -> if (s.physics.vy >= -20f * s.settings.density) {
                val a = pick(s, dir)
                if (a == null || !s.enter(CharState.WEB_SHOOT)) return true // no valid anchor: just fall and land
                s.swing.shoot(a); phase = 1
            }
            1 -> {
                val w = s.web ?: return true
                w.extend = (w.extend + dt / 0.12f).coerceAtMost(1f)
                if (w.extend >= 1f) {
                    // Attach from the real current position; the pendulum keeps the speed the jump had.
                    s.swing.begin(dir, wall); return true
                }
            }
        }
        return false
    }
}

/** Expands into more actions decided at run time (the world has changed since the sequence was built). */
class Then(private val build: (CharacterSimulation) -> List<Action>) : Action("then") {
    override fun start(s: CharacterSimulation) { s.injectActions(build(s)) }
    override fun update(s: CharacterSimulation, dt: Float): Boolean = true
}

/** Walks along the floor to [tx] with a walk cycle (WALK state). Skips itself if the character is not on the floor or cannot walk. */
class WalkTo(private val tx: Float, private val speedMul: Float = 1.25f) : Action("walkTo") {
    private var skip = false
    override fun start(s: CharacterSimulation) {
        if (s.surface != Surface.FLOOR || Capability.CAN_WALK !in s.caps) { skip = true; return }
        s.facing = if (tx >= s.x) 1 else -1
        s.enter(CharState.WALK)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        val dx = tx - s.x
        val step = s.crawlSpeed() * speedMul * dt
        if (abs(dx) <= step) { s.physics.rest(s.bounds.clampX(tx), s.y); return true }
        s.facing = if (dx > 0) 1 else -1
        s.physics.rest(s.bounds.clampX(s.x + s.facing * step), s.y)
        return false
    }
}

/** Fires a speech event (the host shows a bubble / plays a sound). Instant. */
class Say(private val kind: SpeechKind) : Action("say:$kind") {
    override fun update(s: CharacterSimulation, dt: Float): Boolean { s.listener?.onSpeech(kind); return true }
}
