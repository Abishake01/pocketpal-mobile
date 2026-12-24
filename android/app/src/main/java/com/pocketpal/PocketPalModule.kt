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
import com.facebook.react.bridge.UiThreadUtil

class PocketPalModule(private val ctx: ReactApplicationContext) : ReactContextBaseJavaModule(ctx) {

    private val permissions = NativePermissionManager(ctx)
    private val prefs = OverlayPrefs(ctx)

    override fun getName() = "PocketPal"

    override fun initialize() { NativeEventBridge.attach(ctx); CustomCharacters.loadAll(ctx) }
    override fun invalidate() { NativeEventBridge.detach() }

    @ReactMethod fun hasOverlayPermission(p: Promise) = p.resolve(permissions.hasOverlayPermission())

    @ReactMethod fun requestOverlayPermission(p: Promise) = guard(p) {
        ctx.startActivity(permissions.overlaySettingsIntent()); p.resolve(null)
    }

    @ReactMethod fun openAppSettings(p: Promise) = guard(p) {
        ctx.startActivity(permissions.appSettingsIntent()); p.resolve(null)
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
        FloatingPetService.starting = true // the service is created asynchronously; report it as on until it has started
        try { ContextCompat.startForegroundService(ctx, Intent(ctx, FloatingPetService::class.java)) }
        catch (e: Throwable) { FloatingPetService.starting = false; prefs.enabled = false; throw e }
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
        onMain(p) { FloatingPetService.instance?.applyConfig(); null }
    }

    @ReactMethod fun getStatus(p: Promise) = guard(p) {
        val m = Arguments.createMap()
        m.putBoolean("overlayRunning", prefs.enabled && (FloatingPetService.instance != null || FloatingPetService.starting))
        m.putBoolean("overlayPermission", permissions.hasOverlayPermission())
        m.putBoolean("usageAccess", permissions.hasUsageAccess())
        m.putBoolean("notificationsPermission", permissions.hasNotificationPermission())
        m.putInt("sdkInt", Build.VERSION.SDK_INT)
        p.resolve(m)
    }

    /** Reminder choreography: SCREEN_TIME, WATER, CUSTOM, FOCUS_START, FOCUS_END, SLEEP, COMPLETED. No-op if the overlay is not running. */
    @ReactMethod fun triggerReminderAnimation(kind: String, p: Promise) = onMain(p) {
        FloatingPetService.instance?.triggerReminder(kind); FloatingPetService.instance != null
    }
    @ReactMethod fun setReminderBubbleVisible(visible: Boolean, p: Promise) = onMain(p) { FloatingPetService.instance?.setBubbleVisible(visible); null }
    @ReactMethod fun setFocusMode(on: Boolean, p: Promise) = onMain(p) { FloatingPetService.instance?.setFocus(on); null }
    /** Plays a named demo (swing, hang, crawl, jump, wave, ...) on the running overlay. Resolves false if not running/unsupported. */
    @ReactMethod fun playOverlayAnimation(name: String, p: Promise) = onMain(p) { FloatingPetService.instance?.playAnimation(name) ?: false }

    @ReactMethod fun getCharacterReport(characterId: String, p: Promise) = guard(p) {
        p.resolve(CharacterManifestLoader.report(ctx, characterId))
    }

    /** Characters the host app supplied under assets/pocketpal/characters (rescans each call). */
    @ReactMethod fun listCustomCharacters(p: Promise) = guard(p) {
        val problems = CustomCharacters.loadAll(ctx)
        val arr = Arguments.createArray()
        for (d in CustomCharacters.all()) {
            val m = Arguments.createMap(); m.putString("id", d.id); m.putString("name", d.name)
            val caps = Arguments.createArray(); d.caps.forEach { caps.pushString(it.name) }; m.putArray("capabilities", caps)
            arr.pushMap(m)
        }
        val out = Arguments.createMap(); out.putArray("characters", arr)
        val pr = Arguments.createArray(); problems.forEach { pr.pushString(it) }; out.putArray("problems", pr)
        p.resolve(out)
    }

    // ---- wellbeing: reminders, usage, events ----
    /** JS pushes the full snapshot (reminders + settings). Native re-arms its alarm and the usage monitor and returns the next fire times. */
    @ReactMethod fun syncReminders(json: String, p: Promise) = guard(p) {
        NativeStore(ctx).saveSnapshot(json); ReminderEngine.rescheduleAll(ctx)
        p.resolve(nextTriggersJson())
    }

    private fun nextTriggersJson(): String {
        val arr = org.json.JSONArray(); NativeStore(ctx).nextAt().forEach { (id, at) -> arr.put(org.json.JSONObject().put("id", id).put("at", at)) }; return arr.toString()
    }

    @ReactMethod fun getNextTriggers(p: Promise) = guard(p) { p.resolve(nextTriggersJson()) }

    /** Events queued natively while JS was not running (reminder done/snoozed/skipped, water, breaks). Returns a JSON array and clears it. */
    @ReactMethod fun drainEvents(p: Promise) = guard(p) { p.resolve(NativeStore(ctx).drainEvents()) }

    /** Real usage numbers (JSON): per-day screen time, longest run, breaks, top apps, current continuous use. */
    @ReactMethod fun getUsageReport(days: Int, p: Promise) = guard(p) { p.resolve(UsageMonitor.reportJson(ctx, days.coerceIn(1, 14))) }

    /** "Send test": fires the reminder immediately (notification + character + bubble). */
    @ReactMethod fun fireReminderNow(id: String, p: Promise) = guard(p) { p.resolve(ReminderEngine.fireNow(ctx, id)) }

    // Required by NativeEventEmitter.
    @ReactMethod fun addListener(eventName: String) {}
    @ReactMethod fun removeListeners(count: Int) {}

    private fun merge(base: OverlayConfig, m: ReadableMap) = OverlayConfig(
        frequency = if (m.hasKey("frequency")) m.getString("frequency") ?: base.frequency else base.frequency,
        movementSpeed = if (m.hasKey("movementSpeed")) m.getDouble("movementSpeed").toFloat() else base.movementSpeed,
        swingSpeed = if (m.hasKey("swingSpeed")) m.getDouble("swingSpeed").toFloat() else base.swingSpeed,
        webLength = if (m.hasKey("webLength")) m.getDouble("webLength").toFloat() else base.webLength,
        hangingDepth = if (m.hasKey("hangingDepth")) m.getDouble("hangingDepth").toFloat() else base.hangingDepth,
        webColor = if (m.hasKey("webColor")) m.getDouble("webColor").toLong().toInt() else base.webColor,
        randomAnimations = if (m.hasKey("randomAnimations")) m.getBoolean("randomAnimations") else base.randomAnimations,
        soundEffects = if (m.hasKey("soundEffects")) m.getBoolean("soundEffects") else base.soundEffects,
        gestureMovement = if (m.hasKey("gestureMovement")) m.getBoolean("gestureMovement") else base.gestureMovement,
        reminderAnimations = if (m.hasKey("reminderAnimations")) m.getBoolean("reminderAnimations") else base.reminderAnimations,
        characterId = if (m.hasKey("characterId")) m.getString("characterId") ?: base.characterId else base.characterId,
        sizeDp = if (m.hasKey("sizeDp")) m.getInt("sizeDp") else base.sizeDp,
        opacity = if (m.hasKey("opacity")) m.getDouble("opacity").toFloat() else base.opacity,
        displayMode = if (m.hasKey("displayMode")) m.getString("displayMode") ?: base.displayMode else base.displayMode,
        snapToEdge = if (m.hasKey("snapToEdge")) m.getBoolean("snapToEdge") else base.snapToEdge,
        reducedMotion = if (m.hasKey("reducedMotion")) m.getBoolean("reducedMotion") else base.reducedMotion,
        batterySaver = if (m.hasKey("batterySaver")) m.getBoolean("batterySaver") else base.batterySaver,
    )

    /** React methods run on a background thread, but the overlay's windows and simulation belong to the main thread. */
    private fun onMain(p: Promise, block: () -> Any?) {
        UiThreadUtil.runOnUiThread { guard(p) { p.resolve(block()) } }
    }

    private inline fun guard(p: Promise, block: () -> Unit) {
        try { block() } catch (e: Throwable) { p.reject("E_POCKETPAL", e.message, e) }
    }
}
