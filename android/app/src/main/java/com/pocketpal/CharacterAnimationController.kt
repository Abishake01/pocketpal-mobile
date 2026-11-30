package com.pocketpal

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

enum class PetState { IDLE, HAPPY, DRAGGING, SLEEPING }

/**
 * Drives animation frames at a capped frame rate, and only while running. When stopped (screen
 * off, overlay hidden) it posts nothing, so it costs no CPU. In reduced-motion mode it renders
 * a single static frame per state change instead of looping.
 */
class CharacterAnimationController(
    private val onFrame: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var stateUntil = 0L
    private var startedAt = SystemClock.uptimeMillis()

    var state: PetState = PetState.IDLE
        private set
    var fps: Int = 15
    var reducedMotion: Boolean = false

    /** Milliseconds since the animation clock started; used by the view to derive poses. */
    val timeMs: Long get() = SystemClock.uptimeMillis() - startedAt

    private var stateStartedAt: Long = startedAt

    /** Milliseconds since the current state was entered. */
    val stateElapsedMs: Long get() = SystemClock.uptimeMillis() - stateStartedAt

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            if (stateUntil != 0L && SystemClock.uptimeMillis() >= stateUntil) {
                state = PetState.IDLE
                stateUntil = 0L
            }
            onFrame()
            if (!reducedMotion) handler.postDelayed(this, (1000L / fps.coerceIn(5, 30)))
        }
    }

    fun start() {
        if (running) return
        running = true
        handler.post(tick)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
    }

    /** Enter [s]; timed states (>0) fall back to IDLE afterwards. */
    fun setState(s: PetState, durationMs: Long = 0) {
        state = s
        stateStartedAt = SystemClock.uptimeMillis()
        stateUntil = if (durationMs > 0) stateStartedAt + durationMs else 0L
        if (running) {
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
    }

    fun release() {
        stop()
    }
}
