package com.pocketpal

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import kotlin.math.hypot

/**
 * Owns the single overlay window. The window is exactly as large as the character (never
 * full-screen), is not focusable and uses FLAG_NOT_TOUCH_MODAL, so touches anywhere else go
 * straight to the app underneath. Position is stored as a fraction of the free area so it
 * survives rotation and different screen sizes, and is always clamped inside system insets.
 */
class OverlayWindowManager(
    private val context: Context,
    private val prefs: OverlayPrefs,
    private val listener: Listener,
) : OverlayController {
    interface Listener {
        fun onTap()
        fun onDoubleTap()
        fun onLongPress()
        fun onStopRequested()
        fun onMoved(xFraction: Float, yFraction: Float)
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private var view: CharacterView? = null
    private var params: WindowManager.LayoutParams? = null
    private var controller: CharacterAnimationController? = null
    private var config = OverlayConfig()
    private var snapAnimator: ValueAnimator? = null
    private var visible = true

    override val isShowing: Boolean get() = view != null

    private val sizePx: Int get() = (config.sizeDp * density).toInt()

    override fun show(cfg: OverlayConfig, startVisible: Boolean) {
        config = cfg
        if (view != null) { applyConfig(cfg); setVisible(startVisible); return }

        val v = CharacterView(context)
        val ctrl = CharacterAnimationController { v.invalidate() }
        v.controller = ctrl
        v.characterId = cfg.characterId
        v.alpha = cfg.opacity
        controller = ctrl
        view = v
        applyAnimationSettings()

        val p = WindowManager.LayoutParams(
            sizePx, sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        params = p
        placeFromPrefs()
        v.setOnTouchListener(touchHandler(v))
        wm.addView(v, p)
        setVisible(startVisible)
    }

    override fun applyConfig(cfg: OverlayConfig) {
        config = cfg
        val v = view ?: return
        v.characterId = cfg.characterId
        v.alpha = cfg.opacity
        params?.let { it.width = sizePx; it.height = sizePx }
        applyAnimationSettings()
        placeFromPrefs()
    }

    /** Re-clamp after rotation / insets / display-size change. */
    override fun relayout() = placeFromPrefs()

    override fun setVisible(show: Boolean) {
        visible = show
        val v = view ?: return
        v.visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
        if (show) controller?.start() else controller?.stop()
    }

    fun playHappy() = controller?.setState(PetState.HAPPY, 1800)

    override fun destroy() {
        snapAnimator?.cancel()
        controller?.release()
        controller = null
        view?.let { v ->
            v.removeCallbacks(null)
            try { wm.removeViewImmediate(v) } catch (_: IllegalArgumentException) { /* already gone */ }
        }
        view = null
        params = null
    }

    private fun applyAnimationSettings() {
        controller?.apply {
            reducedMotion = config.reducedMotion
            fps = if (config.batterySaver) 8 else 15
        }
    }

    // ---- geometry -------------------------------------------------------------------------

    /** Area (screen px) inside system bars and display cutouts where the window may sit. */
    private fun usableArea(): Rect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val m = wm.currentWindowMetrics
            val i = m.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            val b = m.bounds
            return Rect(i.left, i.top, b.width() - i.right, b.height() - i.bottom)
        }
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        val res = context.resources
        val id = res.getIdentifier("status_bar_height", "dimen", "android")
        val top = if (id > 0) res.getDimensionPixelSize(id) else 0
        return Rect(0, top, dm.widthPixels, dm.heightPixels)
    }

    private fun freeSize(a: Rect) = Pair(
        (a.width() - sizePx).coerceAtLeast(1),
        (a.height() - sizePx).coerceAtLeast(1),
    )

    private fun placeFromPrefs() {
        val p = params ?: return
        val a = usableArea()
        val (fw, fh) = freeSize(a)
        p.x = a.left + (prefs.posX * fw).toInt()
        p.y = a.top + (prefs.posY * fh).toInt()
        commit()
    }

    private fun commit() {
        val v = view ?: return
        val p = params ?: return
        try { wm.updateViewLayout(v, p) } catch (_: IllegalArgumentException) { /* detached */ }
    }

    private fun savePositionFromParams() {
        val p = params ?: return
        val a = usableArea()
        val (fw, fh) = freeSize(a)
        val fx = ((p.x - a.left).toFloat() / fw).coerceIn(0f, 1f)
        val fy = ((p.y - a.top).toFloat() / fh).coerceIn(0f, 1f)
        prefs.savePosition(fx, fy)
        listener.onMoved(fx, fy)
    }

    // ---- touch ----------------------------------------------------------------------------

    private fun touchHandler(v: CharacterView): android.view.View.OnTouchListener {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        var dragging = false

        val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (v.hitsStopBadge(e)) { listener.onStopRequested(); return true }
                return false
            }
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!v.showStop) { playHappy(); listener.onTap() }
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean { listener.onDoubleTap(); return true }
            override fun onLongPress(e: MotionEvent) {
                if (dragging) return
                v.showStop = true
                v.postDelayed({ v.showStop = false }, 4000)
                listener.onLongPress()
            }
        })

        return android.view.View.OnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            val p = params ?: return@OnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downX = ev.rawX; downY = ev.rawY; startX = p.x; startY = p.y; dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX; val dy = ev.rawY - downY
                    if (!dragging && hypot(dx, dy) > slop) {
                        dragging = true
                        controller?.setState(PetState.DRAGGING)
                    }
                    if (dragging) {
                        val a = usableArea()
                        p.x = (startX + dx).toInt().coerceIn(a.left, (a.right - sizePx).coerceAtLeast(a.left))
                        p.y = (startY + dy).toInt().coerceIn(a.top, (a.bottom - sizePx).coerceAtLeast(a.top))
                        commit()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    dragging = false
                    controller?.setState(PetState.IDLE)
                    finishDrag()
                }
            }
            true
        }
    }

    private fun finishDrag() {
        val p = params ?: return
        if (!config.snapToEdge) { savePositionFromParams(); return }
        val a = usableArea()
        val targetX = if (p.x + sizePx / 2 < (a.left + a.right) / 2) a.left else a.right - sizePx
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(p.x, targetX).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener { p.x = it.animatedValue as Int; commit() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) = savePositionFromParams()
            })
            start()
        }
    }
}
