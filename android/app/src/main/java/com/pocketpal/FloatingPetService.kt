package com.pocketpal

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.pocketpal.character.CharacterCatalog
import com.pocketpal.character.ReminderKind

/**
 * Foreground service hosting the floating companion. It reads everything it needs from
 * [OverlayPrefs], so it works with no JS runtime (e.g. after the app is swiped away or the
 * service is restarted by the system). It does NOT survive force-stop; Android forbids that.
 */
class FloatingPetService : Service(), OverlayWindowManager.Listener, ScreenStateReceiver.Callback {

    companion object {
        const val ACTION_STOP = "com.pocketpal.action.STOP"
        @Volatile var instance: FloatingPetService? = null
            private set
        /** True between the start request and the service actually starting. */
        @Volatile var starting = false
    }

    private lateinit var prefs: OverlayPrefs
    private lateinit var permissions: NativePermissionManager
    private var overlay: OverlayController? = null
    private var overlayIsMovement = false
    private val screenReceiver = ScreenStateReceiver(this)

    override fun onCreate() {
        super.onCreate()
        prefs = OverlayPrefs(this)
        CustomCharacters.loadAll(this) // service can start with no JS runtime, so it registers custom characters itself
        permissions = NativePermissionManager(this)
        instance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        starting = false
        // Must be called promptly after startForegroundService(), on every path.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(
            this, NotificationHelper.OVERLAY_NOTIFICATION_ID,
            NotificationHelper.overlayNotification(this, "Your companion"), type,
        )

        if (intent?.action == ACTION_STOP) { stopByUser(); return START_NOT_STICKY }

        // System restart with a null intent: only resume if the user left the companion on.
        if (intent == null && !prefs.enabled) { stopSelf(); return START_NOT_STICKY }

        // Permission can be revoked at any time; never crash, just stop cleanly.
        if (!permissions.hasOverlayPermission()) {
            prefs.enabled = false
            NativeEventBridge.emit("permissionStatusChanged") { putString("permission", "overlay"); putBoolean("granted", false) }
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        prefs.enabled = true // a stop queued just before this start may have cleared it
        screenReceiver.register(this)
        val showNow = ScreenStateReceiver.isInteractive(this) && !ScreenStateReceiver.isLocked(this)
        ensureOverlay(prefs.loadConfig(), showNow)
        NativeEventBridge.emit("overlayStarted")
        return START_STICKY
    }

    /**
     * Characters with movement abilities (see CharacterCatalog) get the physics/behaviour overlay; every other character keeps
     * the original floating bubble exactly as before. Switching characters swaps the implementation cleanly.
     */
    private fun ensureOverlay(cfg: OverlayConfig, startVisible: Boolean) {
        val wantMovement = CharacterCatalog.usesMovementEngine(cfg.characterId)
        if (overlay == null || overlayIsMovement != wantMovement) {
            overlay?.destroy()
            overlay = if (wantMovement) MovementOverlayManager(this, prefs, this) else OverlayWindowManager(this, prefs, this)
            overlayIsMovement = wantMovement
        }
        overlay?.show(cfg, startVisible)
    }

    /** Called by the RN module when settings change while running. */
    fun applyConfig() {
        val o = overlay ?: return
        if (!o.isShowing) return
        val cfg = prefs.loadConfig()
        if (CharacterCatalog.usesMovementEngine(cfg.characterId) != overlayIsMovement) ensureOverlay(cfg, true) else o.applyConfig(cfg)
    }

    // Reminder / focus hooks. They work with no JS runtime once the schedule lives natively (Phase 5); today JS calls them.
    fun triggerReminder(kind: String) = runCatching { overlay?.triggerReminder(ReminderKind.valueOf(kind)) }
    fun setBubbleVisible(v: Boolean) { overlay?.setBubbleVisible(v) }
    fun showReminder(kind: String, id: String, text: String, actions: List<BubbleAction>) { runCatching { overlay?.showReminder(ReminderKind.valueOf(kind), id, text, actions) } }
    fun dismissReminderBubble() { overlay?.hideBubble() }
    fun setFocus(on: Boolean) { overlay?.setFocus(on) }
    fun playAnimation(name: String): Boolean = overlay?.playAnimation(name) ?: false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.relayout()
    }

    private fun stopByUser() {
        prefs.enabled = false
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        overlay?.destroy()
        screenReceiver.unregister(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        overlay?.destroy()
        screenReceiver.unregister(this)
        instance = null
        NativeEventBridge.emit("overlayStopped")
        super.onDestroy()
    }

    // ---- OverlayWindowManager.Listener ----
    override fun onTap() = NativeEventBridge.emit("characterTapped") { putString("type", "single") }
    override fun onDoubleTap() = NativeEventBridge.emit("characterTapped") { putString("type", "double") }
    override fun onLongPress() = NativeEventBridge.emit("characterTapped") { putString("type", "long") }
    override fun onStopRequested() = stopByUser()
    override fun onMoved(xFraction: Float, yFraction: Float) =
        NativeEventBridge.emit("characterPositionChanged") { putDouble("x", xFraction.toDouble()); putDouble("y", yFraction.toDouble()) }

    // ---- ScreenStateReceiver.Callback: hide while screen is off or locked; animation pauses with it ----
    override fun onScreenOff() { overlay?.setVisible(false) }
    override fun onScreenOn(locked: Boolean) { if (!locked) overlay?.setVisible(true) }
    override fun onUserPresent() { overlay?.setVisible(true) }
}
