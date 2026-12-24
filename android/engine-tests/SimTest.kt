import com.pocketpal.character.*
import kotlin.math.*

val SPIDEY = setOf(Capability.CAN_WALK, Capability.CAN_JUMP, Capability.CAN_SWING, Capability.CAN_HANG, Capability.CAN_WALL_CRAWL, Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS)
val CAT = setOf(Capability.CAN_WALK, Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS)
const val D = 2.75f
var failures = 0
fun check(c: Boolean, msg: String) { if (!c) { failures++; println("  FAIL: $msg") } }

fun bounds(w: Float = 1080f, h: Float = 2340f, size: Float = 96f * D) =
    ScreenBoundaryManager(Box(0f, 80f, w, h - 130f), size)

fun settings(mode: DisplayMode = DisplayMode.FREE_ROAMING, f: Frequency = Frequency.ACTIVE) =
    MovementSettings(mode = mode, frequency = f, density = D)

class Rec : SimListener {
    val seqs = HashMap<String, Int>(); val poses = ArrayList<ReminderKind>(); var speech = 0
    override fun onSequence(name: String) { seqs.merge(name, 1, Int::plus) }
    override fun onReminderPose(kind: ReminderKind) { poses.add(kind) }
    override fun onSpeech(kind: SpeechKind) { speech++ }
}

/** Runs [secs] of 60fps sim, asserting invariants every frame. Returns visited states. */
fun run(sim: CharacterSimulation, secs: Float, label: String, hook: ((Float) -> Unit)? = null): Set<CharState> {
    val visited = HashSet<CharState>()
    var px = sim.x; var py = sim.y; var pr = sim.rotation
    val dt = 1f / 60f; var t = 0f
    while (t < secs) {
        hook?.invoke(t)
        sim.step(dt); t += dt
        visited.add(sim.state)
        val b = sim.bounds.center
        check(sim.x.isFinite() && sim.y.isFinite(), "$label NaN at t=$t")
        check(sim.x in b.left - 1f..b.right + 1f && sim.y in b.top - 1f..b.bottom + 1f, "$label out of bounds (${sim.x},${sim.y}) state=${sim.state} t=$t")
        val moved = hypot(sim.x - px, sim.y - py)
        check(moved <= 100f, "$label teleport ${moved}px in one frame state=${sim.state} seq=${sim.sequenceName} t=$t")
        val dr = abs(((sim.rotation - pr + 540f) % 360f + 360f) % 360f - 180f)
        check(dr <= 40f, "$label rotation jump ${dr} state=${sim.state} t=$t")
        val w = sim.web
        if (w != null && sim.physics.motion == Motion.PENDULUM) {
            val l = hypot(sim.x - w.ax, sim.y - w.ay)
            check(abs(l - sim.physics.length) < 1.5f, "$label web length mismatch $l vs ${sim.physics.length}")
        }
        px = sim.x; py = sim.y; pr = sim.rotation
    }
    return visited
}

fun main() {
    println("== 1. pendulum period matches 2*pi*sqrt(L/g)")
    run {
        val p = CharacterPhysicsEngine(1800f * D) { bounds() }
        p.damping = 0f
        p.rest(540f + 300f * sin(0.1f), 100f + 300f * cos(0.1f))
        p.attachWeb(540f, 100f)
        var t = 0f; var lastSign = sign(p.theta); val crossings = ArrayList<Float>()
        while (t < 10f) { p.step(1f / 60f); t += 1f / 60f; val sg = sign(p.theta); if (sg != lastSign && sg != 0f) { crossings.add(t); lastSign = sg } }
        val period = (crossings[2] - crossings[0])
        val expected = (2 * PI * sqrt(300.0 / (1800.0 * D))).toFloat()
        println("  period=$period expected=$expected")
        check(abs(period - expected) / expected < 0.03f, "pendulum period off")
        p.attachWeb(540f, 100f)
        p.damping = 0.15f
    }

    println("== 2. long autonomous runs, 12 seeds x 20 min (invariants every frame)")
    val seqTotals = HashMap<String, Int>(); val allStates = HashSet<CharState>(); var refusals = 0
    for (seed in 1L..12L) {
        val sim = CharacterSimulation(SPIDEY, bounds(), settings(), seed); val rec = Rec(); sim.listener = rec
        allStates += run(sim, 1200f, "seed$seed")
        rec.seqs.forEach { (k, v) -> seqTotals.merge(k, v, Int::plus) }
        refusals += sim.sm.refused
        if (sim.sm.log.isNotEmpty()) println("  seed$seed refusals: ${sim.sm.log.take(3)}")
    }
    println("  sequences run: ${seqTotals.toSortedMap()}")
    println("  states visited: ${allStates.map { it.name }.sorted()}")
    check(refusals == 0, "illegal state transitions attempted: $refusals")
    for (n in listOf("swing_wall_crawl", "hang_drop_sit", "crawl_jump_swing_hang", "wave_jump_ceiling_sleep")) check((seqTotals[n] ?: 0) > 0, "example sequence '$n' never ran")
    val movement = setOf(CharState.WEB_SWING_LEFT, CharState.WEB_SWING_RIGHT, CharState.WEB_SHOOT, CharState.HANG_UPSIDE_DOWN, CharState.HANG_IDLE, CharState.WALL_CRAWL_UP,
        CharState.WALL_CRAWL_DOWN, CharState.CEILING_CRAWL, CharState.JUMP, CharState.FALL, CharState.SUPERHERO_LANDING, CharState.SITTING, CharState.SLEEPING, CharState.WAVING, CharState.WEB_PULL)
    for (s in movement) check(s in allStates, "state $s never visited autonomously")

    println("== 3. frequency presets (1 hour, count autonomous sequence starts)")
    fun starts(f: Frequency, reduced: Boolean = false): Int {
        val sim = CharacterSimulation(SPIDEY, bounds(), settings(f = f).also { it.reducedMotion = reduced }, 5); val rec = Rec(); sim.listener = rec
        run(sim, 3600f, "freq-$f"); return rec.seqs.values.sum()
    }
    val calm = starts(Frequency.CALM); val normal = starts(Frequency.NORMAL); val active = starts(Frequency.ACTIVE)
    println("  calm=$calm normal=$normal active=$active manual=${starts(Frequency.MANUAL)} reduced=${starts(Frequency.ACTIVE, true)}")
    check(calm in 8..22, "CALM expected ~one per 3-5min (+sequence time), got $calm")
    check(normal in 20..60, "NORMAL expected ~one per 60-120s, got $normal")
    check(active in 60..200, "ACTIVE expected ~one per 15-30s, got $active")
    check(starts(Frequency.MANUAL) == 0, "MANUAL must never move on its own")
    check(starts(Frequency.ACTIVE, true) == 0, "reduced motion must suppress autonomous movement")

    println("== 4. bubble visible pauses autonomy; first move is not immediate")
    run {
        val sim = CharacterSimulation(SPIDEY, bounds(), settings(), 3); val rec = Rec(); sim.listener = rec
        sim.bubbleVisible = true; run(sim, 300f, "bubble")
        check(rec.seqs.isEmpty(), "moved while speech bubble visible")
    }

    println("== 5. gestures")
    run {
        val sim = CharacterSimulation(SPIDEY, bounds(), settings(f = Frequency.MANUAL), 2); val rec = Rec(); sim.listener = rec
        sim.onTap(); val v = run(sim, 3f, "tap")
        check(CharState.WAVING in v && rec.speech == 1, "tap should wave + speak")
        // drag then release in mid-screen => falls and lands, autonomy suspended
        sim.onDragStart(); sim.onDragMove(540f, 900f); run(sim, 0.5f, "drag")
        check(sim.held && sim.state == CharState.IDLE && sim.web == null, "drag state")
        sim.onDragEnd(); val v2 = run(sim, 6f, "release")
        check(CharState.FALL in v2, "release mid-screen should fall"); check(abs(sim.y - sim.bounds.center.bottom) < 1f, "should have landed on floor")
        // fling upward => swing
        sim.onFling(400f, -1800f * D); val v3 = run(sim, 8f, "fling")
        check(v3.any { it == CharState.WEB_SWING_LEFT || it == CharState.WEB_SWING_RIGHT } || CharState.WEB_SHOOT in v3, "upward fling should web-swing, got $v3")
        // double tap => swing to another position
        run(sim, 6f, "settle"); val x0 = sim.x
        sim.onDoubleTap(); val v4 = run(sim, 10f, "dtap")
        check(CharState.WEB_SHOOT in v4, "double tap should shoot web"); println("  double tap moved ${(sim.x - x0).roundToInt()}px")
        // drag during a swing is allowed and clean
        sim.onDoubleTap(); run(sim, 1.5f, "pre-drag"); sim.onDragStart(); check(sim.web == null && sim.physics.motion == Motion.REST, "drag mid-swing should cleanly grab")
        sim.onDragEnd(); run(sim, 6f, "post-grab")
    }

    println("== 6. reminders choreography + callbacks (Spider-Man and a no-swing character)")
    for ((name, caps) in listOf("spiderman" to SPIDEY, "cat" to CAT)) for (kind in ReminderKind.values()) {
        val sim = CharacterSimulation(caps, bounds(), settings(f = Frequency.MANUAL), 9); val rec = Rec(); sim.listener = rec
        sim.triggerReminder(kind)
        val v = run(sim, 40f, "$name-$kind") { if (rec.poses.isNotEmpty()) sim.bubbleVisible = (kind != ReminderKind.COMPLETED && kind != ReminderKind.SLEEP) && rec.poses.size == 1 && it < 25f }
        val expectsNotify = kind != ReminderKind.FOCUS_START
        check(!expectsNotify || kind in rec.poses, "$name $kind never reached its pose / notify")
        check(sim.sm.refused == 0, "$name $kind refused transitions ${sim.sm.log}")
        if (name == "spiderman") println("  $kind -> ${rec.seqs.keys} states=${v.map { it.name }.sorted()}")
    }
    run {
        val sim = CharacterSimulation(SPIDEY, bounds(), settings(f = Frequency.MANUAL), 9); sim.triggerReminder(ReminderKind.SCREEN_TIME)
        val v = run(sim, 30f, "st") { }
        check(CharState.HANG_IDLE in v || CharState.HANG_UPSIDE_DOWN in v, "screen-time reminder should hang upside down: $v")
        check(sim.hangingFromWeb, "should still be hanging while bubble pending")
    }

    println("== 7. display modes")
    for (m in DisplayMode.values()) {
        val sim = CharacterSimulation(SPIDEY, bounds(), settings(m, Frequency.ACTIVE), 4)
        sim.setMode(m); val v = run(sim, 300f, "mode-$m")
        println("  $m -> ${v.map { it.name }.sorted()}  final surface=${sim.surface}")
        when (m) {
            DisplayMode.HANGING -> check(sim.hangingFromWeb || CharState.HANG_IDLE in v, "HANGING should end hanging")
            DisplayMode.WALL_CRAWLER -> check(CharState.WALL_CRAWL_UP in v || CharState.WALL_CRAWL_DOWN in v, "WALL_CRAWLER should crawl")
            DisplayMode.WEB_SWING -> check(CharState.WEB_SWING_LEFT in v || CharState.WEB_SWING_RIGHT in v, "WEB_SWING should swing")
            DisplayMode.FLOATING -> check(v.none { it.name.startsWith("WEB_SWING") || it == CharState.WALL_CRAWL_UP }, "FLOATING must not travel: $v")
            DisplayMode.SLEEP -> check(sim.state == CharState.SLEEPING, "SLEEP should sleep, is ${sim.state}")
            else -> {}
        }
    }

    println("== 8. rotation / resize mid-run")
    run {
        val sim = CharacterSimulation(SPIDEY, bounds(), settings(), 6)
        run(sim, 100f, "pre-rotate"); sim.setBounds(bounds(2340f, 1080f)); run(sim, 120f, "landscape"); sim.setBounds(bounds(1080f, 2340f, 140f * D)); run(sim, 120f, "bigger")
    }

    println("== 9. non-swing character never uses swing/wall states")
    run {
        val sim = CharacterSimulation(CAT, bounds(), settings(), 8); val v = run(sim, 900f, "cat")
        check(v.none { it.requires != null && it.requires !in CAT }, "cat entered a state it lacks capability for: $v")
        println("  cat states: ${v.map { it.name }.sorted()}")
    }

    println("== 10. capability catalog (Kotlin side; mirrored by src/characters/catalog.ts)")
    check(CharacterCatalog.capabilities("spiderman") == SPIDEY, "spiderman capabilities")
    for (id in listOf("cat", "panda", "penguin", "dragon", "robot", "bunny", "dino", "astronaut")) check(!CharacterCatalog.usesMovementEngine(id), "$id must keep the legacy bubble")
    check(CharacterCatalog.usesMovementEngine("spiderman"), "spiderman uses the movement engine")
    check(CharacterCatalog.modeFromString("bubble") == DisplayMode.FLOATING && CharacterCatalog.modeFromString("walking") == DisplayMode.WALL_CRAWLER, "legacy mode mapping")

    println("== 11. Marvel heroes: abilities, signature moves, never a web")
    check(Capability.parse("FLY") == Capability.CAN_FLY && Capability.parse("CAN_FLY") == Capability.CAN_FLY && Capability.parse("NOPE") == null, "manifest capability spelling")
    for (id in CharacterCatalog.marvelIds) {
        val caps = CharacterCatalog.capabilities(id)
        check(Capability.CAN_SWING !in caps && Capability.CAN_WALL_CRAWL !in caps, "$id must not have Spider-Man's web")
        // the signature move on its own, from the floor and from mid-air
        for (air in listOf(false, true)) {
            val sim = CharacterSimulation(caps, bounds(), settings(f = Frequency.MANUAL), 3); sim.persona = id; sim.settings.reducedMotion = true
            sim.physics.rest(300f, if (air) 900f else sim.bounds.center.bottom); sim.surface = if (air) Surface.FLOATING else Surface.FLOOR
            check(sim.playDemo("power"), "$id has no signature move")
            val fx = HashSet<String>(); var minY = sim.y; var minX = sim.x; var maxX = sim.x; val seen = HashSet<CharState>()
            var t = 0f; var px = sim.x; var py = sim.y; var done = -1f; var maxStep = 0f
            while (t < 25f) {
                sim.step(1f / 60f); t += 1f / 60f; seen += sim.state; sim.effects.forEach { fx += it.kind }
                minY = min(minY, sim.y); minX = min(minX, sim.x); maxX = max(maxX, sim.x)
                if (id != "doctorstrange") maxStep = max(maxStep, hypot(sim.x - px, sim.y - py)); px = sim.x; py = sim.y
                if (done < 0f && sim.sequenceName == null) done = t
            }
            check(done > 0f, "$id signature never finished"); check(sim.sm.refused == 0, "$id refused ${sim.sm.log}")
            check(sim.surface == Surface.FLOOR && abs(sim.y - sim.bounds.center.bottom) < 2f, "$id should end on the floor, is ${sim.surface}")
            check(sim.scale == 1f && sim.effects.isEmpty() && !sim.needsFrames, "$id leaves something running"); check(maxStep < 130f, "$id jumped ${maxStep}px in a frame")
            check(sim.web == null && seen.none { it.name.startsWith("WEB") }, "$id used a web")
            if (!air) println("  $id ${"%.1f".format(done)}s fx=${fx.sorted()} states=${seen.map { it.name }.sorted()}")
            val c = sim.bounds.center; val span = (maxX - minX) / c.width; val top = (minY - c.top) / c.height
            when (id) {
                "thor" -> check("thunder" in fx && "lightning" in fx && "spark" in fx && top < 0.1f && span > 0.6f, "thor should storm and fly top + side: $fx top=$top span=$span")
                "ironman" -> check("jet" in fx && "repulsor" in fx && top < 0.15f && span > 0.6f, "ironman should fly around: $fx top=$top span=$span")
                "hulk" -> check("crack" in fx && "shockwave" in fx && CharState.ANGRY in seen, "hulk should crack the screen: $fx")
                "captainamerica" -> check("disc" in fx && CharState.RUN in seen && (air || span > 0.4f), "cap should run after the shield: $fx span=$span")
            }
        }
        // ten minutes of roaming: walks, says hi, and uses powers
        val sim = CharacterSimulation(caps, bounds(), settings(f = Frequency.NORMAL), 7); sim.persona = id; val rec = Rec(); sim.listener = rec
        var used = 0; var prev = CharState.IDLE; val walk = HashSet<CharState>()
        var t = 0f
        while (t < 600f) { sim.step(1f / 60f); t += 1f / 60f; walk += sim.state; if (sim.state != prev && sim.state in setOf(CharState.FLY, CharState.SMASH, CharState.THROW, CharState.SHOOT, CharState.FIGHT, CharState.CAST, CharState.SHRINK)) used++; prev = sim.state }
        check(CharState.WALK in walk && rec.speech > 5, "$id should still walk and say hi"); check(used >= 10, "$id used powers only $used times in 10 min")
        check(sim.sm.refused == 0, "$id roaming refused ${sim.sm.log.take(3)}"); check(sim.web == null, "$id web")
    }

    println(if (failures == 0) "ALL CHECKS PASSED" else "$failures FAILURES")
    kotlin.system.exitProcess(if (failures == 0) 0 else 1)
}
