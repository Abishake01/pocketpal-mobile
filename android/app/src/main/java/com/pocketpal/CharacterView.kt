package com.pocketpal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Draws the companion procedurally on a fully transparent canvas (no container, no background
 * bitmap). Phase 2 proof-of-concept art; the Phase 3 animation engine replaces the drawing with
 * config-driven sprite/Lottie assets behind the same view contract.
 */
class CharacterView(context: Context) : View(context) {

    var characterId: String = "cat"
        set(v) { field = v; invalidate() }
    var controller: CharacterAnimationController? = null
    var showStop: Boolean = false
        set(v) { field = v; invalidate() }

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#2B2B3A") }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2B2B3A") }
    private val path = Path()
    private val oval = RectF()

    private data class Look(val body: Int, val accent: Int, val ears: String)

    private fun look(): Look = when (characterId) {
        "panda" -> Look(Color.WHITE, Color.parseColor("#2B2B3A"), "round")
        "penguin" -> Look(Color.parseColor("#3C4A63"), Color.parseColor("#FFB347"), "none")
        "dragon" -> Look(Color.parseColor("#7BD389"), Color.parseColor("#FF8FA3"), "horns")
        "robot" -> Look(Color.parseColor("#B8C7D9"), Color.parseColor("#4BA3E3"), "antenna")
        "bunny" -> Look(Color.parseColor("#FFE3EC"), Color.parseColor("#FFB4C8"), "long")
        "dino" -> Look(Color.parseColor("#9ED36A"), Color.parseColor("#F4B942"), "spikes")
        "astronaut" -> Look(Color.parseColor("#F4F6FA"), Color.parseColor("#4BA3E3"), "helmet")
        else -> Look(Color.parseColor("#FFC98B"), Color.parseColor("#FFB4A2"), "pointy")
    }

    override fun onDraw(canvas: Canvas) {
        val c = controller
        val t = c?.timeMs ?: 0L
        val state = c?.state ?: PetState.IDLE
        val w = width.toFloat()
        val h = height.toFloat()
        val look = look()
        line.strokeWidth = w * 0.035f

        // Pose: gentle breathing; hop when happy; squash when dragged.
        var bob = (sin(t / 450.0 * PI) * w * 0.012).toFloat()
        var squash = 1f
        if (state == PetState.HAPPY && c != null) {
            bob = -abs(sin((c.stateElapsedMs / 260.0) * PI)).toFloat() * w * 0.14f
        } else if (state == PetState.DRAGGING) {
            squash = 1.06f
            bob = 0f
        }

        val cx = w / 2f
        val cy = h * 0.56f + bob
        val r = w * 0.34f

        // Ears / extras behind head
        fill.color = if (look.ears == "round") look.accent else look.body
        when (look.ears) {
            "pointy" -> { tri(canvas, cx - r * 0.75f, cy - r * 0.55f, r * 0.55f, look.body); tri(canvas, cx + r * 0.75f, cy - r * 0.55f, r * 0.55f, look.body) }
            "round" -> { canvas.drawCircle(cx - r * 0.7f, cy - r * 0.8f, r * 0.3f, fill); canvas.drawCircle(cx + r * 0.7f, cy - r * 0.8f, r * 0.3f, fill) }
            "long" -> { oval.set(cx - r * 0.75f, cy - r * 1.7f, cx - r * 0.25f, cy - r * 0.5f); canvas.drawOval(oval, fill); oval.set(cx + r * 0.25f, cy - r * 1.7f, cx + r * 0.75f, cy - r * 0.5f); canvas.drawOval(oval, fill) }
            "horns" -> { fill.color = look.accent; tri(canvas, cx - r * 0.5f, cy - r * 0.8f, r * 0.35f, look.accent); tri(canvas, cx + r * 0.5f, cy - r * 0.8f, r * 0.35f, look.accent) }
            "spikes" -> { fill.color = look.accent; for (i in -1..1) tri(canvas, cx + i * r * 0.45f, cy - r * 1.0f, r * 0.25f, look.accent) }
            "antenna" -> { canvas.drawLine(cx, cy - r, cx, cy - r * 1.4f, line); fill.color = look.accent; canvas.drawCircle(cx, cy - r * 1.45f, r * 0.12f, fill) }
        }

        // Head/body
        fill.color = look.body
        oval.set(cx - r * squash, cy - r / squash, cx + r * squash, cy + r)
        canvas.drawOval(oval, fill)
        if (look.ears == "helmet") {
            line.strokeWidth = w * 0.05f
            line.color = look.accent
            canvas.drawOval(oval, line)
            line.color = Color.parseColor("#2B2B3A")
            line.strokeWidth = w * 0.035f
        }

        // Face
        val eyeY = cy - r * 0.1f
        val dx = r * 0.42f
        val blink = (t % 3200L) < 130L
        when {
            state == PetState.SLEEPING || blink -> {
                for (s in intArrayOf(-1, 1)) canvas.drawLine(cx + s * dx - r * 0.14f, eyeY, cx + s * dx + r * 0.14f, eyeY, line)
            }
            state == PetState.HAPPY -> {
                for (s in intArrayOf(-1, 1)) {
                    path.reset()
                    path.moveTo(cx + s * dx - r * 0.15f, eyeY + r * 0.08f)
                    path.lineTo(cx + s * dx, eyeY - r * 0.1f)
                    path.lineTo(cx + s * dx + r * 0.15f, eyeY + r * 0.08f)
                    canvas.drawPath(path, line)
                }
            }
            else -> {
                val er = if (state == PetState.DRAGGING) r * 0.16f else r * 0.11f
                canvas.drawCircle(cx - dx, eyeY, er, ink); canvas.drawCircle(cx + dx, eyeY, er, ink)
            }
        }
        // Mouth
        path.reset()
        val my = cy + r * 0.32f
        if (state == PetState.DRAGGING) {
            oval.set(cx - r * 0.08f, my - r * 0.06f, cx + r * 0.08f, my + r * 0.12f); canvas.drawOval(oval, ink)
        } else {
            val smile = if (state == PetState.HAPPY) 0.22f else 0.1f
            path.moveTo(cx - r * 0.22f, my); path.quadTo(cx, my + r * smile * 2f, cx + r * 0.22f, my)
            canvas.drawPath(path, line)
        }
        // Cheeks
        fill.color = Color.argb(110, 255, 140, 160)
        canvas.drawCircle(cx - r * 0.62f, cy + r * 0.2f, r * 0.13f, fill); canvas.drawCircle(cx + r * 0.62f, cy + r * 0.2f, r * 0.13f, fill)

        if (state == PetState.SLEEPING) {
            ink.textSize = w * 0.2f
            canvas.drawText("z", cx + r * 0.9f, cy - r * 0.9f, ink)
        }

        if (showStop) drawStopBadge(canvas)
    }

    private fun tri(canvas: Canvas, x: Float, y: Float, s: Float, color: Int) {
        fill.color = color
        path.reset(); path.moveTo(x - s, y + s); path.lineTo(x, y - s); path.lineTo(x + s, y + s); path.close()
        canvas.drawPath(path, fill)
    }

    private fun badgeRect() = RectF(width - 30 * density, 0f, width.toFloat(), 30 * density)

    private fun drawStopBadge(canvas: Canvas) {
        val b = badgeRect()
        fill.color = Color.parseColor("#E5605A")
        canvas.drawCircle(b.centerX(), b.centerY(), 13 * density, fill)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2.2f * density; strokeCap = Paint.Cap.ROUND }
        val d = 5 * density
        canvas.drawLine(b.centerX() - d, b.centerY() - d, b.centerX() + d, b.centerY() + d, p)
        canvas.drawLine(b.centerX() + d, b.centerY() - d, b.centerX() - d, b.centerY() + d, p)
    }

    /** True if [e] lands on the visible stop badge. */
    fun hitsStopBadge(e: MotionEvent): Boolean = showStop && badgeRect().contains(e.x, e.y)
}
