package com.pocketpal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import com.pocketpal.character.Box
import com.pocketpal.character.CharacterCatalog
import com.pocketpal.character.CharacterSimulation
import com.pocketpal.character.Frequency
import com.pocketpal.character.MovementSettings
import com.pocketpal.character.ScreenBoundaryManager

/**
 * In-app live preview. Runs the SAME simulation and renderer as the floating overlay inside this view's bounds, so users
 * can try swinging, hanging, crawling and jumping before enabling the overlay. Autonomous movement is off: it only plays
 * what the preview buttons ask for. Loop runs only while attached and visible.
 */
class CompanionPreviewView(context: Context) : View(context) {
    var characterId = "spiderman"; set(v) { if (field != v) { field = v; rebuild() } }
    var webColor = 0xFF2257B8.toInt()
    var movementSpeed = 1f; set(v) { field = v; push() }
    var swingSpeed = 1f; set(v) { field = v; push() }
    var webLength = 0.55f; set(v) { field = v; push() }
    var hangingDepth = 0.25f; set(v) { field = v; push() }
    var reducedMotion = false; set(v) { field = v; push() }
    var sizeDp = 64; set(v) { if (field != v) { field = v; rebuild() } }
    /** Display mode string (patrol, free_roaming, floating, ...) and autonomy frequency (calm/normal/active/manual). */
    var mode = "floating"; set(v) { field = v; sim?.setMode(com.pocketpal.character.CharacterCatalog.modeFromString(v)); start() }
    var frequency = "manual"; set(v) { field = v; push() }
    var gestures = true; set(v) { field = v; sim?.gesturesMove = v }

    private val density = resources.displayMetrics.density
    private var renderer: CharRenderer = CharacterRenderer()
    private val webPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val effects = EffectsPainter()
    private var sim: CharacterSimulation? = null
    private var running = false
    private var last = 0L

    private val cb = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            val s = sim ?: return
            if (!running) return
            val dt = if (last == 0L) 1f / 60f else (t - last) / 1e9f
            last = t
            s.step(dt); invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); rebuild() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); start() }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

    private fun rebuild() {
        if (width == 0 || height == 0) return
        val size = sizeDp * density
        val b = ScreenBoundaryManager(Box(0f, 0f, width.toFloat(), height.toFloat()), size)
        CustomCharacters.loadAll(context)
        renderer.release(); renderer = RendererFactory.create(context, characterId)
        val s = CharacterSimulation(CharacterCatalog.capabilities(characterId), b, settings(), System.nanoTime())
        CustomCharacters.get(characterId)?.let { s.handX = it.handX; s.handY = it.handY; s.feetY = it.feetY }
        s.persona = characterId
        s.physics.rest(b.center.left + b.center.width * 0.5f, b.center.bottom)
        s.surface = com.pocketpal.character.Surface.FLOOR
        s.gesturesMove = gestures
        sim = s; s.setMode(com.pocketpal.character.CharacterCatalog.modeFromString(mode)); invalidate(); start()
    }

    private fun settings() = MovementSettings(frequency = com.pocketpal.character.CharacterCatalog.frequencyFromString(frequency), density = density, movementSpeed = movementSpeed,
        swingSpeed = swingSpeed, webLength = webLength, hangingDepth = hangingDepth, reducedMotion = reducedMotion)

    private fun push() {
        val s = sim ?: return
        s.settings.movementSpeed = movementSpeed; s.settings.swingSpeed = swingSpeed
        s.settings.webLength = webLength; s.settings.hangingDepth = hangingDepth; s.settings.reducedMotion = reducedMotion
        s.settings.frequency = com.pocketpal.character.CharacterCatalog.frequencyFromString(frequency)
        s.applySettings()
    }

    fun play(name: String): Boolean { val ok = sim?.playDemo(name) ?: false; if (ok) start(); return ok }
    fun tap() { sim?.onTap(); start() }

    private fun start() { if (running || sim == null) return; running = true; last = 0L; Choreographer.getInstance().postFrameCallback(cb) }
    private fun stop() { running = false; Choreographer.getInstance().removeFrameCallback(cb) }

    override fun onDraw(canvas: Canvas) {
        val s = sim ?: return
        val size = s.bounds.size
        WebRenderingView.drawWeb(canvas, s, webColor, density, webPaint)
        canvas.save(); canvas.translate(s.x - size / 2f, s.y - size / 2f)
        renderer.draw(canvas, size, s, SystemClock.uptimeMillis() / 1000f)
        canvas.restore()
        effects.draw(canvas, s) // powers: arrows, bolts, shockwaves, portals...
    }

    /** Tap the preview: head = dizzy star ring, body = tickle. Position is relative to the character centre as a fraction of its size. */
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        val s = sim ?: return false
        if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            val dx = e.x - s.x; val dy = e.y - s.y
            return Math.hypot(dx.toDouble(), dy.toDouble()) < s.bounds.size * 0.65
        }
        if (e.actionMasked == android.view.MotionEvent.ACTION_UP) {
            s.onTapAt((e.x - s.x) / s.bounds.size, (e.y - s.y) / s.bounds.size); start(); performClick(); return true
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
