package com.pocketpal

/**
 * Lets the host app react to speech-bubble buttons without the overlay knowing about the app's reminder engine.
 * The app sets [onBubbleAction] once at start-up (see MainApplication); the overlay calls it with (reminderId, actionId).
 */
object OverlayHooks {
    @Volatile var onBubbleAction: ((reminderId: String, actionId: String) -> Unit)? = null
}
