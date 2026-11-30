package com.pocketpal

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager

/**
 * Screen on/off/unlock. These broadcasts cannot be declared in the manifest, so the receiver is
 * registered dynamically by FloatingPetService (and Phase 4's usage monitor) for as long as they run.
 */
class ScreenStateReceiver(private val callback: Callback) : BroadcastReceiver() {
    interface Callback {
        fun onScreenOff()
        fun onScreenOn(locked: Boolean)
        fun onUserPresent()
    }

    private var registered = false

    fun register(context: Context) {
        if (registered) return
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        context.applicationContext.registerReceiver(this, f)
        registered = true
    }

    fun unregister(context: Context) {
        if (!registered) return
        try { context.applicationContext.unregisterReceiver(this) } catch (_: IllegalArgumentException) {}
        registered = false
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SCREEN_OFF -> callback.onScreenOff()
            Intent.ACTION_SCREEN_ON -> callback.onScreenOn(isLocked(context))
            Intent.ACTION_USER_PRESENT -> callback.onUserPresent()
        }
    }

    companion object {
        fun isLocked(context: Context): Boolean =
            (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked

        fun isInteractive(context: Context): Boolean =
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
    }
}
