package com.pocketpal

import com.pocketpal.character.ReminderKind

/** What FloatingPetService needs from either overlay implementation (legacy floating bubble, or the movement engine). */
interface OverlayController {
    val isShowing: Boolean
    fun show(cfg: OverlayConfig, startVisible: Boolean = true)
    fun applyConfig(cfg: OverlayConfig)
    fun relayout()
    fun setVisible(show: Boolean)
    fun destroy()
    // Movement-engine extras; the legacy bubble ignores these.
    fun triggerReminder(kind: ReminderKind) {}
    fun setBubbleVisible(visible: Boolean) {}
    fun setFocus(on: Boolean) {}
    fun playAnimation(name: String): Boolean = false
}
