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
    /** Reminder choreography, then a speech bubble with [actions] once the character is in position. */
    fun showReminder(kind: ReminderKind, id: String, text: String, actions: List<BubbleAction>) {}
    fun hideBubble() {}
    fun setBubbleVisible(visible: Boolean) {}
    fun setFocus(on: Boolean) {}
    fun playAnimation(name: String): Boolean = false
}
