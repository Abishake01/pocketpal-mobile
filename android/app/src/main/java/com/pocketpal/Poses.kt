package com.pocketpal

import com.pocketpal.character.CharState
import kotlin.math.abs
import kotlin.math.sin

/** Shared limb/eye/mouth poses for every rendered character, keyed by animation state. */
internal class Pose(
    var armL: Float = 20f, var armR: Float = 20f, var legL: Float = 8f, var legR: Float = 8f,
    var bob: Float = 0f, var squash: Float = 1f, var tilt: Float = 0f, var eye: Float = 0f, var mouth: Float = 0f,
) {
    fun lerp(o: Pose, k: Float): Pose = Pose(
        armL + (o.armL - armL) * k, armR + (o.armR - armR) * k, legL + (o.legL - legL) * k, legR + (o.legR - legR) * k,
        bob + (o.bob - bob) * k, squash + (o.squash - squash) * k, tilt + (o.tilt - tilt) * k,
        if (k < 0.5f) eye else o.eye, if (k < 0.5f) mouth else o.mouth,
    )
}


internal fun poseFor(st: CharState, t: Float): Pose {
    val breathe = sin(t * 2.2f) * 0.012f
    val alt = sin(t * 9f)
    return when (st) {
        CharState.IDLE, CharState.SITTING -> Pose(bob = breathe).also { if (st == CharState.SITTING) { it.legL = 80f; it.legR = 72f; it.bob = 0.05f } }
        CharState.WEB_SHOOT -> Pose(armR = 150f, armL = 28f, eye = 4f, tilt = -6f)
        CharState.WEB_SWING_LEFT, CharState.WEB_SWING_RIGHT -> Pose(armR = 150f, armL = 55f, legL = 28f, legR = 34f, eye = 4f)
        CharState.WEB_PULL -> Pose(armR = 150f, armL = 150f, legL = 14f, legR = 22f, eye = 4f)
        CharState.HANG_UPSIDE_DOWN, CharState.HANG_IDLE -> Pose(armL = 35f + sin(t * 2f) * 8f, armR = 35f - sin(t * 2f) * 8f, legL = 6f, legR = 6f, eye = 4f)
        CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN, CharState.CEILING_CRAWL ->
            Pose(armL = 120f + alt * 30f, armR = 120f - alt * 30f, legL = 40f - alt * 25f, legR = 40f + alt * 25f, bob = abs(alt) * 0.012f)
        CharState.JUMP -> Pose(armL = 150f, armR = 150f, legL = 40f, legR = 48f, squash = 1.06f, eye = 4f)
        CharState.FALL -> Pose(armL = 95f, armR = 100f, legL = 28f, legR = 34f, eye = 4f, mouth = 1f)
        CharState.SUPERHERO_LANDING -> Pose(armL = 22f, armR = 125f, legL = 70f, legR = 20f, squash = 0.82f, bob = 0.10f, tilt = 10f)
        CharState.SLEEPING -> Pose(armL = 15f, armR = 15f, tilt = 16f, eye = 2f, bob = 0.05f + breathe)
        CharState.WAVING -> Pose(armR = 145f + sin(t * 12f) * 22f, eye = 1f, bob = breathe)
        CharState.HAPPY -> Pose(armL = 150f, armR = 150f, eye = 1f, bob = -abs(sin(t * 7f)) * 0.06f, mouth = 1f)
        CharState.CELEBRATING -> Pose(armL = 155f + alt * 10f, armR = 155f - alt * 10f, eye = 1f, bob = -abs(sin(t * 8f)) * 0.08f, mouth = 1f)
        CharState.DRINKING_WATER -> Pose(armR = 128f + sin(t * 3f) * 6f, tilt = -8f + sin(t * 3f) * 3f, eye = 2f)
        CharState.STRETCHING -> Pose(armL = 172f, armR = 172f, tilt = sin(t * 2f) * 6f, eye = 1f, legL = 12f, legR = 12f)
        CharState.TIRED -> Pose(armL = 6f, armR = 6f, tilt = 9f, eye = 3f, bob = 0.04f, mouth = 2f)
        CharState.THINKING -> Pose(armR = 112f, armL = 20f, tilt = -6f, eye = 0f, mouth = 2f)
    }
}

