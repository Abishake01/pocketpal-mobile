package com.pocketpal

import com.pocketpal.character.CharState
import kotlin.math.abs
import kotlin.math.sin

/** Shared limb/eye/mouth poses for every rendered character, keyed by animation state. */
internal class Pose(
    var armL: Float = 20f, var armR: Float = 20f, var legL: Float = 8f, var legR: Float = 8f,
    var bob: Float = 0f, var squash: Float = 1f, var tilt: Float = 0f, var eye: Float = 0f, var mouth: Float = 0f, var brow: Float = 0f,
) {
    fun lerp(o: Pose, k: Float): Pose = Pose(
        armL + (o.armL - armL) * k, armR + (o.armR - armR) * k, legL + (o.legL - legL) * k, legR + (o.legR - legR) * k,
        bob + (o.bob - bob) * k, squash + (o.squash - squash) * k, tilt + (o.tilt - tilt) * k,
        if (k < 0.5f) eye else o.eye, if (k < 0.5f) mouth else o.mouth, if (k < 0.5f) brow else o.brow,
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
        CharState.SUPERHERO_LANDING -> Pose(armL = 24f, armR = 140f, legL = 70f, legR = 20f, squash = 1f, bob = 0.06f, tilt = 0f, eye = 5f, brow = 1f)
        CharState.SLEEPING -> Pose(armL = 15f, armR = 15f, tilt = 16f, eye = 2f, bob = 0.05f + breathe)
        CharState.WAVING -> Pose(armR = 145f + sin(t * 12f) * 22f, eye = 1f, bob = breathe)
        CharState.HAPPY -> Pose(armL = 150f, armR = 150f, eye = 1f, bob = -abs(sin(t * 7f)) * 0.06f, mouth = 1f)
        CharState.CELEBRATING -> Pose(armL = 155f + alt * 10f, armR = 155f - alt * 10f, eye = 1f, bob = -abs(sin(t * 8f)) * 0.08f, mouth = 1f)
        CharState.DRINKING_WATER -> Pose(armR = 128f + sin(t * 3f) * 6f, tilt = -8f + sin(t * 3f) * 3f, eye = 2f)
        CharState.STRETCHING -> Pose(armL = 172f, armR = 172f, tilt = sin(t * 2f) * 6f, eye = 1f, legL = 12f, legR = 12f)
        CharState.TIRED -> Pose(armL = 6f, armR = 6f, tilt = 9f, eye = 3f, bob = 0.04f, mouth = 2f)
        CharState.THINKING -> Pose(armR = 112f, armL = 20f, tilt = -6f, eye = 0f, mouth = 2f)
        CharState.FLY -> Pose(armL = 158f, armR = 158f, legL = 12f, legR = 20f, tilt = -7f, bob = sin(t * 3f) * 0.035f - 0.02f, eye = 4f, mouth = 1f)
        CharState.SHOOT -> Pose(armR = 98f, armL = 42f, legL = 14f, legR = 18f, tilt = -3f, mouth = 2f, brow = 1f)
        CharState.THROW -> Pose(armR = 162f, armL = 40f, legL = 20f, legR = 12f, tilt = 7f, eye = 5f, mouth = 1f, brow = 1f)
        CharState.FIGHT -> { val a = sin(t * 13f); Pose(armR = 100f + a * 32f, armL = 74f - a * 32f, legL = 26f, legR = 22f, squash = 0.97f, tilt = a * 3f, eye = 5f, mouth = 5f, brow = 1f) }
        CharState.SMASH -> { val a = (sin(t * 9f) + 1f) / 2f; Pose(armL = 40f + a * 130f, armR = 40f + a * 130f, legL = 24f, legR = 24f, squash = 0.9f + a * 0.1f, eye = 5f, mouth = 4f, brow = 1f) }
        CharState.CAST -> Pose(armL = 100f + sin(t * 7f) * 40f, armR = 100f - sin(t * 7f) * 40f, legL = 10f, legR = 10f, mouth = 2f, brow = 3f)
        CharState.POWER -> Pose(armL = 40f, armR = 165f, legL = 18f, legR = 18f, eye = 5f, brow = 1f)
        CharState.RUN -> { val a = sin(t * 16f); Pose(armL = 28f - a * 34f, armR = 28f + a * 34f, legL = 18f + a * 38f, legR = 18f - a * 38f, bob = abs(a) * 0.04f, tilt = 6f) }
        CharState.SHRINK -> Pose(armL = 28f, armR = 28f, eye = 4f, mouth = 1f)
        CharState.WALK -> { val a = sin(t * 10f); Pose(armL = 28f - a * 26f, armR = 28f + a * 26f, legL = 18f + a * 30f, legR = 18f - a * 30f, bob = abs(a) * 0.03f) }
        CharState.SAD -> Pose(armL = 6f, armR = 6f, tilt = 5f, bob = 0.035f, eye = 6f, mouth = 3f, brow = 2f)
        CharState.ANGRY -> Pose(armL = 38f, armR = 38f, legL = 14f, legR = 14f, tilt = sin(t * 34f) * 1.6f, eye = 5f, mouth = 5f, brow = 1f)
        CharState.CUTE -> Pose(armL = 70f, armR = 70f, tilt = 8f, bob = breathe, eye = 13f, mouth = 8f)
        CharState.SURPRISED -> Pose(armL = 70f, armR = 70f, legL = 12f, legR = 12f, squash = 1.05f, eye = 8f, mouth = 6f, brow = 3f)
        CharState.LAUGHING -> Pose(armL = 95f, armR = 95f, bob = -abs(sin(t * 14f)) * 0.035f, tilt = sin(t * 14f) * 3f, eye = 1f, mouth = 4f)
        CharState.WINK -> Pose(armR = 125f + sin(t * 6f) * 6f, armL = 20f, eye = 9f, tilt = -4f)
        CharState.DIZZY -> Pose(armL = 38f + sin(t * 3f) * 12f, armR = 38f - sin(t * 3f) * 12f, legL = 12f, legR = 12f, tilt = sin(t * 3f) * 9f, bob = 0.02f, eye = 10f, mouth = 7f)
        CharState.SCARED -> Pose(armL = 115f + sin(t * 30f) * 6f, armR = 115f - sin(t * 30f) * 6f, legL = 26f, legR = 26f, tilt = sin(t * 26f) * 2.2f, eye = 11f, mouth = 7f, brow = 3f)
    }
}

