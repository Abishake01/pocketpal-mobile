package com.pocketpal

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.pocketpal.character.Box

class BubbleAction(val id: String, val label: String)

/**
 * A small speech bubble in its own overlay window (NOT_FOCUSABLE, NOT_TOUCH_MODAL: only the bubble itself takes touches). It follows the
 * character, picks above/below so it stays inside the usable screen area, and offers action buttons (Done / Snooze / Dismiss ...).
 */
class SpeechBubble(private val context: Context, private val wm: WindowManager, private val onAction: (String) -> Unit) {
    private val density = context.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var hideRunnable: Runnable? = null
    var isVisible = false; private set
    var hasActions = false; private set

    private fun dp(v: Int) = (v * density).toInt()

    fun show(text: String, actions: List<BubbleAction>, autoHideMs: Long = 0L) {
        hide()
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(10)); elevation = dp(6).toFloat()
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(18).toFloat(); setStroke(dp(1), Color.parseColor("#D5E6F5")) }
            contentDescription = text
        }
        box.addView(TextView(context).apply { this.text = text; setTextColor(Color.parseColor("#12263A")); textSize = 14.5f; maxWidth = dp(250) })
        for (chunk in actions.chunked(3)) { // up to 3 buttons per row so long menus stay inside the screen
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
            for (a in chunk) row.addView(TextView(context).apply {
                this.text = a.label; textSize = 12.5f; setTextColor(Color.parseColor("#0B5FA5")); gravity = Gravity.CENTER; minHeight = dp(40)
                setPadding(dp(10), 0, dp(10), 0); isClickable = true; isFocusable = true; contentDescription = a.label
                background = GradientDrawable().apply { setColor(Color.parseColor("#E3F2FD")); cornerRadius = dp(20).toFloat() }
                setOnClickListener { onAction(a.id) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) })
            box.addView(row)
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = -10000; y = -10000 }
        try { wm.addView(box, p) } catch (_: Exception) { return }
        root = box; params = p; isVisible = true; hasActions = actions.isNotEmpty()
        box.alpha = 0f; box.scaleX = 0.9f; box.scaleY = 0.9f; box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start() // smooth entry
        if (autoHideMs > 0) { hideRunnable = Runnable { hide() }; handler.postDelayed(hideRunnable!!, autoHideMs) }
    }

    /** Keep the bubble beside the character, inside [usable]. Called whenever the character moves. */
    fun reposition(cx: Float, cy: Float, charSize: Float, usable: Box) {
        val v = root ?: return; val p = params ?: return
        v.measure(View.MeasureSpec.makeMeasureSpec((usable.width - dp(16)).toInt(), View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
        val bw = v.measuredWidth; val bh = v.measuredHeight; val m = dp(8)
        val x = (cx - bw / 2f).coerceIn(usable.left + m, maxOf(usable.left + m, usable.right - bw - m)).toInt()
        val below = cy < (usable.top + usable.bottom) / 2f
        val rawY = if (below) cy + charSize * 0.55f else cy - charSize * 0.55f - bh
        val y = rawY.coerceIn(usable.top + m, maxOf(usable.top + m, usable.bottom - bh - m)).toInt()
        if (p.x != x || p.y != y) { p.x = x; p.y = y; try { wm.updateViewLayout(v, p) } catch (_: IllegalArgumentException) {} }
    }

    fun hide() {
        hideRunnable?.let { handler.removeCallbacks(it) }; hideRunnable = null
        root?.let { v -> v.animate().cancel(); try { wm.removeViewImmediate(v) } catch (_: IllegalArgumentException) {} }
        root = null; params = null; isVisible = false; hasActions = false
    }
}

/** Short offline lines for taps and hellos (the full personality sets live in JS for reminder messages). */
object Greetings {
    private val hello = mapOf(
        "superhero" to listOf("Hi!", "Hey, buddy!", "Hello there!", "Hi! Need anything?"),
        "friendly" to listOf("Hi!", "Hello!", "Hi there!", "Hey you!"),
    )
    private val tap = mapOf(
        "superhero" to listOf("Your friendly neighborhood companion is here.", "Small steps make great heroes.", "Need anything, partner?", "Hang in there. I'm right here!"),
        "friendly" to listOf("Hi there!", "I'm happy to see you.", "Hello!", "Boop!"),
    )
    private var last = ""
    private fun pick(l: List<String>): String { val o = l.filter { it != last }.ifEmpty { l }; return o.random().also { last = it } }
    /** Marvel heroes say hi in their own voice. */
    private val heroHello = mapOf(
        "hulk" to listOf("HULK SAY HI!", "HULK HERE!", "GRRR... hi."), "thor" to listOf("Greetings, friend!", "The storm is here!"),
        "ironman" to listOf("Suit's online. Hi!", "Nice landing, right?"), "captainamerica" to listOf("Reporting in!", "Ready when you are."),
    )
    fun hello(character: String) = pick(heroHello[character] ?: hello[if (character == "spiderman") "superhero" else "friendly"]!!)
    fun tap(character: String) = pick(heroHello[character] ?: tap[if (character == "spiderman") "superhero" else "friendly"]!!)
}
