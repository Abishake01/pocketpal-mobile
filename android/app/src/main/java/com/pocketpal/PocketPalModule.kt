package com.pocketpal

import android.os.Build
import androidx.core.content.ContextCompat
import android.content.Intent
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableMap

class PocketPalModule(private val ctx: ReactApplicationContext) : ReactContextBaseJavaModule(ctx) {

    private val permissions = NativePermissionManager(ctx)
    private val prefs = OverlayPrefs(ctx)

    override fun getName() = "PocketPal"

    override fun initialize() { NativeEventBridge.attach(ctx) }
    override fun invalidate() { NativeEventBridge.detach() }

    @ReactMethod fun hasOverlayPermission(p: Promise) = p.resolve(permissions.hasOverlayPermission())

    @ReactMethod fun requestOverlayPermission(p: Promise) = guard(p) {
        ctx.startActivity(permissions.overlaySettingsIntent()); p.resolve(null)
    }

    @ReactMethod fun hasUsageAccess(p: Promise) = p.resolve(permissions.hasUsageAccess())

    @ReactMethod fun openUsageAccessSettings(p: Promise) = guard(p) {
        ctx.startActivity(permissions.usageAccessSettingsIntent()); p.resolve(null)
    }

    @ReactMethod fun startOverlay(config: ReadableMap, p: Promise) = guard(p) {
        if (!permissions.hasOverlayPermission()) {
            p.reject("E_NO_OVERLAY_PERMISSION", "Display-over-other-apps permission is not granted."); return@guard
        }
        prefs.saveConfig(merge(prefs.loadConfig(), config))
        prefs.enabled = true
        ContextCompat.startForegroundService(ctx, Intent(ctx, FloatingPetService::class.java))
        p.resolve(null)
    }

    @ReactMethod fun stopOverlay(p: Promise) = guard(p) {
        prefs.enabled = false
        val svc = FloatingPetService.instance
        if (svc != null) ctx.startService(Intent(ctx, FloatingPetService::class.java).setAction(FloatingPetService.ACTION_STOP))
        p.resolve(null)
    }

    @ReactMethod fun updateOverlay(config: ReadableMap, p: Promise) = guard(p) {
        prefs.saveConfig(merge(prefs.loadConfig(), config))
        FloatingPetService.instance?.applyConfig()
        p.resolve(null)
    }

    @ReactMethod fun getStatus(p: Promise) = guard(p) {
        val m = Arguments.createMap()
        m.putBoolean("overlayRunning", FloatingPetService.instance != null)
        m.putBoolean("overlayPermission", permissions.hasOverlayPermission())
        m.putBoolean("usageAccess", permissions.hasUsageAccess())
        m.putBoolean("notificationsPermission", permissions.hasNotificationPermission())
        m.putInt("sdkInt", Build.VERSION.SDK_INT)
        p.resolve(m)
    }

    // Required by NativeEventEmitter.
    @ReactMethod fun addListener(eventName: String) {}
    @ReactMethod fun removeListeners(count: Int) {}

    private fun merge(base: OverlayConfig, m: ReadableMap) = OverlayConfig(
        characterId = if (m.hasKey("characterId")) m.getString("characterId") ?: base.characterId else base.characterId,
        sizeDp = if (m.hasKey("sizeDp")) m.getInt("sizeDp") else base.sizeDp,
        opacity = if (m.hasKey("opacity")) m.getDouble("opacity").toFloat() else base.opacity,
        displayMode = if (m.hasKey("displayMode")) m.getString("displayMode") ?: base.displayMode else base.displayMode,
        snapToEdge = if (m.hasKey("snapToEdge")) m.getBoolean("snapToEdge") else base.snapToEdge,
        reducedMotion = if (m.hasKey("reducedMotion")) m.getBoolean("reducedMotion") else base.reducedMotion,
        batterySaver = if (m.hasKey("batterySaver")) m.getBoolean("batterySaver") else base.batterySaver,
    )

    private inline fun guard(p: Promise, block: () -> Unit) {
        try { block() } catch (e: Throwable) { p.reject("E_POCKETPAL", e.message, e) }
    }
}
