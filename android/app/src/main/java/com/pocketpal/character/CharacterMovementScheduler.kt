package com.pocketpal.character

import kotlin.random.Random

/** Decides WHEN autonomous movement may start. It never moves anything itself. */
class CharacterMovementScheduler(private val rng: Random) {
    var frequency = Frequency.NORMAL
    /** >1 stretches delays (focus mode reduces autonomous movement). */
    var slowdown = 1f
    private var remaining = Float.MAX_VALUE
    val isDue: Boolean get() = frequency != Frequency.MANUAL && remaining <= 0f

    fun reset() {
        remaining = if (frequency == Frequency.MANUAL) Float.MAX_VALUE
        else (frequency.minSec + rng.nextFloat() * (frequency.maxSec - frequency.minSec)) * slowdown
    }

    /** Advance real time. Paused while a speech bubble is visible or the user is interacting. */
    fun tick(dtSec: Float, paused: Boolean) {
        if (paused || frequency == Frequency.MANUAL) return
        remaining -= dtSec
    }

    fun deferShort() { remaining = 10f }
}
