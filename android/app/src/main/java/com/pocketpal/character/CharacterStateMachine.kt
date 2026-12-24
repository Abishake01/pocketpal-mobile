package com.pocketpal.character

enum class CharState(val requires: Capability? = null) {
    IDLE, WEB_SWING_LEFT(Capability.CAN_SWING), WEB_SWING_RIGHT(Capability.CAN_SWING), WEB_SHOOT(Capability.CAN_SWING),
    HANG_UPSIDE_DOWN(Capability.CAN_HANG), HANG_IDLE(Capability.CAN_HANG),
    WALL_CRAWL_UP(Capability.CAN_WALL_CRAWL), WALL_CRAWL_DOWN(Capability.CAN_WALL_CRAWL), CEILING_CRAWL(Capability.CAN_WALL_CRAWL),
    JUMP(Capability.CAN_JUMP), FALL, SUPERHERO_LANDING, SITTING, SLEEPING(Capability.CAN_SLEEP),
    WAVING, HAPPY, DRINKING_WATER, STRETCHING, TIRED, THINKING, CELEBRATING, WEB_PULL(Capability.CAN_SWING),
    // walking + expressions (expressions are "hub" poses: reachable from any calm state, no capability needed)
    WALK(Capability.CAN_WALK), SAD, ANGRY, CUTE, SURPRISED, LAUGHING, WINK, DIZZY, SCARED,
    // hero power poses
    FLY(Capability.CAN_FLY), SHOOT(Capability.CAN_SHOOT), THROW(Capability.CAN_THROW), FIGHT(Capability.CAN_FIGHT),
    SMASH(Capability.CAN_SMASH), CAST(Capability.CAN_CAST), SHRINK(Capability.CAN_SHRINK),
    /** Signature stance (hammer raised, shield up...) and a sprint. */
    POWER, RUN(Capability.CAN_WALK)
}

/**
 * Legal-transition table. Every state change in the simulation goes through [tryEnter], so
 * an animation can never be asked to jump to a pose that has no visual path from the current one.
 * Capability requirements are checked too. [blend] eases 0→1 over [BLEND_SEC] after each change so the
 * renderer can cross-fade poses instead of popping.
 */
class CharacterStateMachine(private val caps: Set<Capability>) {
    companion object {
        const val BLEND_SEC = 0.18f
        private val HUBS = setOf(
            CharState.IDLE, CharState.SITTING, CharState.WAVING, CharState.HAPPY, CharState.THINKING, CharState.TIRED,
            CharState.STRETCHING, CharState.DRINKING_WATER, CharState.CELEBRATING, CharState.SLEEPING,
            CharState.SAD, CharState.ANGRY, CharState.CUTE, CharState.SURPRISED, CharState.LAUGHING, CharState.WINK, CharState.DIZZY, CharState.SCARED,
            CharState.SHOOT, CharState.THROW, CharState.FIGHT, CharState.SMASH, CharState.CAST, CharState.SHRINK, CharState.POWER,
        )
        private val STARTS = setOf(
            CharState.WEB_SHOOT, CharState.JUMP, CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN, CharState.CEILING_CRAWL,
            CharState.HANG_UPSIDE_DOWN, CharState.HANG_IDLE, CharState.FALL, CharState.WEB_PULL, CharState.WALK, CharState.RUN, CharState.FLY,
        )
        private val S = CharState.values()
        val table: Map<CharState, Set<CharState>> = buildMap {
            for (h in HUBS) put(h, HUBS + STARTS)
            fun m(from: CharState, vararg to: CharState) = put(from, to.toSet())
            m(CharState.WEB_SHOOT, CharState.WEB_SWING_LEFT, CharState.WEB_SWING_RIGHT, CharState.WEB_PULL, CharState.HANG_UPSIDE_DOWN, CharState.IDLE, CharState.FALL)
            val swing = arrayOf(CharState.WEB_SWING_LEFT, CharState.WEB_SWING_RIGHT, CharState.WEB_SHOOT, CharState.FALL, CharState.JUMP,
                CharState.SUPERHERO_LANDING, CharState.IDLE, CharState.HANG_UPSIDE_DOWN, CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN, CharState.CEILING_CRAWL)
            m(CharState.WEB_SWING_LEFT, *swing); m(CharState.WEB_SWING_RIGHT, *swing)
            m(CharState.WEB_PULL, CharState.IDLE, CharState.HANG_IDLE, CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN, CharState.SUPERHERO_LANDING, CharState.SITTING, CharState.FALL)
            val hang = arrayOf(CharState.HANG_UPSIDE_DOWN, CharState.HANG_IDLE, CharState.WEB_SHOOT, CharState.FALL, CharState.CEILING_CRAWL,
                CharState.IDLE, CharState.SLEEPING, CharState.TIRED, CharState.THINKING)
            m(CharState.HANG_UPSIDE_DOWN, *hang); m(CharState.HANG_IDLE, *hang)
            val wall = arrayOf(CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN, CharState.IDLE, CharState.SITTING, CharState.JUMP,
                CharState.WEB_SHOOT, CharState.CEILING_CRAWL, CharState.SLEEPING, CharState.FALL, CharState.HANG_UPSIDE_DOWN)
            m(CharState.WALL_CRAWL_UP, *wall); m(CharState.WALL_CRAWL_DOWN, *wall)
            m(CharState.CEILING_CRAWL, CharState.CEILING_CRAWL, CharState.HANG_UPSIDE_DOWN, CharState.HANG_IDLE, CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN,
                CharState.WEB_SHOOT, CharState.SLEEPING, CharState.IDLE, CharState.FALL, CharState.SITTING)
            m(CharState.JUMP, CharState.FALL, CharState.WEB_SHOOT, CharState.SUPERHERO_LANDING, CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN,
                CharState.IDLE, CharState.HANG_UPSIDE_DOWN, CharState.CEILING_CRAWL)
            m(CharState.FALL, CharState.SUPERHERO_LANDING, CharState.IDLE, CharState.WEB_SHOOT, CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN,
                CharState.CEILING_CRAWL, CharState.JUMP, CharState.HANG_UPSIDE_DOWN)
            m(CharState.SUPERHERO_LANDING, *(HUBS + STARTS).toTypedArray())
            m(CharState.WALK, *(HUBS + STARTS).toTypedArray())
            m(CharState.RUN, *(HUBS + STARTS).toTypedArray())
            // flying heroes come down in a superhero landing
            m(CharState.FLY, *(HUBS + STARTS + CharState.SUPERHERO_LANDING).toTypedArray())
        }
    }

    var current = CharState.IDLE; private set
    var previous = CharState.IDLE; private set
    /** 0 = still showing [previous] pose, 1 = fully in [current]. */
    var blend = 1f; private set
    var refused = 0; private set
    val log = ArrayList<String>()

    fun canEnter(to: CharState): Boolean {
        if (to == current) return true
        val need = to.requires
        if (need != null && need !in caps) return false
        return table[current]?.contains(to) == true
    }

    fun tryEnter(to: CharState): Boolean {
        if (to == current) return true
        if (!canEnter(to)) { refused++; log.add("refused ${current}->$to"); return false }
        previous = current; current = to; blend = 0f
        return true
    }

    /**
     * Forced interruption (user grabs the character, screen change). Only allowed to calm/safe states, and
     * the blend still plays so there is no visual pop.
     */
    fun interrupt(to: CharState) {
        require(to == CharState.IDLE || to == CharState.FALL || to == CharState.SITTING)
        if (to == current) return
        previous = current; current = to; blend = 0f
    }

    fun update(dt: Float) { if (blend < 1f) blend = (blend + dt / BLEND_SEC).coerceAtMost(1f) }
}
