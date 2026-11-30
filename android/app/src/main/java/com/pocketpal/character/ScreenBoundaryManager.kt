package com.pocketpal.character

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

enum class Surface { FLOATING, FLOOR, LEFT_WALL, RIGHT_WALL, CEILING, WEB, AIR }

/**
 * Screen-relative virtual geometry. [usable] is the screen minus system bars and cutouts (supplied by the
 * Android layer). Nothing here looks at other apps' content: surfaces are the edges of the display only.
 * Positions are character CENTRES, so [center] is [usable] shrunk by half the character size.
 */
class ScreenBoundaryManager(val usable: Box, val size: Float) {
    val center = Box(
        usable.left + size / 2f, usable.top + size / 2f,
        (usable.right - size / 2f).coerceAtLeast(usable.left + size / 2f),
        (usable.bottom - size / 2f).coerceAtLeast(usable.top + size / 2f),
    )
    fun clampX(x: Float) = x.coerceIn(center.left, center.right)
    fun clampY(y: Float) = y.coerceIn(center.top, center.bottom)
    fun nearerWall(x: Float) = if (x - center.left <= center.right - x) Surface.LEFT_WALL else Surface.RIGHT_WALL
    fun wallX(s: Surface) = if (s == Surface.LEFT_WALL) center.left else center.right
}
