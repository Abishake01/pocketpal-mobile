package com.pocketpal.character

/**
 * Declared abilities per character. The overlay chooses its movement engine from this table (and later from each
 * character's manifest.json); nothing outside this file knows what "Spider-Man" can do.
 */
object CharacterCatalog {
    private val basic = setOf(Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS)
    private val hero = setOf(
        Capability.CAN_WALK, Capability.CAN_JUMP, Capability.CAN_SWING, Capability.CAN_HANG,
        Capability.CAN_WALL_CRAWL, Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS,
    )
    private val table: Map<String, Set<Capability>> = mapOf(
        "cat" to basic, "panda" to basic, "penguin" to basic, "dragon" to basic,
        "robot" to basic, "bunny" to basic, "dino" to basic, "astronaut" to basic,
        "spiderman" to hero,
    )
    private val movementCaps = setOf(Capability.CAN_JUMP, Capability.CAN_SWING, Capability.CAN_HANG, Capability.CAN_WALL_CRAWL, Capability.CAN_FLY, Capability.CAN_TELEPORT)

    fun capabilities(id: String): Set<Capability> = table[id] ?: basic
    /** Characters with no movement abilities keep the original floating-bubble behaviour unchanged. */
    fun usesMovementEngine(id: String): Boolean = capabilities(id).any { it in movementCaps }

    fun modeFromString(s: String): DisplayMode = when (s) {
        "hanging" -> DisplayMode.HANGING
        "wall_crawler", "walking" -> DisplayMode.WALL_CRAWLER
        "web_swing" -> DisplayMode.WEB_SWING
        "free_roaming" -> DisplayMode.FREE_ROAMING
        "sleep" -> DisplayMode.SLEEP
        else -> DisplayMode.FLOATING // "floating", legacy "bubble"
    }
    fun frequencyFromString(s: String): Frequency = when (s) {
        "calm" -> Frequency.CALM; "active" -> Frequency.ACTIVE; "manual" -> Frequency.MANUAL; else -> Frequency.NORMAL
    }
}
