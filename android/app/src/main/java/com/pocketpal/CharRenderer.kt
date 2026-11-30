package com.pocketpal

import android.graphics.Canvas
import com.pocketpal.character.CharacterSimulation

/** Draws a character for the current simulation state into a [w] x [w] box centred at the canvas origin's box centre. */
interface CharRenderer {
    fun draw(c: Canvas, w: Float, sim: CharacterSimulation, t: Float)
    /** Free bitmaps / caches. Called when the overlay or preview goes away. */
    fun release() {}
}
