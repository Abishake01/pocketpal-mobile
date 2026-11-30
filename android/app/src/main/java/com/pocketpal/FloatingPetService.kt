package com.pocketpal

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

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
    }

    private lateinit var prefs: OverlayPrefs
    private lateinit var permissions: NativePermissionManager
    private lateinit var overlay: OverlayWindowManager
    private val screenReceiver = ScreenStateReceiver(this)

    override fun onCreate() {
        super.onCreate()
        prefs = OverlayPrefs(this)
        permissions = NativePermissionManager(this)
        overlay = OverlayWindowManager(this, prefs, this)
        instance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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

        screenReceiver.register(this)
        val showNow = ScreenStateReceiver.isInteractive(this) && !ScreenStateReceiver.isLocked(this)
        overlay.show(prefs.loadConfig(), startVisible = showNow)
        NativeEventBridge.emit("overlayStarted")
        return START_STICKY
    }

    /** Called by the RN module when settings change while running. */
    fun applyConfig() {
        if (overlay.isShowing) overlay.applyConfig(prefs.loadConfig())
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay.relayout()
    }

    private fun stopByUser() {
        prefs.enabled = false
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        overlay.destroy()
        screenReceiver.unregister(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        overlay.destroy()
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
    override fun onScreenOff() = overlay.setVisible(false)
    override fun onScreenOn(locked: Boolean) { if (!locked) overlay.setVisible(true) }
    override fun onUserPresent() = overlay.setVisible(true)
}
