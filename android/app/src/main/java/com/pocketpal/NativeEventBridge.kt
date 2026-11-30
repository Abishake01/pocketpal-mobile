package com.pocketpal

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.WritableMap

/**
 * One-way native -> JS events. Native services never depend on JS being alive: when the JS
 * runtime is gone, events are simply dropped (state is re-read from native on next app open).
 */
object NativeEventBridge {
    @Volatile
    private var reactContext: ReactApplicationContext? = null

    fun attach(ctx: ReactApplicationContext) {
        reactContext = ctx
    }

    fun detach() {
        reactContext = null
    }

    fun emit(name: String, build: (WritableMap.() -> Unit)? = null) {
        val ctx = reactContext ?: return
        if (!ctx.hasActiveReactInstance()) return
        try {
            val map = Arguments.createMap()
            build?.invoke(map)
            ctx.emitDeviceEvent(name, map)
        } catch (_: Throwable) {
            // JS side may be tearing down; never let that crash a native service.
        }
    }
}
