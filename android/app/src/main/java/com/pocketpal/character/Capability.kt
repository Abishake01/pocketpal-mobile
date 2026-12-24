package com.pocketpal.character

/** What a character is able to do. The engine only ever asks "can it?", never "is it Spider-Man?". */
enum class Capability {
    CAN_WALK, CAN_JUMP, CAN_SWING, CAN_HANG, CAN_WALL_CRAWL, CAN_FLY, CAN_TELEPORT, CAN_SLEEP, CAN_SHOW_REMINDERS,
    // hero powers
    CAN_FIGHT, CAN_SHOOT, CAN_THROW, CAN_SMASH, CAN_CAST, CAN_SHRINK;

    companion object {
        /** Manifest spelling: both "CAN_FLY" and the short "FLY" are accepted. Null if unknown. */
        fun parse(name: String): Capability? = values().firstOrNull { it.name == name || it.name == "CAN_$name" }
    }
}

/** PATROL: strolls back and forth along the bottom of the screen, stopping at each end to say hi. */
enum class DisplayMode { FLOATING, HANGING, WALL_CRAWLER, WEB_SWING, FREE_ROAMING, SLEEP, PATROL }

enum class Frequency(val minSec: Float, val maxSec: Float) {
    CALM(60f, 120f), NORMAL(20f, 40f), ACTIVE(8f, 16f), MANUAL(0f, 0f)
}

data class MovementSettings(
    var mode: DisplayMode = DisplayMode.FREE_ROAMING,
    var frequency: Frequency = Frequency.NORMAL,
    /** Pixels per dp. All distances below are authored in dp and scaled by this. */
    var density: Float = 1f,
    var movementSpeed: Float = 1f,
    var swingSpeed: Float = 1f,
    /** Web length as a fraction of usable screen height (0.2..1). */
    var webLength: Float = 0.55f,
    var jumpForce: Float = 1f,
    var gravityDp: Float = 1800f,
    var hangingDepth: Float = 0.25f,
    var randomAnimations: Boolean = true,
    var reducedMotion: Boolean = false,
)
