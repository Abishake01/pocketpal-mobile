package com.pocketpal.character


class Sequence(val name: String, val actions: List<Action>, val fallback: List<Action>? = null)

/**
 * Chooses WHAT to do. Sequences are declared with the capabilities, surface and display modes they suit, so adding
 * a character with different abilities never touches this file: its capability set simply makes other templates eligible.
 */
class CharacterBehaviorEngine(private val s: CharacterSimulation) {

    val swingPick: (CharacterSimulation, Int) -> Anchor? = { sim, dir ->
        sim.anchors.pickForSwing(sim.x, sim.y, dir, sim.settings.webLength * sim.bounds.usable.height)
    }
    private val topPick: (CharacterSimulation, Int) -> Anchor? = { sim, _ -> Anchor(sim.x, sim.bounds.usable.top) }
    private val wallPick: (CharacterSimulation, Int) -> Anchor? = { sim, _ ->
        sim.anchors.pickForPull(sim.x, sim.y, sim.bounds.nearerWall(sim.x))
    }
    private val ceilingTarget: (CharacterSimulation) -> Pair<Anchor, Surface>? = { sim ->
        Pair(Anchor(sim.x, sim.bounds.usable.top), Surface.CEILING)
    }
    private val wallTarget: (CharacterSimulation) -> Pair<Anchor, Surface>? = { sim ->
        val w = sim.bounds.nearerWall(sim.x)
        Pair(sim.anchors.pickForPull(sim.x, sim.y, w), w)
    }

    /** Web-swing steps. A character that is too low for a pendulum leaps first and attaches at the top of the jump. */
    fun swingActions(dir: Int, wall: Surface?): List<Action> {
        val low = s.y > s.bounds.center.top + s.bounds.center.height * 0.5f
        return if (low && has(Capability.CAN_JUMP)) listOf(ApexWeb(dir, wall, swingPick), Swing(dir, wall))
        else listOf(ShootAt(dir, swingPick), Swing(dir, wall))
    }

    private fun has(vararg c: Capability) = c.all { it in s.caps }
    private val onGround get() = s.surface == Surface.FLOOR || s.surface == Surface.FLOATING
    private val onWall get() = s.surface == Surface.LEFT_WALL || s.surface == Surface.RIGHT_WALL
    private val onCeiling get() = s.surface == Surface.CEILING
    private val canSwingHere get() = has(Capability.CAN_SWING) && (onGround || onWall) &&
        s.y - s.bounds.usable.top >= s.bounds.size * 1.5f

    private class T(
        val name: String,
        val weights: Map<DisplayMode, Float>,
        val ok: () -> Boolean,
        val build: () -> List<Action>,
    )

    private fun w(free: Float = 0f, float: Float = 0f, hang: Float = 0f, wall: Float = 0f, web: Float = 0f, patrol: Float = 0f) = mapOf(
        DisplayMode.FREE_ROAMING to free, DisplayMode.FLOATING to float, DisplayMode.HANGING to hang,
        DisplayMode.WALL_CRAWLER to wall, DisplayMode.WEB_SWING to web, DisplayMode.SLEEP to 0f, DisplayMode.PATROL to patrol,
    )

    private fun rdir() = if (s.rng.nextBoolean()) 1 else -1
    private fun inwardDir() = s.anchors.directionWithRoom(s.x)
    private fun fidget(name: String, st: CharState, sec: Float, float: Float = 4f) = T(name, w(1.2f, float, 1f, 1f, 1f, 1f),
        { s.settings.randomAnimations && s.sm.canEnter(st) && !s.hangingFromWeb || (s.hangingFromWeb && s.sm.canEnter(st) && s.settings.randomAnimations) },
        { listOf(Hold(st, sec)) })

    private fun templates(): List<T> = listOf(
        // Signature powers: flight + dive-landing, arrows, repulsors, shields, smashes, combos, portals, shrinking
        T("hero_power", w(free = 5f), { onGround && powers().isNotEmpty() }) { pickPower() ?: emptyList() },
        // Example sequence 1: Idle → Web shoot → Swing → Wall attach → Wall crawl → Idle
        T("swing_wall_crawl", w(free = 3f, web = 3f), { canSwingHere && has(Capability.CAN_WALL_CRAWL) }) {
            val d = inwardDir()
            val wall = if (d > 0) Surface.RIGHT_WALL else Surface.LEFT_WALL
            listOf<Action>(Hold(CharState.IDLE, 0.4f)) + swingActions(d, wall) + listOf(CrawlWall(s.rng.nextBoolean(), 90f), Hold(CharState.IDLE, 0.6f))
        },
        // Example sequence 2: Hanging → Web release → Fall → Superhero landing → Sitting
        T("hang_drop_sit", w(free = 3f, hang = 1f), { has(Capability.CAN_HANG) && s.hangingFromWeb }) {
            listOf(Hold(CharState.HANG_IDLE, 1.5f), ReleaseWeb(), Hold(CharState.SITTING, 3f))
        },
        // Example sequence 3: Wall crawl → Jump → Web shoot → Swing → Hang upside down
        T("crawl_jump_swing_hang", w(free = 2f, wall = 1f),
            { onWall && has(Capability.CAN_WALL_CRAWL, Capability.CAN_JUMP, Capability.CAN_SWING, Capability.CAN_HANG) && s.y - s.bounds.usable.top >= s.bounds.size * 1.5f }) {
            val fromLeft = s.surface == Surface.LEFT_WALL
            val tx = if (fromLeft) s.bounds.center.right else s.bounds.center.left
            val d = if (fromLeft) -1 else 1
            listOf<Action>(CrawlWall(s.rng.nextBoolean(), 70f), JumpTo(tx, s.y, edge = true)) + swingActions(d, null) + listOf(ShootAt(0, topPick), PullTo(ceilingTarget), LowerHang(3f))
        },
        // Example sequence 4: Idle → Wave → Jump → Ceiling crawl → Sleep
        T("wave_jump_ceiling_sleep", w(free = 2f), { onGround && has(Capability.CAN_JUMP, Capability.CAN_SWING, Capability.CAN_WALL_CRAWL, Capability.CAN_SLEEP) && s.sm.canEnter(CharState.WAVING) }) {
            listOf(Hold(CharState.WAVING, 1.2f), JumpTo(s.x, s.y, hover = s.surface == Surface.FLOATING), ShootAt(0, topPick), PullTo(ceilingTarget),
                CrawlCeiling(rdir(), 80f), Hold(CharState.SLEEPING, 10f))
        },
        T("floor_walk", w(free = 1f), { s.surface == Surface.FLOOR && has(Capability.CAN_WALK) }) { listOf(Shuffle(rdir(), 80f), Hold(CharState.IDLE, 1f)) },
        T("wall_climb", w(free = 2f, wall = 5f), { onWall && has(Capability.CAN_WALL_CRAWL) }) {
            listOf(CrawlWall(s.rng.nextBoolean(), 120f), Hold(CharState.IDLE, 1f))
        },
        T("wall_to_wall_jump", w(free = 1.5f, wall = 2f), { onWall && has(Capability.CAN_JUMP, Capability.CAN_WALL_CRAWL) }) {
            val tx = if (s.surface == Surface.LEFT_WALL) s.bounds.center.right else s.bounds.center.left
            listOf(JumpTo(tx, s.y, edge = true), Hold(CharState.IDLE, 1f))
        },
        T("pull_to_wall", w(free = 1.5f, wall = 3f), { onGround && has(Capability.CAN_SWING, Capability.CAN_WALL_CRAWL) }) {
            listOf(ShootAt(0, wallPick), PullTo(wallTarget))
        },
        T("ceiling_crawl", w(free = 2f, hang = 3f), { onCeiling && has(Capability.CAN_WALL_CRAWL) }) { listOf(CrawlCeiling(rdir(), 120f), Hold(CharState.IDLE, 1f)) },
        T("hang_from_ceiling", w(free = 1.5f, hang = 4f), { onCeiling && has(Capability.CAN_HANG) }) { listOf(LowerHang(6f)) },
        T("reel_up_crawl", w(free = 1.5f, hang = 2f), { s.hangingFromWeb && has(Capability.CAN_WALL_CRAWL) }) { listOf(ReelUp(), CrawlCeiling(rdir(), 100f)) },
        T("go_to_ceiling", w(free = 1.5f, hang = 3f), { (onGround || onWall) && has(Capability.CAN_SWING, Capability.CAN_WALL_CRAWL) }) {
            listOf(ShootAt(0, topPick), PullTo(ceilingTarget))
        },
        T("swing_across", w(free = 2f, web = 4f), { canSwingHere }) {
            val d = inwardDir(); listOf<Action>(Hold(CharState.IDLE, 0.3f)) + swingActions(d, null) + Hold(CharState.IDLE, 1f)
        },
        T("sit_down", w(free = 1f, wall = 0.5f), { (s.surface == Surface.FLOOR || onWall) && s.sm.canEnter(CharState.SITTING) }) { listOf(Hold(CharState.SITTING, 6f)) },
        T("drop_to_floor", w(free = 2f, web = 1f, wall = 0.5f), { (s.surface == Surface.FLOATING || onCeiling) && has(Capability.CAN_JUMP) }) {
            listOf(JumpTo(s.x, s.bounds.center.bottom))
        },
        T("float_hop", w(float = 1f), { has(Capability.CAN_JUMP) && s.surface == Surface.FLOATING }) { listOf(JumpTo(s.x, s.y, hover = true)) },
        fidget("stretch", CharState.STRETCHING, 2.5f), fidget("think", CharState.THINKING, 3f),
        fidget("wave", CharState.WAVING, 1.5f), fidget("sit_idle", CharState.SITTING, 4f, float = 2f),
        fidget("smile", CharState.HAPPY, 2f), fidget("cute", CharState.CUTE, 2.4f), fidget("wink", CharState.WINK, 1.6f),
        fidget("laugh", CharState.LAUGHING, 2.4f), fidget("surprised", CharState.SURPRISED, 1.8f), fidget("sad", CharState.SAD, 2.6f, float = 1f),
        fidget("angry", CharState.ANGRY, 2f, float = 1f), fidget("scared", CharState.SCARED, 1.8f, float = 1f),
    )

    private fun shootPower() = when (s.persona) { "hawkeye" -> "arrow"; "captainmarvel", "vision" -> "beam"; "wasp" -> "sting"; else -> "repulsor" }
    private fun throwPower() = if (s.persona == "thor") "hammer" else "shield"
    private fun rx(): Float { val c = s.bounds.center; return c.left + s.rng.nextFloat() * c.width }

    /** Fly up, cross the screen, then dive: a powered dive always ends in a superhero landing (with a dust ring). */
    private fun flyLand(): List<Action> {
        val c = s.bounds.center; val top = c.top + c.height * (0.12f + 0.2f * s.rng.nextFloat())
        val a = ArrayList<Action>()
        if (s.persona == "thor") a.add(Zap())
        a.add(FlyTo(s.x.coerceIn(c.left, c.right), top, 1.1f)); a.add(FlyTo(rx(), top + c.height * 0.1f)); a.add(Hold(CharState.FLY, 0.35f))
        a.add(DiveLand()); a.add(Hold(CharState.IDLE, 0.4f)); return a
    }

    /**
     * The move that makes each Marvel hero recognisable. Starts from anywhere (a hero in mid-air dives down first).
     * Null for characters without one.
     */
    fun signature(): List<Action>? {
        if (s.persona !in CharacterCatalog.marvelIds) return null
        val c = s.bounds.center; val left = s.x < (c.left + c.right) / 2f
        val far = if (left) c.right else c.left; val near = if (left) c.left else c.right
        fun y(k: Float) = c.top + c.height * k
        val a = ArrayList<Action>()
        if (s.surface != Surface.FLOOR) a.add(DiveLand())
        when (s.persona) {
            // Mjolnir up, lightning strikes, electric waves roll out; then the hammer pulls him along the top and down the side.
            "thor" -> a.addAll(storm() + listOf(FlyTo(s.x, y(0.04f), 1.5f), FlyTo(far, y(0.04f), 1.4f), FlyTo(far, y(0.65f), 1.3f), FlyTo(near, y(0.12f), 1.5f), Do(::wave), DiveLand(), Hold(CharState.POWER, 0.6f)))
            // Suit flight: up, across the top with a repulsor shot, down the side, low along the bottom, up again and land.
            "ironman" -> a.addAll(listOf(Hold(CharState.POWER, 0.5f), FlyTo(s.x, y(0.1f), 1.5f), FlyTo(far, y(0.1f), 1.4f), Fire("repulsor"), FlyTo(far, y(0.85f), 1.5f), FlyTo(near, y(0.85f), 1.5f), FlyTo((near + far) / 2f, y(0.35f), 1.3f), Hold(CharState.FLY, 0.4f), DiveLand(), Hold(CharState.POWER, 0.6f)))
            "captainamerica" -> a.addAll(listOf(ShieldRun(), Hold(CharState.POWER, 0.9f)))
            // Leaps at the screen and punches it, then drops and splits the ground.
            "hulk", "shehulk" -> a.addAll(listOf(Hold(CharState.ANGRY, 0.7f), JumpTo((c.left + c.right) / 2f, y(0.5f), hover = true), Smash(glass = true), DiveLand(), Smash(), Hold(CharState.ANGRY, 1f)))
            "captainmarvel", "vision" -> a.addAll(listOf(Hold(CharState.POWER, 0.4f), FlyTo(s.x, y(0.25f), 1.4f), Fire("beam"), FlyTo(far, y(0.1f), 1.7f), FlyTo(near, y(0.4f), 1.7f), DiveLand(), Hold(CharState.POWER, 0.5f)))
            "doctorstrange" -> a.addAll(listOf(Teleport(far, y(0.15f)), FlyTo((near + far) / 2f, y(0.3f)), Hold(CharState.CAST, 1f), Teleport(near, y(1f)), Hold(CharState.IDLE, 0.4f)))
            "hawkeye" -> a.addAll(listOf(Fire("arrow"), Fire("arrow"), Hold(CharState.POWER, 0.6f)))
            "wasp" -> a.addAll(listOf(SetScale(0.35f), FlyTo(far, y(0.4f), 1.4f), FlyTo(near, y(0.2f), 1.4f), SetScale(1f), Fire("sting"), DiveLand()))
            "antman" -> a.addAll(listOf(SetScale(0.3f), WalkTo(far, 2.2f), SetScale(1f), Combo(1.4f)))
            // Vibranium suit: soaks up the blows, then lets them out in a purple pulse.
            "blackpanther" -> a.addAll(listOf(Combo(1.4f), Do { it.spawn("thunder", it.x, it.y + 0.1f * it.bounds.size, 0f, 0f, 0.9f, 1, "purple") }, Hold(CharState.POWER, 0.8f)))
            else -> a.addAll(powers().filter { it.first != "signature" }.flatMap { it.second }) // Black Widow: combo + flip
        }
        return a
    }

    private fun wave(sim: CharacterSimulation) = sim.spawn("thunder", sim.x, sim.y, 0f, 0f, 0.8f, 1, "blue")

    /** Thor raises Mjolnir: lightning hits it and electric waves spread across the screen. */
    private fun storm(): List<Action> = listOf(Hold(CharState.POWER, 0.4f), Zap(), Do(::wave), Hold(CharState.POWER, 0.35f), Do(::wave), Hold(CharState.POWER, 0.35f), Zap(), Do(::wave), Hold(CharState.POWER, 0.5f))

    /** Mostly the signature, otherwise one of the other powers. */
    private fun pickPower(): List<Action>? {
        val sig = signature()
        if (sig != null && s.rng.nextFloat() < 0.6f) return sig
        val l = powers(); return if (l.isEmpty()) sig else l[s.rng.nextInt(l.size)].second
    }

    /** Every power this character has, as ready-to-run action lists (empty for characters without powers). */
    fun powers(): List<Pair<String, List<Action>>> {
        val out = ArrayList<Pair<String, List<Action>>>(); val c = s.bounds.center
        val far = if (s.x < (c.left + c.right) / 2f) c.right - c.width * 0.08f else c.left + c.width * 0.08f
        val inward = if (s.x < (c.left + c.right) / 2f) 1f else -1f
        if (has(Capability.CAN_FLY)) out.add("fly_land" to flyLand())
        if (has(Capability.CAN_SHOOT)) out.add("shoot" to listOf(Fire(shootPower()), Hold(CharState.IDLE, 0.3f)))
        if (has(Capability.CAN_THROW)) out.add("throw" to listOf(if (s.persona == "captainamerica") ShieldRun() else Fire(throwPower()), Hold(CharState.POWER, 0.6f)))
        if (s.persona == "thor") out.add("storm" to storm())
        if (has(Capability.CAN_FIGHT)) out.add("fight" to (listOf<Action>(Combo(2.0f)) + (if (has(Capability.CAN_JUMP)) listOf(Flip(inward * c.width * 0.25f)) else emptyList()) + Hold(CharState.IDLE, 0.4f)))
        if (has(Capability.CAN_SMASH) && has(Capability.CAN_JUMP)) out.add("smash" to listOf(JumpTo(far, c.bottom, hopMul = 2.4f), Smash(), Hold(CharState.ANGRY, 1.0f)))
        if (has(Capability.CAN_CAST)) out.add("portal" to listOf(Teleport(rx(), c.top + c.height * (0.2f + 0.6f * s.rng.nextFloat())), Hold(CharState.IDLE, 0.6f)))
        if (has(Capability.CAN_SHRINK)) out.add("shrink" to listOf(SetScale(0.35f), WalkTo(far, 1.0f), SetScale(1f), Hold(CharState.HAPPY, 0.8f)))
        return out
    }

    private val pleasant = listOf(CharState.HAPPY, CharState.CUTE, CharState.WINK, CharState.LAUGHING, CharState.SURPRISED)

    /** One walk across the bottom of the screen to the far end, then "Hi!" (with a wave), and sometimes a random pleasant expression. */
    fun patrolSequence(): Sequence = Sequence("patrol", listOf(Then { sim ->
        val b = sim.bounds.center
        val toRight = sim.x < (b.left + b.right) / 2f
        val target = if (toRight) b.right - b.width * 0.04f else b.left + b.width * 0.04f
        val acts = ArrayList<Action>()
        if (sim.hangingFromWeb) acts.add(ReleaseWeb())
        else if (sim.surface != Surface.FLOOR && Capability.CAN_JUMP in sim.caps) acts.add(JumpTo(sim.x, b.bottom))
        acts.add(WalkTo(target)); acts.add(Say(SpeechKind.HELLO)); acts.add(Hold(CharState.WAVING, 1.4f))
        if (sim.persona == "hulk") acts.add(Hold(CharState.ANGRY, 1f)) // never in a sweet mood
        else if (sim.rng.nextFloat() < 0.4f) acts.add(Hold(pleasant[sim.rng.nextInt(pleasant.size)], 1.8f))
        // heroes show off a power at the end of a walk: nearly always while roaming, now and then in "walk & say hi".
        // Built when reached, because its flight path depends on where the walk ended.
        if (powers().isNotEmpty() && sim.rng.nextFloat() < (if (sim.settings.mode == DisplayMode.FREE_ROAMING) 0.85f else 0.3f)) acts.add(Then { pickPower() ?: emptyList() })
        acts
    }))

    /** Weighted random pick among sequences that suit the current mode, surface and capabilities. */
    fun pick(): Sequence? {
        val mode = s.settings.mode
        val c = templates().mapNotNull { t ->
            val wt = t.weights[mode] ?: 0f
            if (wt > 0f && t.ok()) t to wt else null
        }
        if (c.isEmpty()) return null
        var r = s.rng.nextFloat() * c.sumOf { it.second.toDouble() }.toFloat()
        for ((t, wt) in c) { r -= wt; if (r <= 0f) return Sequence(t.name, t.build()) }
        return c.last().first.let { Sequence(it.name, it.build()) }
    }

    /** On-demand demos for the customisation screen's preview buttons. */
    fun demo(name: String): Sequence? {
        val d = inwardDir()
        fun hold(st: CharState, sec: Float) = if (s.sm.canEnter(st) || s.sm.canEnter(CharState.IDLE)) Sequence("demo_$name", listOf(Hold(st, sec))) else null
        return when (name) {
            "swing" -> if (has(Capability.CAN_SWING) && (onGround || onWall)) Sequence("demo_swing", swingActions(d, null) + Hold(CharState.IDLE, 0.5f)) else null
            "hang" -> when {
                !has(Capability.CAN_HANG, Capability.CAN_SWING, Capability.CAN_WALL_CRAWL) -> null
                s.hangingFromWeb -> Sequence("demo_hang", listOf(Hold(CharState.HANG_IDLE, 4f), ReelUp()))
                onCeiling -> Sequence("demo_hang", listOf(LowerHang(4f), ReelUp()))
                else -> Sequence("demo_hang", listOf(ShootAt(0, topPick), PullTo(ceilingTarget), LowerHang(4f), ReelUp()))
            }
            "crawl" -> when {
                !has(Capability.CAN_WALL_CRAWL) -> null
                onWall -> Sequence("demo_crawl", listOf(CrawlWall(true, 140f), CrawlWall(false, 140f)))
                has(Capability.CAN_SWING) && onGround -> Sequence("demo_crawl", listOf(ShootAt(0, wallPick), PullTo(wallTarget), CrawlWall(true, 140f), CrawlWall(false, 140f)))
                else -> null
            }
            "jump" -> if (has(Capability.CAN_JUMP) && (onGround || onWall)) {
                val tx = if (onWall) (if (s.surface == Surface.LEFT_WALL) s.bounds.center.right else s.bounds.center.left)
                         else s.bounds.clampX(s.x + d * s.bounds.usable.width * 0.35f)
                Sequence("demo_jump", listOf(JumpTo(tx, s.y, hover = s.surface == Surface.FLOATING, edge = onWall)))
            } else null
            "power" -> signature()?.let { Sequence("demo_power", it) }
            "storm" -> if (s.persona == "thor") Sequence("demo_storm", storm()) else null
            "fly" -> if (has(Capability.CAN_FLY) && onGround) Sequence("demo_fly", flyLand()) else null
            "land" -> if (has(Capability.CAN_FLY)) { val c = s.bounds.center; Sequence("demo_land", listOf(FlyTo(s.x, c.top + c.height * 0.12f, 1.4f), Hold(CharState.FLY, 0.5f), DiveLand(), Hold(CharState.IDLE, 0.4f))) } else if (s.persona in CharacterCatalog.marvelIds) { val c = s.bounds.center; Sequence("demo_land", listOf(JumpTo(s.x, c.top + c.height * 0.25f, hopMul = 3f), DiveLand(), Hold(CharState.IDLE, 0.4f))) } else null
            "shoot" -> if (has(Capability.CAN_SHOOT)) Sequence("demo_shoot", listOf(Fire(shootPower()), Hold(CharState.IDLE, 0.3f))) else null
            "throw" -> powers().firstOrNull { it.first == "throw" }?.let { Sequence("demo_throw", it.second) }
            "fight" -> powers().firstOrNull { it.first == "fight" }?.let { Sequence("demo_fight", it.second) }
            "smash" -> powers().firstOrNull { it.first == "smash" }?.let { Sequence("demo_smash", it.second) }
            "cast" -> powers().firstOrNull { it.first == "portal" }?.let { Sequence("demo_cast", it.second) }
            "shrink" -> powers().firstOrNull { it.first == "shrink" }?.let { Sequence("demo_shrink", it.second) }
            "flip" -> if (has(Capability.CAN_JUMP) && has(Capability.CAN_FIGHT)) { val c = s.bounds.center; Sequence("demo_flip", listOf(Flip(if (s.x < (c.left + c.right) / 2f) c.width * 0.25f else -c.width * 0.25f), Hold(CharState.IDLE, 0.3f))) } else null
            "walk" -> if (has(Capability.CAN_WALK)) patrolSequence() else null
            "hi" -> Sequence("demo_hi", listOf(Say(SpeechKind.HELLO), Hold(CharState.WAVING, 1.6f)))
            "smile" -> hold(CharState.HAPPY, 2.5f); "cute" -> hold(CharState.CUTE, 3f); "wink" -> hold(CharState.WINK, 2f)
            "laugh" -> hold(CharState.LAUGHING, 3f); "surprised" -> hold(CharState.SURPRISED, 2.5f); "sad" -> hold(CharState.SAD, 3f)
            "angry" -> hold(CharState.ANGRY, 2.5f); "scared" -> hold(CharState.SCARED, 2.5f); "dizzy" -> hold(CharState.DIZZY, 3f)
            "wave" -> hold(CharState.WAVING, 2f); "sit" -> hold(CharState.SITTING, 4f); "sleep" -> hold(CharState.SLEEPING, 4f)
            "drink" -> hold(CharState.DRINKING_WATER, 3f); "stretch" -> hold(CharState.STRETCHING, 3f); "tired" -> hold(CharState.TIRED, 3f)
            "think" -> hold(CharState.THINKING, 3f); "celebrate" -> hold(CharState.CELEBRATING, 3f); "happy" -> hold(CharState.HAPPY, 3f)
            else -> null
        }
    }

    /** What to do right now to reach the resting stance of the current display mode, or null if already there. */
    /** Free roaming: characters that cannot swing walk and say hi like patrol (with powers now and then); web-slingers alternate walking with swings. */
    private fun roamHome(): Sequence? = when {
        !has(Capability.CAN_WALK) -> null
        !has(Capability.CAN_SWING) -> patrolSequence()
        s.surface == Surface.FLOOR && s.rng.nextFloat() < 0.5f -> patrolSequence()
        else -> null
    }

    fun homeSequence(): Sequence? = when (s.settings.mode) {
        DisplayMode.FREE_ROAMING -> roamHome()
        DisplayMode.HANGING -> when {
            !has(Capability.CAN_HANG) || s.hangingFromWeb -> null
            onCeiling -> Sequence("home_hang", listOf(LowerHang(1f)))
            has(Capability.CAN_SWING, Capability.CAN_WALL_CRAWL) -> Sequence("home_hang", listOf(ShootAt(0, topPick), PullTo(ceilingTarget), LowerHang(1f)))
            else -> null
        }
        DisplayMode.WALL_CRAWLER -> when {
            onWall || !has(Capability.CAN_WALL_CRAWL) -> null
            has(Capability.CAN_SWING) && (onGround) -> Sequence("home_wall", listOf(ShootAt(0, wallPick), PullTo(wallTarget)))
            else -> null
        }
        DisplayMode.PATROL -> if (has(Capability.CAN_WALK)) patrolSequence() else null
        DisplayMode.SLEEP -> if (has(Capability.CAN_SLEEP)) Sequence("home_sleep", listOf(Hold(CharState.SLEEPING, 1f))) else null
        else -> null
    }

    /** Reminder choreography. Every branch degrades gracefully for characters without the capability. */
    fun reminderSequence(kind: ReminderKind): Sequence {
        val bubble = { s.bubbleVisible }
        val d = inwardDir()
        return when (kind) {
            ReminderKind.SCREEN_TIME ->
                if (canSwingHere && has(Capability.CAN_WALL_CRAWL, Capability.CAN_HANG))
                    Sequence("rem_screen_time", swingActions(d, null) + listOf(ShootAt(0, topPick), PullTo(ceilingTarget), LowerHang(0f),
                        Notify(kind), HoldWhile(CharState.HANG_IDLE, 2f, 90f, bubble)),
                        fallback = listOf(Hold(CharState.TIRED, 1f), Notify(kind), HoldWhile(CharState.TIRED, 2f, 90f, bubble)))
                else Sequence("rem_screen_time", listOf(Hold(CharState.TIRED, 1.2f), Notify(kind), HoldWhile(CharState.TIRED, 2f, 90f, bubble)))
            ReminderKind.WATER -> {
                val move: List<Action> = if (has(Capability.CAN_JUMP) && s.surface != Surface.FLOOR && !s.hangingFromWeb) listOf(JumpTo(s.x, s.bounds.center.bottom)) else emptyList()
                Sequence("rem_water", move + listOf(Hold(CharState.DRINKING_WATER, 2.5f), Notify(kind), HoldWhile(CharState.SITTING, 2f, 90f, bubble)))
            }
            ReminderKind.CUSTOM ->
                if (canSwingHere) Sequence("rem_custom", swingActions(d, null) + listOf(Notify(kind), HoldWhile(CharState.WAVING, 2f, 90f, bubble)),
                    fallback = listOf(Hold(CharState.WAVING, 1f), Notify(kind), HoldWhile(CharState.WAVING, 2f, 90f, bubble)))
                else Sequence("rem_custom", listOf(Hold(CharState.WAVING, 1f), Notify(kind), HoldWhile(CharState.WAVING, 2f, 90f, bubble)))
            ReminderKind.FOCUS_START ->
                Sequence("rem_focus_start", if (s.hangingFromWeb) listOf(Hold(CharState.HANG_IDLE, 1f)) else listOf(Hold(CharState.SITTING, 1f)))
            ReminderKind.FOCUS_END -> Sequence("rem_focus_end", listOf(Hold(CharState.CELEBRATING, 3f), Notify(kind), HoldWhile(CharState.HAPPY, 2f, 60f, bubble)))
            ReminderKind.SLEEP -> {
                val a = ArrayList<Action>()
                if (has(Capability.CAN_SWING, Capability.CAN_WALL_CRAWL) && s.surface == Surface.FLOOR) { a.add(ShootAt(0, wallPick)); a.add(PullTo(wallTarget)) }
                a.add(Notify(kind)); a.add(Hold(CharState.SLEEPING, 1f))
                Sequence("rem_sleep", a)
            }
            ReminderKind.COMPLETED -> Sequence("rem_done", listOf(Hold(CharState.HAPPY, 2.5f), Notify(kind)))
        }
    }

}
