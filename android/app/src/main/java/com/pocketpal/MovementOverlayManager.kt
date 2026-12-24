package com.pocketpal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.pocketpal.character.CharacterCatalog
import com.pocketpal.character.CharacterSimulation
import com.pocketpal.character.MovementSettings
import com.pocketpal.character.ReminderKind
import com.pocketpal.character.ScreenBoundaryManager
import com.pocketpal.character.SimListener
import com.pocketpal.character.SpeechKind
import kotlin.math.hypot

/** The character window content: renders the simulation's current pose. Window is character-sized (small). */
class MovementCharacterView(context: Context, private val sim: CharacterSimulation, var renderer: CharRenderer) : View(context) {
    var showStop = false
        set(v) { field = v; invalidate() }
    private val density = resources.displayMetrics.density
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        renderer.draw(canvas, width.toFloat(), sim, SystemClock.uptimeMillis() / 1000f)
        if (showStop) {
            val r = RectF(width - 30 * density, 0f, width.toFloat(), 30 * density)
            badge.style = Paint.Style.FILL; badge.color = Color.parseColor("#E5605A")
            canvas.drawCircle(r.centerX(), r.centerY(), 13 * density, badge)
            badge.style = Paint.Style.STROKE; badge.color = Color.WHITE; badge.strokeWidth = 2.2f * density; badge.strokeCap = Paint.Cap.ROUND
            val d = 5 * density
            canvas.drawLine(r.centerX() - d, r.centerY() - d, r.centerX() + d, r.centerY() + d, badge)
            canvas.drawLine(r.centerX() + d, r.centerY() - d, r.centerX() - d, r.centerY() + d, badge)
        }
    }

    fun hitsStop(e: MotionEvent): Boolean = showStop && RectF(width - 30 * density, 0f, width.toFloat(), 30 * density).contains(e.x, e.y)
}

/**
 * Hosts the movement engine over other apps. Two windows, both as small as practical:
 *  - the character window (character-sized, touchable) that follows the simulation, and
 *  - a web window (NOT_TOUCHABLE, so it can never block touches) that exists only while a web is on screen.
 * Frames are driven by Choreographer only while the character is moving; at rest a slow Handler tick keeps blinking and the
 * autonomy timer alive, and everything stops while the screen is off.
 */
class MovementOverlayManager(
    private val context: Context,
    private val prefs: OverlayPrefs,
    private val listener: OverlayWindowManager.Listener,
) : OverlayController {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private var renderer: CharRenderer = CharacterRenderer()
    private var cfg = OverlayConfig()
    private var sim: CharacterSimulation? = null
    private var charView: MovementCharacterView? = null
    private var charParams: WindowManager.LayoutParams? = null
    private var bubble: SpeechBubble? = null
    private var pendingBubble: Triple<String, String, List<BubbleAction>>? = null // (reminder id, text, actions) shown when the pose is reached
    private var activeReminderId = ""
    private var webView: WebRenderingView? = null
    private var webParams: WindowManager.LayoutParams? = null
    private var visible = true
    private var frameMode = false
    private var lastNanos = 0L
    private var lastRenderNanos = 0L
    private var webGoneSince = 0L
    private var lastSaveMs = 0L
    private var lastX = Int.MIN_VALUE
    private var lastY = Int.MIN_VALUE

    override val isShowing: Boolean get() = charView != null
    private val sizePx: Int get() = (cfg.sizeDp * density).toInt()

    override fun show(cfg: OverlayConfig, startVisible: Boolean) {
        if (isShowing) { applyConfig(cfg); setVisible(startVisible); return }
        this.cfg = cfg
        CustomCharacters.loadAll(context)
        renderer = RendererFactory.create(context, cfg.characterId)
        val b = bounds()
        val s = CharacterSimulation(CharacterCatalog.capabilities(cfg.characterId), b, settingsFrom(cfg), System.nanoTime())
        // Restore the last saved position (fraction of the free area).
        s.physics.rest(b.center.left + prefs.posX * b.center.width, b.center.top + prefs.posY * b.center.height)
        bubble = SpeechBubble(context, wm) { actionId -> handleBubbleAction(actionId) }
        s.listener = object : SimListener {
            override fun onSpeech(kind: SpeechKind) {
                if (kind == SpeechKind.TAP) listener.onTap()
                else NativeEventBridge.emit("characterSaid") { putString("kind", kind.name) }
                // Short friendly bubble (not while a reminder bubble with buttons is showing).
                if (bubble?.hasActions != true) bubble?.show(if (kind == SpeechKind.HELLO) Greetings.hello(cfg.characterId) else Greetings.tap(cfg.characterId), emptyList(), 1800L)
            }
            override fun onReminderPose(kind: ReminderKind) {
                NativeEventBridge.emit("reminderPoseReached") { putString("kind", kind.name) }
                pendingBubble?.let { (id, text, actions) -> presentBubble(id, text, actions) }
            }
            override fun onSequence(name: String) = NativeEventBridge.emit("behaviorStarted") { putString("name", name) }
        }
        applyGestureFlags(s); applyAttachment(s, cfg.characterId); s.persona = cfg.characterId
        if (focusOn) s.setFocus(true)
        sim = s
        val v = MovementCharacterView(context, s, renderer)
        v.alpha = cfg.opacity
        val p = WindowManager.LayoutParams(
            sizePx, sizePx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        charView = v; charParams = p
        syncWindow(force = true)
        v.setOnTouchListener(touchHandler(v, s))
        wm.addView(v, p)
        // Modes with a resting stance (e.g. hanging) head there as soon as the character appears.
        s.setMode(settingsFrom(cfg).mode)
        setVisible(startVisible)
    }

    override fun applyConfig(cfg: OverlayConfig) {
        val s = sim ?: return
        if (cfg.characterId != this.cfg.characterId) {
            // Abilities are fixed per simulation, so a new character needs a new one. Position and visibility carry over.
            val wasVisible = visible
            destroy()
            show(cfg, wasVisible)
            if (!cfg.reducedMotion && cfg.displayMode != "sleep") playAnimation("power") // heroes introduce themselves with their signature move
            return
        }
        val modeChanged = CharacterCatalog.modeFromString(cfg.displayMode) != s.settings.mode
        val sizeChanged = cfg.sizeDp != this.cfg.sizeDp
        this.cfg = cfg
        copySettings(cfg, s.settings)
        s.applySettings(); applyGestureFlags(s)
        charView?.alpha = cfg.opacity
        charParams?.let { it.width = sizePx; it.height = sizePx }
        if (sizeChanged) s.setBounds(bounds())
        if (modeChanged) s.setMode(s.settings.mode)
        syncWindow(force = true)
        reschedule()
    }

    override fun relayout() {
        val s = sim ?: return
        s.setBounds(bounds()); syncWindow(force = true); removeWeb(); reschedule()
    }

    override fun setVisible(show: Boolean) {
        // while the user has hidden the companion for a while, screen-on / unlock events must not bring it back early
        if (show && SystemClock.uptimeMillis() < hiddenUntil) return
        visible = show
        charView?.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) { stopLoops(); removeWeb() } else reschedule()
    }

    override fun triggerReminder(kind: ReminderKind) {
        if (!cfg.reminderAnimations) {
            // Animation disabled by the user: still tell JS the "pose" was reached so the bubble shows immediately.
            NativeEventBridge.emit("reminderPoseReached") { putString("kind", kind.name) }; return
        }
        sim?.triggerReminder(kind); reschedule()
    }
    override fun setBubbleVisible(visible: Boolean) { sim?.bubbleVisible = visible }

    private fun presentBubble(id: String, text: String, actions: List<BubbleAction>) {
        activeReminderId = id; pendingBubble = null
        bubble?.show(text, actions); sim?.bubbleVisible = true
        sim?.let { repositionBubble(it) }
    }

    override fun showReminder(kind: ReminderKind, id: String, text: String, actions: List<BubbleAction>) {
        handler.post {
            if (!isShowing) return@post
            if (!cfg.reminderAnimations) { presentBubble(id, text, actions); return@post }
            pendingBubble = Triple(id, text, actions); activeReminderId = id
            sim?.triggerReminder(kind); reschedule()
        }
    }

    private var hiddenUntil = 0L

    private fun handleBubbleAction(id: String) {
        if (activeReminderId == QUICK) {
            when (id) {
                "quick:stop" -> listener.onStopRequested()
                "quick:hide" -> hideForMinutes(30)
                "quick:open" -> context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                else -> OverlayHooks.onBubbleAction?.invoke(QUICK, id) // water, break: the host app records them
            }
            hideBubble(); return
        }
        OverlayHooks.onBubbleAction?.invoke(activeReminderId, id) ?: hideBubble()
    }

    /** Long press: compact quick-action menu in a speech bubble. */
    private fun showQuickMenu() {
        if (bubble?.hasActions == true) return
        activeReminderId = QUICK
        bubble?.show("What would you like to do?", listOf(
            BubbleAction("quick:water", "Drink water"), BubbleAction("quick:break", "Take a break"), BubbleAction("quick:hide", "Hide 30 min"),
            BubbleAction("quick:open", "Open PocketPal"), BubbleAction("quick:stop", "Stop companion")), 9000L)
        sim?.bubbleVisible = true; sim?.let { repositionBubble(it) }
    }

    private fun hideForMinutes(min: Int) {
        hiddenUntil = SystemClock.uptimeMillis() + min * 60_000L
        setVisible(false)
        handler.postDelayed({ if (isShowing && SystemClock.uptimeMillis() >= hiddenUntil) setVisible(ScreenStateReceiver.isInteractive(context) && !ScreenStateReceiver.isLocked(context)) }, min * 60_000L + 500L)
    }

    override fun hideBubble() { handler.post { bubble?.hide(); pendingBubble = null; sim?.bubbleVisible = false } }

    private fun repositionBubble(s: CharacterSimulation) { if (bubble?.isVisible == true) bubble?.reposition(s.x, s.y, s.bounds.size, s.bounds.usable) }
    private var focusOn = false
    override fun setFocus(on: Boolean) { focusOn = on; sim?.setFocus(on) }
    override fun playAnimation(name: String): Boolean { val ok = sim?.playDemo(name) ?: false; if (ok) reschedule(); return ok }

    override fun destroy() {
        savePosition()
        bubble?.hide(); bubble = null; pendingBubble = null
        stopLoops(); removeWeb()
        charView?.let { try { wm.removeViewImmediate(it) } catch (_: IllegalArgumentException) {} }
        renderer.release()
        charView = null; charParams = null; sim = null
    }

    // ---------------------------------------------------------------- config mapping

    private fun settingsFrom(c: OverlayConfig) = MovementSettings(density = density).also { copySettings(c, it) }

    private fun copySettings(c: OverlayConfig, s: MovementSettings) {
        s.mode = CharacterCatalog.modeFromString(c.displayMode)
        s.frequency = CharacterCatalog.frequencyFromString(c.frequency)
        s.movementSpeed = c.movementSpeed; s.swingSpeed = c.swingSpeed
        s.webLength = c.webLength; s.hangingDepth = c.hangingDepth
        s.randomAnimations = c.randomAnimations
        s.reducedMotion = c.reducedMotion
        s.density = density
    }

    private fun applyAttachment(s: CharacterSimulation, id: String) {
        CustomCharacters.get(id)?.let { s.handX = it.handX; s.handY = it.handY; s.feetY = it.feetY }
    }

    private fun applyGestureFlags(s: CharacterSimulation) { s.gesturesMove = cfg.gestureMovement }

    private fun bounds(): ScreenBoundaryManager = ScreenBoundaryManager(ScreenMetrics.usableArea(context, wm), sizePx.toFloat())

    // ---------------------------------------------------------------- frame loops

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val s = sim ?: return
            if (!visible) return
            val target = targetFps(s)
            val minGap = 1_000_000_000L / target
            if (lastRenderNanos != 0L && frameTimeNanos - lastRenderNanos < minGap - 2_000_000L) {
                Choreographer.getInstance().postFrameCallback(this); return
            }
            val dt = if (lastNanos == 0L) 1f / 60f else (frameTimeNanos - lastNanos) / 1e9f
            lastNanos = frameTimeNanos; lastRenderNanos = frameTimeNanos
            s.step(dt)
            render(s)
            if (s.needsFrames) Choreographer.getInstance().postFrameCallback(this) else { frameMode = false; lastNanos = 0L; lastRenderNanos = 0L; scheduleIdle() }
        }
    }

    private val idle = object : Runnable {
        override fun run() {
            val s = sim ?: return
            if (!visible) return
            val dt = idleIntervalMs() / 1000f
            s.idleTick(dt)
            if (s.needsFrames) { reschedule(); return }
            render(s)
            handler.postDelayed(this, idleIntervalMs())
        }
    }

    private fun targetFps(s: CharacterSimulation): Int = when {
        cfg.reducedMotion -> 12
        cfg.batterySaver -> if (s.isTravelling) 20 else 10
        else -> if (s.isTravelling) 30 else 15
    }
    private fun idleIntervalMs(): Long = when { cfg.reducedMotion -> 1000L; cfg.batterySaver -> 250L; else -> 125L }

    private fun reschedule() {
        val s = sim ?: return
        if (!visible) return
        handler.removeCallbacks(idle)
        Choreographer.getInstance().removeFrameCallback(frame)
        if (s.needsFrames) { frameMode = true; Choreographer.getInstance().postFrameCallback(frame) } else { frameMode = false; scheduleIdle() }
    }

    private fun scheduleIdle() { handler.removeCallbacks(idle); handler.postDelayed(idle, idleIntervalMs()) }

    private fun stopLoops() {
        handler.removeCallbacks(idle)
        Choreographer.getInstance().removeFrameCallback(frame)
        frameMode = false; lastNanos = 0L; lastRenderNanos = 0L
    }

    private fun render(s: CharacterSimulation) {
        syncWindow(false)
        charView?.invalidate()
        repositionBubble(s)
        // Web window exists only while there is a web (plus a short grace so it can finish retracting).
        if (s.web != null || s.effects.isNotEmpty()) { // the click-through window also carries power effects (arrows, bolts, shockwaves...)
            webGoneSince = 0L
            if (webView == null) addWeb(s)
            webView?.invalidate()
        } else if (webView != null) {
            if (webGoneSince == 0L) webGoneSince = SystemClock.uptimeMillis()
            else if (SystemClock.uptimeMillis() - webGoneSince > 400) removeWeb()
        }
        val now = SystemClock.uptimeMillis()
        if (!s.needsFrames && now - lastSaveMs > 1000) { savePosition(); lastSaveMs = now }
    }

    private fun syncWindow(force: Boolean) {
        val s = sim ?: return; val v = charView ?: return; val p = charParams ?: return
        val x = (s.x - sizePx / 2f).toInt(); val y = (s.y - sizePx / 2f).toInt()
        if (!force && x == lastX && y == lastY) return
        lastX = x; lastY = y; p.x = x; p.y = y
        try { wm.updateViewLayout(v, p) } catch (_: IllegalArgumentException) {}
    }

    private fun addWeb(s: CharacterSimulation) {
        val v = WebRenderingView(context, s).also { it.webColor = cfg.webColor }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // NOT_TOUCHABLE: every touch passes straight through to whatever is underneath.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try { wm.addView(v, p); webView = v; webParams = p } catch (_: Exception) { /* overlay not allowed right now */ }
    }

    private fun removeWeb() {
        webView?.let { try { wm.removeViewImmediate(it) } catch (_: IllegalArgumentException) {} }
        webView = null; webParams = null; webGoneSince = 0L
    }

    private fun savePosition() {
        val s = sim ?: return
        val c = s.bounds.center
        val fx = ((s.x - c.left) / c.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val fy = ((s.y - c.top) / c.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
        prefs.savePosition(fx, fy)
        listener.onMoved(fx, fy)
    }

    // ---------------------------------------------------------------- touch

    private fun touchHandler(v: MovementCharacterView, s: CharacterSimulation): View.OnTouchListener {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startCx = 0f; var startCy = 0f
        var dragging = false
        var tracker: VelocityTracker? = null

        val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (v.hitsStop(e)) { listener.onStopRequested(); return true }
                return false
            }
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                // Tap position relative to the character centre (fractions of its size): the upper part is the head (star ring).
                if (!v.showStop) { s.onTapAt((e.x - v.width / 2f) / v.width, (e.y - v.height / 2f) / v.height); reschedule() }
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean { s.onDoubleTap(); listener.onDoubleTap(); reschedule(); return true }
            override fun onLongPress(e: MotionEvent) {
                if (dragging) return
                v.showStop = true
                v.postDelayed({ v.showStop = false }, 4000)
                listener.onLongPress()
                showQuickMenu()
            }
        })

        return View.OnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; startCx = s.x; startCy = s.y; dragging = false
                    tracker?.recycle(); tracker = VelocityTracker.obtain(); tracker?.addMovement(ev)
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    val dx = ev.rawX - downX; val dy = ev.rawY - downY
                    if (!dragging && hypot(dx, dy) > slop) { dragging = true; s.onDragStart(); reschedule() }
                    if (dragging) s.onDragMove(startCx + dx, startCy + dy)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        dragging = false
                        tracker?.addMovement(ev); tracker?.computeCurrentVelocity(1000)
                        val vx = tracker?.xVelocity ?: 0f; val vy = tracker?.yVelocity ?: 0f
                        s.onDragEnd(vx, vy); reschedule(); savePosition()
                    }
                    tracker?.recycle(); tracker = null
                }
            }
            true
        }
    }

    private companion object { const val QUICK = "quick" }
}
