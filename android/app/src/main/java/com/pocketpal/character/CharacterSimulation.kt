package com.pocketpal.character

import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class ReminderKind { SCREEN_TIME, WATER, CUSTOM, FOCUS_START, FOCUS_END, SLEEP, COMPLETED }
enum class SpeechKind { TAP, HELLO }

interface SimListener {
    /** The character has reached the pose for [kind]; the host should show its speech bubble now. */
    fun onReminderPose(kind: ReminderKind) {}
    fun onSpeech(kind: SpeechKind) {}
    fun onSequence(name: String) {}
}

/**
 * Platform-independent character simulation: surfaces, physics, web, state machine, gestures and autonomy.
 * Contains no Android classes so it is unit-testable on a JVM, and it is driven by the host calling
 * [step] only while [needsFrames] is true (and [idleTick] at a very low rate otherwise).
 */
class CharacterSimulation(
    val caps: Set<Capability>,
    bounds: ScreenBoundaryManager,
    val settings: MovementSettings,
    seed: Long = 1L,
) {
    var bounds: ScreenBoundaryManager = bounds; private set
    val rng = Random(seed)
    val sm = CharacterStateMachine(caps)
    val physics = CharacterPhysicsEngine(settings.gravityDp * settings.density) { this.bounds }
    var anchors = WebAnchorManager(bounds, rng); private set
    val swing = WebSwingController(this)
    val scheduler = CharacterMovementScheduler(rng)
    private val behavior = CharacterBehaviorEngine(this)
    var listener: SimListener? = null
    /** Which character this is (e.g. "hawkeye"); only used to pick the flavour of a power (arrow vs repulsor vs beam...). Set by the host. */
    var persona: String = ""

    val x: Float get() = physics.x
    val y: Float get() = physics.y
    var surface = Surface.FLOATING
    var facing = 1
    var rotation = 0f; private set
    var web: Web? = null
    var held = false; private set
    var bubbleVisible = false
    /** When false, double-tap swings, flings and tap-hops are disabled (the user turned gesture movement off). */
    var gesturesMove = true
    var hangingFromWeb = false
    var sequenceName: String? = null; private set

    /** Visual effects in flight (arrows, bolts, shockwaves, portals...). Positions are screen pixels; renderers draw them from [simTime]. */
    class Effect(val kind: String, val x: Float, val y: Float, val x2: Float, val y2: Float, val born: Float, val life: Float, val dir: Int, val variant: String)
    val effects = ArrayList<Effect>()
    val simTime: Float get() = time
    fun spawn(kind: String, x: Float, y: Float, x2: Float, y2: Float, life: Float, dir: Int = 1, variant: String = "") { effects.add(Effect(kind, x, y, x2, y2, time, life, dir, variant)) }
    /** Drawn size factor (1 = normal): shrinking heroes and portal teleports. Renderers scale around the feet. */
    var scale = 1f
    /** Degrees per second of an in-air flip (0 = none). */
    var spinSpeed = 0f
    val state: CharState get() = sm.current

    private var current: Action? = null
    private val queue = ArrayDeque<Action>()
    private var pending: Triple<String, List<Action>, List<Action>?>? = null
    private var fallback: List<Action>? = null
    private var homeRetryAt = 0f
    private var time = 0f
    private var landingUntil = 0f
    private var blockedUntil = 0f
    private var swayTimer = 0f

    init {
        physics.rest(bounds.center.right, (bounds.center.top + bounds.center.bottom) * 0.6f)
        applySettings()
    }

    fun applySettings() {
        physics.gravity = settings.gravityDp * settings.density
        scheduler.frequency = settings.frequency
        scheduler.reset()
    }

    /** True while the character is physically travelling (drives the higher frame rate). */
    val isTravelling: Boolean
        get() = physics.motion != Motion.REST || sm.current == CharState.WALL_CRAWL_UP || sm.current == CharState.WALL_CRAWL_DOWN ||
            sm.current == CharState.CEILING_CRAWL || sm.current == CharState.WEB_PULL ||
            sm.current == CharState.FLY || sm.current == CharState.RUN || effects.isNotEmpty()

    /** Play a named animation/movement on demand (in-app previews, quick actions). Returns false if unsupported here. */
    fun playDemo(name: String): Boolean {
        val seq = behavior.demo(name)
        if (seq != null) return startSequence(seq.name, seq.actions, priority = true)
        // From the ceiling / a hanging web some demos are impossible; come down first, then play the demo from where he lands.
        if (name in setOf("swing", "crawl", "jump") && (surface == Surface.CEILING || hangingFromWeb)) {
            val drop: Action = if (hangingFromWeb) ReleaseWeb() else JumpTo(x, bounds.center.bottom)
            return startSequence("demo_$name", listOf(drop, Then { behavior.demo(name)?.actions ?: emptyList() }), priority = true)
        }
        return false
    }

    /** Puts [list] at the front of the running sequence (used by [Then]). */
    fun injectActions(list: List<Action>) { for (a in list.reversed()) queue.addFirst(a) }

    fun crawlSpeed() = 70f * settings.density * settings.movementSpeed

    val needsFrames: Boolean
        get() = held || current != null || queue.isNotEmpty() || pending != null || physics.motion != Motion.REST ||
            sm.blend < 1f || time < landingUntil || web != null || effects.isNotEmpty() || scale != 1f || spinSpeed != 0f || abs(angleDiff(targetRotation(), rotation)) > 0.5f

    // ---------------------------------------------------------------- stepping

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        time += dt
        sm.update(dt)
        tickWeb(dt)
        if (effects.isNotEmpty()) effects.removeAll { time > it.born + it.life }
        if (!held) {
            val c = physics.step(dt)
            if (c != Collision.NONE) onCollision(c)
            if (physics.motion == Motion.BALLISTIC) updateAirState()
            maintainHang(dt)
            if (time >= landingUntil) {
                runActions(dt)
                if (sm.current == CharState.SUPERHERO_LANDING && current == null && queue.isEmpty()) enter(CharState.IDLE)
            }
            autonomy(dt)
        }
        updateRotation(dt)
    }

    /** Called at ~1 Hz by the host while resting: only advances the autonomy clock. */
    fun idleTick(dtSec: Float) { time += dtSec; if (effects.isNotEmpty()) effects.removeAll { time > it.born + it.life }; autonomy(dtSec) }

    private fun autonomy(dt: Float) {
        val idle = current == null && queue.isEmpty() && pending == null && safeToStart() && time >= landingUntil
        val allowed = idle && !held && !bubbleVisible && time >= blockedUntil
        // Modes with a resting stance (hanging, on a wall, asleep) return to it whenever idle, without waiting for the scheduler.
        if (allowed && time >= homeRetryAt) {
            homeRetryAt = time + (if (settings.mode == DisplayMode.PATROL || (settings.mode == DisplayMode.FREE_ROAMING && Capability.CAN_SWING !in caps)) 1.5f else 5f)
            if (!settings.reducedMotion) behavior.homeSequence()?.let { if (startSequence(it.name, it.actions)) return }
        }
        scheduler.tick(dt, paused = !allowed)
        if (allowed && scheduler.isDue && !settings.reducedMotion) {
            val seq = behavior.pick()
            if (seq == null) scheduler.deferShort() else { startSequence(seq.name, seq.actions); scheduler.reset() }
        }
    }

    private fun safeToStart() = physics.motion == Motion.REST || (physics.motion == Motion.PENDULUM && hangingFromWeb)

    private fun runActions(dt: Float) {
        if (current == null) {
            if (pending != null && safeToStart()) {
                val p = pending!!; pending = null
                begin(p.first, p.second, p.third)
            }
            if (current == null) {
                if (queue.isEmpty()) return
                val a = queue.removeFirst(); current = a; a.start(this)
                if (current !== a) return
            }
        }
        val a = current ?: return
        if (a.update(this, dt)) {
            current = null
            if (queue.isEmpty()) sequenceName = null
        }
    }

    // ---------------------------------------------------------------- sequences

    fun startSequence(name: String, actions: List<Action>, priority: Boolean = false, onAbort: List<Action>? = null): Boolean {
        val busy = current != null || queue.isNotEmpty()
        if (busy && !priority) return false
        if (!safeToStart() || (busy && current?.interruptible == false)) {
            if (!priority) return false
            pending = Triple(name, actions, onAbort); return true
        }
        if (busy) cancelAll()
        begin(name, actions, onAbort)
        return true
    }

    private fun begin(name: String, actions: List<Action>, onAbort: List<Action>? = null) {
        sequenceName = name; fallback = onAbort
        queue.clear(); queue.addAll(actions)
        listener?.onSequence(name)
    }

    private fun cancelAll() {
        current?.cancel(this); current = null; queue.clear(); sequenceName = null
    }

    /** Give up on the running sequence (e.g. no valid web anchor). A reminder's fallback still runs so it is never lost. */
    fun abortSequence() {
        val fb = fallback; val name = sequenceName
        cancelAll(); pending = null; fallback = null
        if (physics.motion != Motion.PENDULUM) web?.retracting = true
        if (sm.canEnter(CharState.IDLE)) sm.tryEnter(CharState.IDLE)
        if (fb != null) { queue.addAll(fb); sequenceName = "$name:fallback" }
    }

    /** Enter [st] if legal, going via IDLE when needed. Returns false (and counts a refusal) otherwise. */
    fun enter(st: CharState): Boolean {
        if (sm.canEnter(st)) return sm.tryEnter(st)
        val viaIdle = sm.canEnter(CharState.IDLE) &&
            CharacterStateMachine.table[CharState.IDLE]?.contains(st) == true &&
            (st.requires == null || st.requires in caps)
        if (viaIdle) { sm.tryEnter(CharState.IDLE); return sm.tryEnter(st) }
        return sm.tryEnter(st)
    }

    // ---------------------------------------------------------------- physics events

    private fun updateAirState() {
        if (sm.current == CharState.WEB_SHOOT) return
        val want = if (physics.vy < 0f && Capability.CAN_JUMP in caps) CharState.JUMP else CharState.FALL
        if (sm.canEnter(want)) sm.tryEnter(want)
    }

    private fun onCollision(c: Collision) {
        if (physics.motion == Motion.PENDULUM && hangingFromWeb && (c == Collision.LEFT || c == Collision.RIGHT)) {
            physics.bounceAtX(if (c == Collision.LEFT) bounds.center.left else bounds.center.right); return
        }
        if (physics.motion == Motion.PENDULUM) {
            swing.release(); hangingFromWeb = false
            physics.x = bounds.clampX(physics.x); physics.y = min(physics.y, bounds.center.bottom)
            return
        }
        when (c) {
            Collision.FLOOR -> land()
            Collision.LEFT -> if (Capability.CAN_WALL_CRAWL in caps) attach(Surface.LEFT_WALL)
            Collision.RIGHT -> if (Capability.CAN_WALL_CRAWL in caps) attach(Surface.RIGHT_WALL)
            Collision.CEILING -> if (Capability.CAN_WALL_CRAWL in caps) attach(Surface.CEILING)
            Collision.NONE -> {}
        }
    }

    private fun land() {
        val impact = physics.lastImpact
        surface = Surface.FLOOR; hangingFromWeb = false
        web?.retracting = true
        if (impact > 650f * settings.density && sm.canEnter(CharState.SUPERHERO_LANDING)) {
            sm.tryEnter(CharState.SUPERHERO_LANDING); landingUntil = time + 0.7f
            // every superhero landing kicks up a dust ring (bigger for smashers)
            spawn("shockwave", x, y + 0.5f * bounds.size, 0f, 0f, 1.1f, 1, if (Capability.CAN_SMASH in caps) "big" else "small")
            if (persona == "thor") spawn("thunder", x, y + 0.2f * bounds.size, 0f, 0f, 0.8f, 1, "blue")
        } else if (sm.canEnter(CharState.IDLE)) sm.tryEnter(CharState.IDLE)
    }

    /** Stick to a screen edge. Position is already on (or is moved onto) that edge; rotation then eases to match. */
    fun attach(s: Surface) {
        val b = bounds
        when (s) {
            Surface.LEFT_WALL, Surface.RIGHT_WALL -> physics.rest(b.wallX(s), b.clampY(physics.y))
            Surface.CEILING -> physics.rest(b.clampX(physics.x), b.center.top)
            Surface.FLOOR -> physics.rest(b.clampX(physics.x), b.center.bottom)
            else -> physics.rest(physics.x, physics.y)
        }
        surface = s; hangingFromWeb = false
        if (sm.canEnter(CharState.IDLE)) sm.tryEnter(CharState.IDLE)
    }

    private fun tickWeb(dt: Float) {
        val w = web ?: return
        if (w.retracting) { w.extend -= dt / 0.2f; if (w.extend <= 0f) web = null }
    }

    private fun maintainHang(dt: Float) {
        if (!hangingFromWeb || physics.motion != Motion.PENDULUM) return
        swayTimer += dt
        if (swayTimer > 2.2f && abs(physics.omega) < 0.25f) { physics.omega += if (physics.theta > 0) -0.5f else 0.5f; swayTimer = 0f }
    }

    // ---------------------------------------------------------------- orientation

    private fun targetRotation(): Float = when {
        physics.motion == Motion.PENDULUM ->
            if (hangingFromWeb) 180f - (physics.theta * (180f / PI.toFloat()))
            else -(physics.theta * (180f / PI.toFloat())) * 0.7f
        else -> when (surface) { Surface.LEFT_WALL -> 90f; Surface.RIGHT_WALL -> -90f; Surface.CEILING -> 180f; else -> 0f }
    }

    private fun angleDiff(t: Float, c: Float): Float = (((t - c) % 360f) + 540f) % 360f - 180f

    private fun updateRotation(dt: Float) {
        val maxStep = (if (physics.motion == Motion.PENDULUM) 2000f else 720f) * dt
        if (spinSpeed != 0f) rotation += spinSpeed * dt
        else rotation += angleDiff(targetRotation(), rotation).coerceIn(-maxStep, maxStep)
    }

    /** World position of the web attach point: the hand normally, the feet while hanging upside down. */
    val attachX: Float get() = localToWorld(true)
    val attachY: Float get() = localToWorld(false)
    /** Web attach points as fractions of character size (hand while swinging, feet while hanging). Characters may override via manifest. */
    var handX = 0.28f; var handY = -0.10f; var feetY = 0.52f

    private fun localToWorld(isX: Boolean): Float {
        val sz = bounds.size
        val lx = if (hangingFromWeb) 0f else handX * sz * facing
        val ly = if (hangingFromWeb) feetY * sz else handY * sz
        val r = (rotation * (PI.toFloat() / 180f)).toDouble()
        return if (isX) (x + lx * cos(r) - ly * sin(r)).toFloat() else (y + lx * sin(r) + ly * cos(r)).toFloat()
    }

    // ---------------------------------------------------------------- host API

    fun setBounds(nb: ScreenBoundaryManager) {
        val ob = bounds
        val fx = (x - ob.center.left) / max(ob.center.width, 1f)
        val fy = (y - ob.center.top) / max(ob.center.height, 1f)
        if (physics.motion == Motion.PENDULUM) { swing.release(); hangingFromWeb = false }
        bounds = nb; anchors = WebAnchorManager(nb, rng)
        physics.rest(nb.center.left + fx * nb.center.width, nb.center.top + fy * nb.center.height)
        when (surface) {
            Surface.LEFT_WALL, Surface.RIGHT_WALL, Surface.CEILING, Surface.FLOOR -> attach(surface)
            else -> { if (physics.motion == Motion.REST) physics.rest(physics.x, physics.y) }
        }
        web = null
    }

    fun setMode(m: DisplayMode) {
        settings.mode = m
        val seq = behavior.homeSequence() ?: return
        startSequence(seq.name, seq.actions, priority = true)
    }

    fun setFocus(on: Boolean) { scheduler.slowdown = if (on) 4f else 1f; scheduler.reset() }

    fun triggerReminder(kind: ReminderKind) {
        val seq = behavior.reminderSequence(kind)
        startSequence(seq.name, seq.actions, priority = true, onAbort = seq.fallback)
        blockedUntil = 0f
    }

    // ---- gestures ----

    /**
     * Tap at ([rx], [ry]) = offset from the character centre as a fraction of its size (-0.5..0.5). The upper part is the head:
     * a head tap makes a ring of stars circle it (DIZZY) and then a reaction; a body tap tickles (laugh / cute / wink / wave).
     */
    fun onTapAt(rx: Float, ry: Float) {
        if (held) return
        listener?.onSpeech(SpeechKind.TAP)
        if (physics.motion != Motion.REST && !hangingFromWeb) return
        val head = ry < 0.04f
        val acts = ArrayList<Action>()
        if (head) {
            acts.add(Hold(CharState.DIZZY, 1.8f))
            val r = rng.nextFloat()
            acts.add(Hold(when { r < 0.3f -> CharState.SURPRISED; r < 0.6f -> CharState.LAUGHING; r < 0.85f -> CharState.CUTE; r < 0.93f -> CharState.ANGRY; else -> CharState.SAD }, 1.8f))
        } else {
            val opts = listOf(CharState.LAUGHING, CharState.CUTE, CharState.WINK, CharState.WAVING)
            acts.add(Hold(opts[rng.nextInt(opts.size)], 1.8f))
        }
        if (!hangingFromWeb) startSequence("tap", acts, priority = true) else physics.omega += 1.0f
    }

    fun onTap() {
        if (held) return
        listener?.onSpeech(SpeechKind.TAP)
        val safe = physics.motion == Motion.REST && sm.canEnter(CharState.WAVING)
        if (safe) {
            val acts = ArrayList<Action>()
            acts.add(Hold(CharState.WAVING, 1.4f))
            if (gesturesMove && Capability.CAN_JUMP in caps && rng.nextFloat() < 0.25f && (surface == Surface.FLOOR || surface == Surface.FLOATING))
                acts.add(JumpTo(x, y, hover = surface == Surface.FLOATING))
            startSequence("tap", acts, priority = true)
        } else if (hangingFromWeb) physics.omega += 1.0f
    }

    fun onDoubleTap() {
        if (held || !gesturesMove) return
        val dir = anchors.directionWithRoom(x)
        val acts: List<Action> = when {
            hangingFromWeb -> listOf(ReleaseWeb(), Hold(CharState.SITTING, 1.5f))
            Capability.CAN_SWING in caps && physics.motion == Motion.REST && sm.canEnter(CharState.WEB_SHOOT) ->
                behavior.swingActions(dir, null) + Hold(CharState.IDLE, 0.5f)
            physics.motion == Motion.REST && behavior.signature() != null -> behavior.signature()!!
            Capability.CAN_JUMP in caps && physics.motion == Motion.REST ->
                listOf(JumpTo(bounds.clampX(x + dir * bounds.usable.width * 0.4f), y, hover = surface == Surface.FLOATING))
            else -> return
        }
        startSequence("double_tap_swing", acts, priority = true)
    }

    fun onDragStart() {
        cancelAll(); pending = null
        if (physics.motion == Motion.PENDULUM) physics.releaseWeb()
        web = null; hangingFromWeb = false; swing.let { physics.timeScale = 1f }
        physics.rest(x, y)
        held = true; surface = Surface.FLOATING
        sm.interrupt(CharState.IDLE)
        blockedUntil = time + 8f
    }

    fun onDragMove(cx: Float, cy: Float) { if (held) physics.rest(bounds.clampX(cx), bounds.clampY(cy)) }

    /** [vxPx]/[vyPx] is the release velocity in px/s; a fast flick becomes a controlled jump/swing instead of a drop. */
    fun onDragEnd(vxPx: Float = 0f, vyPx: Float = 0f) {
        if (!held) return
        held = false
        if (gesturesMove && (vxPx != 0f || vyPx != 0f)) {
            surface = Surface.FLOATING
            if (onFling(vxPx, vyPx)) return
        }
        val b = bounds; val near = b.size * 0.6f
        val m = settings.mode
        when {
            m == DisplayMode.FLOATING || m == DisplayMode.SLEEP -> surface = Surface.FLOATING
            Capability.CAN_WALL_CRAWL in caps && x - b.center.left < near -> attach(Surface.LEFT_WALL)
            Capability.CAN_WALL_CRAWL in caps && b.center.right - x < near -> attach(Surface.RIGHT_WALL)
            Capability.CAN_WALL_CRAWL in caps && y - b.center.top < near -> attach(Surface.CEILING)
            m == DisplayMode.HANGING && Capability.CAN_HANG in caps -> {
                web = Web(x, b.usable.top, 1f)
                physics.timeScale = 1f
                physics.attachWeb(x, b.usable.top); physics.omega = 0.4f
                surface = Surface.WEB; hangingFromWeb = true
                enter(CharState.HANG_IDLE)
            }
            else -> { surface = Surface.AIR; physics.launch(0f, 0f) }
        }
    }

    /** Fling velocity in px/s. Upward flings swing (if able), others jump. */
    fun onFling(vxPx: Float, vyPx: Float): Boolean {
        if (!gesturesMove || held || physics.motion != Motion.REST) return false
        val d = settings.density
        val speed = hypot(vxPx, vyPx)
        if (speed < 600f * d) return false
        val dir = if (vxPx >= 0) 1 else -1
        if (Capability.CAN_SWING in caps && vyPx < -abs(vxPx) * 0.7f && sm.canEnter(CharState.WEB_SHOOT)) {
            return startSequence("fling_swing", behavior.swingActions(dir, null) + Hold(CharState.IDLE, 0.5f), priority = true)
        } else if (Capability.CAN_JUMP in caps && sm.canEnter(CharState.JUMP)) {
            val cap = 1500f * d * settings.jumpForce
            val k = min(1f, cap / speed) * 0.6f
            cancelAll()
            surface = Surface.AIR
            physics.launch(vxPx * k, min(vyPx * k, -250f * d))
            return true
        }
        return false
    }

    fun suspendAutonomy(sec: Float) { blockedUntil = time + sec }
}
