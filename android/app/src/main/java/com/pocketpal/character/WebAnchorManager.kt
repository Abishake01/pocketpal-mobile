package com.pocketpal.character

import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

data class Anchor(val x: Float, val y: Float)

/**
 * Chooses virtual web anchors on the display's top/side edges. Anchors are chosen so the whole
 * pendulum arc (both extremes and the lowest point) stays inside the usable area.
 */
class WebAnchorManager(private val b: ScreenBoundaryManager, private val rng: Random) {

    /**
     * Virtual anchor ahead of the character in [dir] (+1 right, -1 left). It sits on the top edge when the web is long
     * enough to reach it, otherwise in open screen space at the maximum web length. The whole pendulum arc (both
     * extremes and the lowest point) must stay inside the usable area. Null when no valid swing exists.
     */
    fun pickForSwing(px: Float, py: Float, dir: Int, maxLen: Float): Anchor? {
        val top = b.usable.top
        val depth = py - top
        if (depth < b.size * 1.5f) return null
        for (attempt in 0 until 8) {
            val phi = (20 + rng.nextFloat() * 25) * (PI.toFloat() / 180f) * (1f - attempt * 0.1f).coerceAtLeast(0.2f)
            val room = if (dir > 0) b.center.right - px else px - b.center.left
            val len = minOf(maxLen, depth / cos(phi), room / (2f * kotlin.math.sin(phi)))
            if (len < b.size * 1.5f) continue
            val ay = py - len * cos(phi)
            val ax = px + dir * len * kotlin.math.sin(phi)
            val farX = px + dir * 2f * len * kotlin.math.sin(phi)
            if (ax < b.usable.left || ax > b.usable.right) continue
            if (farX < b.center.left || farX > b.center.right) continue
            if (ay + len > b.center.bottom - b.size * 0.1f) continue
            return Anchor(ax, ay)
        }
        return null
    }

    /** Side-wall anchor for WEB_PULL: roughly level with the character, slightly above. */
    fun pickForPull(px: Float, py: Float, wall: Surface): Anchor {
        val ax = if (wall == Surface.LEFT_WALL) b.usable.left else b.usable.right
        return Anchor(ax, b.clampY(py - b.size * 0.5f))
    }

    fun directionWithRoom(px: Float): Int = if (px < (b.center.left + b.center.right) / 2f) 1 else -1
}
