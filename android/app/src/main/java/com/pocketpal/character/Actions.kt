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
class JumpTo(private val tx: Float, private val ty: Float, private val hover: Boolean = false, private val edge: Boolean = false, private val hopMul: Float = 1f) : Action("jump") {
    override val interruptible get() = false
    private var started = false
    override fun start(s: CharacterSimulation) {
        if (Capability.CAN_JUMP !in s.caps) return
        val g = s.physics.gravity
        val hop = (s.bounds.usable.height * 0.06f * s.settings.jumpForce * hopMul).coerceAtLeast(30f * s.settings.density)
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

// ============================================================ hero powers

/** Repulsor / jet / cosmic flight to a screen point (FLY state). Eases out near the target; never leaves the usable area. */
class FlyTo(private val tx: Float, private val ty: Float, private val speedMul: Float = 1f) : Action("flyTo") {
    override val interruptible get() = false
    private var skip = false; private var puff = 0f
    override fun start(s: CharacterSimulation) {
        if (Capability.CAN_FLY !in s.caps) { skip = true; return }
        s.hangingFromWeb = false; s.surface = Surface.AIR; s.physics.rest(s.x, s.y)
        s.facing = if (tx >= s.x) 1 else -1
        s.enter(CharState.FLY)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        val gx = s.bounds.clampX(tx); val gy = s.bounds.clampY(ty)
        val dx = gx - s.x; val dy = gy - s.y; val dist = hypot(dx, dy)
        val ease = 0.3f + 0.7f * minOf(1f, dist / (s.bounds.size * 3f))
        val step = 300f * s.settings.density * s.settings.movementSpeed * speedMul * ease * dt
        if (dist <= maxOf(step, 2f)) { s.physics.rest(gx, gy); return true }
        if (abs(dx) > s.bounds.size * 0.2f) s.facing = if (dx > 0) 1 else -1
        s.physics.rest(s.x + dx / dist * step, s.y + dy / dist * step)
        puff += dt
        if (puff >= (if (s.persona == "ironman") 0.02f else 0.05f)) { puff = 0f; trail(s, dx / dist, dy / dist) }
        return false
    }
}

/** Powered dive straight down: the landing is always a superhero landing (impact above the threshold, with a shockwave). */
class DiveLand : Action("diveLand") {
    override val interruptible get() = false
    private var started = false
    override fun start(s: CharacterSimulation) {
        if (s.surface == Surface.FLOOR) return
        s.hangingFromWeb = false; s.surface = Surface.AIR
        s.physics.launch(0f, 1600f * s.settings.density); started = true
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean = !started || s.physics.motion == Motion.REST
}

/** Ranged power. [power]: arrow, repulsor, beam, sting (SHOOT pose) or shield, hammer (THROW pose). Spawns the matching effect aimed across the screen. */
class Fire(private val power: String) : Action("fire:$power") {
    private var t = 0f; private var fired = false; private var skip = false
    override fun start(s: CharacterSimulation) {
        val st = if (power == "shield" || power == "hammer") CharState.THROW else CharState.SHOOT
        s.facing = if (s.x < (s.bounds.center.left + s.bounds.center.right) / 2f) 1 else -1 // aim at the far side of the screen
        if (!s.enter(st)) skip = true
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        t += dt
        if (!fired && t >= 0.4f) {
            fired = true
            val sz = s.bounds.size; val u = s.bounds.usable
            val hx = s.x + s.facing * 0.3f * sz; val hy = s.y - 0.1f * sz
            val tx = if (s.facing > 0) u.right - sz * 0.7f else u.left + sz * 0.7f
            val ty = (s.y - s.rng.nextFloat() * u.height * 0.18f).coerceIn(u.top + sz, u.bottom - sz)
            val life = when (power) { "arrow" -> 1.4f; "shield" -> 1.5f; "hammer" -> 1.6f; "beam" -> 0.9f; "sting" -> 0.45f; else -> 0.8f }
            s.spawn(power, hx, hy, if (power == "sting") hx + s.facing * sz * 2.2f else tx, ty, life, s.facing)
        }
        return t >= (if (power == "arrow" || power == "shield" || power == "hammer") 1.7f else 1.2f)
    }
}

/** Martial-arts combo: FIGHT pose with impact flashes in front of the fists. */
class Combo(private val sec: Float = 2.2f) : Action("combo") {
    private var t = 0f; private var next = 0.25f; private var skip = false
    override fun start(s: CharacterSimulation) { if (!s.enter(CharState.FIGHT)) skip = true }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        t += dt
        if (t >= next) { next += 0.34f; val sz = s.bounds.size; s.spawn("impact", s.x + s.facing * 0.46f * sz, s.y - 0.02f * sz + (s.rng.nextFloat() - 0.5f) * 0.2f * sz, 0f, 0f, 0.35f, s.facing) }
        return t >= sec
    }
}

/** An acrobatic flip: a hop with a full spin in the air. */
class Flip(private val dx: Float) : Action("flip") {
    override val interruptible get() = false
    private var started = false
    override fun start(s: CharacterSimulation) {
        if (Capability.CAN_JUMP !in s.caps || s.surface != Surface.FLOOR) return
        val g = s.physics.gravity; val rise = s.bounds.usable.height * 0.12f
        val ta = sqrt(2f * rise / g)
        s.facing = if (dx >= 0) 1 else -1; s.surface = Surface.AIR
        s.physics.launch(dx / (2f * ta), -sqrt(2f * g * rise)); s.spinSpeed = 720f * s.facing; started = true
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (!started) return true
        if (s.physics.motion == Motion.REST) { s.spinSpeed = 0f; return true }
        return false
    }
}

/** What a flying hero leaves behind: suit jets under the boots, Mjolnir's sparks, or a coloured glow. */
private fun trail(s: CharacterSimulation, ux: Float, uy: Float) {
    val sz = s.bounds.size
    when (s.persona) {
        "ironman" -> s.spawn("jet", s.x, s.y + 0.4f * sz, s.x - ux * 0.35f * sz, s.y + 0.4f * sz + (0.45f - uy * 0.3f) * sz, if (uy > 0.5f) 0.1f else 0.32f, s.facing)
        "thor" -> s.spawn("spark", s.x + s.facing * 0.2f * sz, s.y - 0.1f * sz, s.x - ux * 0.6f * sz, s.y - uy * 0.6f * sz, 0.35f, s.facing)
        else -> s.spawn("trail", s.x - ux * 0.3f * sz, s.y - uy * 0.3f * sz, 0f, 0f, 0.45f, s.facing, s.persona)
    }
}

/** Ground-pound: SMASH pose. [glass] = punching the screen itself in mid-air (cracks spread all round); otherwise the floor splits upwards. */
class Smash(private val glass: Boolean = false) : Action("smash") {
    private var t = 0f; private var hits = 0; private var skip = false
    override fun start(s: CharacterSimulation) { if (!s.enter(CharState.SMASH)) skip = true }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        t += dt
        if (hits < 2 && t >= 0.2f + hits * 0.45f) {
            val sz = s.bounds.size; val cy = if (glass) s.y else s.y + 0.5f * sz
            if (hits == 0) s.spawn("crack", s.x, cy, 0f, 0f, 2.8f, 1, if (glass) "glass" else "floor")
            if (glass) s.spawn("impact", s.x + s.facing * 0.3f * sz, s.y - 0.1f * sz, 0f, 0f, 0.4f, s.facing) else s.spawn("shockwave", s.x, cy, 0f, 0f, 0.9f, 1, "big")
            hits++
        }
        return t >= 1.1f
    }
}

/** Runs [block] once, instantly (used to spawn effects between steps). */
class Do(private val block: (CharacterSimulation) -> Unit) : Action("do") {
    override fun update(s: CharacterSimulation, dt: Float): Boolean { block(s); return true }
}

/** Captain America: throws the shield at the far wall, sprints after it, and catches it on the rebound. */
class ShieldRun : Action("shieldRun") {
    private var t = 0f; private var phase = 0; private var skip = false
    private var x0 = 0f; private var catchX = 0f; private var wallX = 0f; private var wallY = 0f
    override fun start(s: CharacterSimulation) {
        if (s.surface != Surface.FLOOR || Capability.CAN_THROW !in s.caps) { skip = true; return }
        val c = s.bounds.center; val u = s.bounds.usable
        s.facing = if (s.x < (c.left + c.right) / 2f) 1 else -1
        if (!s.enter(CharState.THROW)) { skip = true; return }
        x0 = s.x; catchX = s.bounds.clampX(s.x + s.facing * c.width * 0.5f)
        wallX = if (s.facing > 0) u.right - 0.12f * s.bounds.size else u.left + 0.12f * s.bounds.size
        wallY = (s.y - u.height * 0.22f).coerceAtLeast(u.top + s.bounds.size)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        t += dt
        val sz = s.bounds.size; val hy = s.y + 0.05f * sz
        if (phase == 0 && t >= THROW) { phase = 1; s.spawn("disc", s.x + s.facing * 0.3f * sz, s.y - 0.1f * sz, wallX, wallY, OUT, s.facing); s.enter(CharState.RUN) }
        if (phase == 1 && t >= THROW + OUT) { phase = 2; s.spawn("impact", wallX, wallY, 0f, 0f, 0.4f, s.facing); s.spawn("disc", wallX, wallY, catchX + s.facing * 0.2f * sz, hy, BACK, -s.facing) }
        if (phase >= 1) s.physics.rest(x0 + (catchX - x0) * ((t - THROW) / (OUT + BACK)).coerceIn(0f, 1f), s.y)
        if (t < THROW + OUT + BACK) return false
        s.spawn("impact", catchX + s.facing * 0.2f * sz, hy, 0f, 0f, 0.3f, s.facing)
        return true
    }
    private companion object { const val THROW = 0.4f; const val OUT = 0.6f; const val BACK = 0.7f }
}

/** Mystic portal teleport: a circle opens, the character shrinks into it, reappears from a second one. */
class Teleport(private val tx: Float, private val ty: Float) : Action("teleport") {
    override val interruptible get() = false
    private var t = 0f; private var moved = false; private var skip = false
    override fun start(s: CharacterSimulation) {
        if (!s.enter(CharState.CAST)) { skip = true; return }
        s.spawn("portal", s.x, s.y, 0f, 0f, 1.1f, 1)
    }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) return true
        t += dt
        when {
            t < 0.55f -> s.scale = 1f
            t < 0.9f -> s.scale = 1f - (t - 0.55f) / 0.35f
            !moved -> { moved = true; s.scale = 0f; s.physics.rest(s.bounds.clampX(tx), s.bounds.clampY(ty)); s.surface = if (s.y >= s.bounds.center.bottom - 1f) Surface.FLOOR else Surface.FLOATING; s.spawn("portal", s.x, s.y, 0f, 0f, 1.0f, 1) }
            t < 1.3f -> s.scale = ((t - 0.9f) / 0.4f).coerceIn(0f, 1f)
            else -> { s.scale = 1f; return true }
        }
        return false
    }
    override fun cancel(s: CharacterSimulation) { s.scale = 1f }
}

/** Shrinks or grows to [target] (1 = normal) over [sec]. Ant-Man / Wasp sequences walk around in between. */
class SetScale(private val target: Float, private val sec: Float = 0.4f) : Action("scale") {
    private var from = 1f; private var t = 0f; private var skip = false
    override fun start(s: CharacterSimulation) { from = s.scale; if (!s.enter(CharState.SHRINK)) skip = true else s.spawn("sparkle", s.x, s.y, 0f, 0f, sec + 0.2f, 1) }
    override fun update(s: CharacterSimulation, dt: Float): Boolean {
        if (skip) { s.scale = target; return true }
        t += dt; val k = (t / sec).coerceIn(0f, 1f); s.scale = from + (target - from) * k
        return k >= 1f
    }
}

/** Thor: a lightning bolt from the top of the screen strikes the character (pure effect, instant). */
class Zap : Action("zap") {
    override fun update(s: CharacterSimulation, dt: Float): Boolean { s.spawn("lightning", s.x, s.bounds.usable.top, s.x, s.y, 0.55f, 1); return true }
}
