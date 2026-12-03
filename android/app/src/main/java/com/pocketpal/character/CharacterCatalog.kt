package com.pocketpal.character


/**
 * Declared abilities per character. The overlay chooses its movement engine from this table (and later from each
 * character's manifest.json); nothing outside this file knows what "Spider-Man" can do.
 */
object CharacterCatalog {
    /** The eight built-in animals: they walk, hop and sleep (no web-swinging or wall-crawling). */
    private val basic = setOf(Capability.CAN_WALK, Capability.CAN_JUMP, Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS)
    private val hero = setOf(
        Capability.CAN_WALK, Capability.CAN_JUMP, Capability.CAN_SWING, Capability.CAN_HANG,
        Capability.CAN_WALL_CRAWL, Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS,
    )
    private val table: Map<String, Set<Capability>> = mapOf(
        "cat" to basic, "panda" to basic, "penguin" to basic, "dragon" to basic,
        "robot" to basic, "bunny" to basic, "dino" to basic, "astronaut" to basic,
        "spiderman" to hero,
    ) + marvelTable()
    /** Marvel heroes (personal-use art; trademarks belong to their owners): ability sets that drive each hero's signature moves. */
    private fun marvelTable(): Map<String, Set<Capability>> {
        // local on purpose: this runs while the object is still initialising (before any later property exists)
        val base = setOf(Capability.CAN_WALK, Capability.CAN_JUMP, Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS)
        return mapOf(
        "ironman" to base + setOf(Capability.CAN_FLY, Capability.CAN_SHOOT),
        "captainamerica" to base + setOf(Capability.CAN_THROW, Capability.CAN_FIGHT),
        "thor" to base + setOf(Capability.CAN_FLY, Capability.CAN_THROW),
        "hulk" to base + setOf(Capability.CAN_SMASH),
        "shehulk" to base + setOf(Capability.CAN_SMASH, Capability.CAN_FIGHT),
        "blackwidow" to base + setOf(Capability.CAN_FIGHT),
        "hawkeye" to base + setOf(Capability.CAN_SHOOT),
        "captainmarvel" to base + setOf(Capability.CAN_FLY, Capability.CAN_SHOOT),
        "blackpanther" to base + setOf(Capability.CAN_FIGHT),
        "doctorstrange" to base + setOf(Capability.CAN_CAST, Capability.CAN_FLY),
        "antman" to base + setOf(Capability.CAN_SHRINK, Capability.CAN_FIGHT),
        "wasp" to base + setOf(Capability.CAN_SHRINK, Capability.CAN_FLY, Capability.CAN_SHOOT),
        "vision" to base + setOf(Capability.CAN_FLY, Capability.CAN_SHOOT),
        )
    }
    val marvelIds: List<String> = listOf("ironman", "captainamerica", "thor", "hulk", "shehulk", "blackwidow", "hawkeye", "captainmarvel", "blackpanther", "doctorstrange", "antman", "wasp", "vision")
    private val movementCaps = setOf(Capability.CAN_JUMP, Capability.CAN_SWING, Capability.CAN_HANG, Capability.CAN_WALL_CRAWL, Capability.CAN_FLY, Capability.CAN_TELEPORT, Capability.CAN_FIGHT, Capability.CAN_SHOOT, Capability.CAN_THROW, Capability.CAN_SMASH, Capability.CAN_CAST, Capability.CAN_SHRINK)

    // Copy-on-write so reads never need a lock (and this file stays portable to Kotlin/JS).
    private var custom: Map<String, Set<Capability>> = emptyMap()

    /** Registers a developer-supplied character (from its manifest). Custom characters always use the movement engine. */
    fun registerCustom(id: String, caps: Set<Capability>) { custom = custom + (id to caps) }
    fun isCustom(id: String) = id in custom
    fun customIds(): List<String> = custom.keys.sorted()

    fun capabilities(id: String): Set<Capability> = custom[id] ?: table[id] ?: basic
    /** Custom characters and every built-in that can move use the movement engine (the old floating bubble is now only a fallback). */
    fun usesMovementEngine(id: String): Boolean = isCustom(id) || capabilities(id).any { it in movementCaps }

    fun modeFromString(s: String): DisplayMode = when (s) {
        "hanging" -> DisplayMode.HANGING
        "wall_crawler", "walking" -> DisplayMode.WALL_CRAWLER
        "web_swing" -> DisplayMode.WEB_SWING
        "free_roaming" -> DisplayMode.FREE_ROAMING
        "sleep" -> DisplayMode.SLEEP
        "patrol", "walker" -> DisplayMode.PATROL
        else -> DisplayMode.FLOATING // "floating", legacy "bubble"
    }
    fun frequencyFromString(s: String): Frequency = when (s) {
        "calm" -> Frequency.CALM; "active" -> Frequency.ACTIVE; "manual" -> Frequency.MANUAL; else -> Frequency.NORMAL
    }
}
