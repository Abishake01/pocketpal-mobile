package com.pocketpal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.pocketpal.character.CharState
import com.pocketpal.character.CharacterSimulation
import kotlin.math.abs
import kotlin.math.sin

/**
 * Draws a developer-supplied character from images. Per animation it uses `frames` (a sequence played at `fps`); animations
 * with no frames fall back to `idle`, and if only a single `image` is supplied it is used for everything. In that case motion
 * comes from simple transforms (bob, tilt, squash) on the image, NOT from different artwork — the manifest report says so.
 * Source art should face RIGHT; the renderer mirrors it when the character faces left.
 */
class SpriteRenderer(private val context: Context, private val def: CustomCharacters.Def) : CharRenderer {
    private class Anim(val frames: List<String>, val fps: Float, val loop: Boolean)

    private val base = "${CustomCharacters.ROOT}/${def.id}"
    private val anims = HashMap<String, Anim>()
    private val cache = HashMap<String, Bitmap?>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private var single: String? = null
    /** Share of the window the image fills (0.9 default; pre-rendered hero frames use 1.0 because their padding is built in). */
    private val fit: Float = def.manifest.optDouble("fit", 0.9).toFloat()

    init {
        val m = def.manifest
        single = m.optString("image").takeIf { it.isNotEmpty() }
        val a = m.optJSONObject("animations")
        if (a != null) {
            val keys = a.keys()
            while (keys.hasNext()) {
                val k = keys.next(); val o = a.getJSONObject(k)
                val fr = o.optJSONArray("frames")
                val list = ArrayList<String>()
                if (fr != null) for (i in 0 until fr.length()) list.add(fr.getString(i))
                if (list.isNotEmpty()) anims[k] = Anim(list, o.optDouble("fps", 8.0).toFloat(), o.optBoolean("loop", true))
            }
        }
    }

    private fun keyFor(s: CharState) = when (s) {
        CharState.IDLE -> "idle"; CharState.WEB_SWING_LEFT -> "swing_left"; CharState.WEB_SWING_RIGHT -> "swing_right"
        CharState.WEB_SHOOT -> "web_shoot"; CharState.WEB_PULL -> "web_pull"; CharState.HANG_UPSIDE_DOWN -> "hang_upside_down"
        CharState.HANG_IDLE -> "hang_idle"; CharState.WALL_CRAWL_UP -> "wall_crawl_up"; CharState.WALL_CRAWL_DOWN -> "wall_crawl_down"
        CharState.CEILING_CRAWL -> "ceiling_crawl"; CharState.JUMP -> "jump"; CharState.FALL -> "fall"
        CharState.SUPERHERO_LANDING -> "landing"; CharState.SITTING -> "sitting"; CharState.SLEEPING -> "sleeping"
        CharState.WAVING -> "waving"; CharState.HAPPY -> "happy"; CharState.DRINKING_WATER -> "drinking_water"
        CharState.STRETCHING -> "stretching"; CharState.TIRED -> "tired"; CharState.THINKING -> "thinking"; CharState.CELEBRATING -> "celebrating"
        CharState.WALK -> "walk"; CharState.SAD -> "sad"; CharState.ANGRY -> "angry"; CharState.CUTE -> "cute"; CharState.SURPRISED -> "surprised"
        CharState.LAUGHING -> "laughing"; CharState.WINK -> "wink"; CharState.DIZZY -> "dizzy"; CharState.SCARED -> "scared"
        CharState.FLY -> "fly"; CharState.SHOOT -> "shoot"; CharState.THROW -> "throw"; CharState.FIGHT -> "fight"; CharState.SMASH -> "smash"; CharState.CAST -> "cast"; CharState.SHRINK -> "shrink"
        CharState.POWER -> "power"; CharState.RUN -> "run"
    }

    private fun bitmap(file: String): Bitmap? = cache.getOrPut(file) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open("$base/$file").use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2 // keep memory small
            context.assets.open("$base/$file").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        } catch (_: Exception) { null }
    }

    /** Returns the bitmap to show and whether it came from a dedicated animation for this state. */
    private fun pick(s: CharState, t: Float): Pair<Bitmap?, Boolean> {
        val own = anims[keyFor(s)]
        // characters without their own signature / sprint art borrow the closest animation
        val near = when (s) { CharState.POWER -> anims["celebrating"]; CharState.RUN -> anims["walk"]; else -> null }
        val a = own ?: near ?: anims["idle"]
        if (a != null) {
            val n = a.frames.size
            val i = if (n == 1) 0 else if (a.loop) ((t * a.fps).toInt() % n) else minOf(n - 1, (t * a.fps).toInt() % (n * 4))
            return bitmap(a.frames[i]) to (own != null || near != null)
        }
        return single?.let { bitmap(it) } to false
    }

    override fun draw(c: Canvas, w: Float, sim: CharacterSimulation, t: Float) {
        val sm = sim.sm
        val (bmp, dedicated) = pick(sm.current, t)
        if (bmp == null || sim.scale <= 0.01f) return
        var bob = 0f; var tilt = 0f; var sx = 1f; var sy = 1f
        if (!dedicated) when (sm.current) {
            CharState.SLEEPING -> { tilt = 12f; bob = 0.04f }
            CharState.WAVING -> tilt = sin(t * 12f) * 8f
            CharState.HAPPY, CharState.CELEBRATING -> bob = -abs(sin(t * 7f)) * 0.07f
            CharState.JUMP -> { sy = 1.1f; sx = 0.92f }
            CharState.FALL -> tilt = 10f
            CharState.SUPERHERO_LANDING -> { sy = 0.8f; sx = 1.12f; bob = 0.08f }
            CharState.TIRED -> { tilt = 9f; bob = 0.04f }
            CharState.DRINKING_WATER -> tilt = -8f + sin(t * 3f) * 3f
            CharState.WALL_CRAWL_UP, CharState.WALL_CRAWL_DOWN, CharState.CEILING_CRAWL -> bob = abs(sin(t * 9f)) * 0.02f
            else -> bob = sin(t * 2.2f) * 0.012f
        }
        c.save()
        if (sim.scale != 1f) { c.translate(w / 2f, w * 0.93f); c.scale(sim.scale, sim.scale); c.translate(-w / 2f, -w * 0.93f) } // shrink / grow around the feet
        c.translate(w / 2f, w / 2f)
        c.rotate(sim.rotation)
        c.scale(sim.facing.toFloat(), 1f)
        c.translate(0f, bob * w); c.rotate(tilt); c.scale(sx, sy)
        // Fit the image inside 90% of the box, preserving its aspect ratio.
        val k = minOf(w * fit / bmp.width, w * fit / bmp.height)
        val hw = bmp.width * k / 2f; val hh = bmp.height * k / 2f
        dst.set(-hw, -hh, hw, hh)
        c.drawBitmap(bmp, null, dst, paint)
        c.restore()
    }

    override fun release() { cache.clear() }
}

object RendererFactory {
    fun create(context: Context, id: String): CharRenderer {
        val def = CustomCharacters.get(id)
        return when {
            def != null -> SpriteRenderer(context, def)
            id == "spiderman" -> CharacterRenderer()
            else -> KawaiiRenderer(id) // the eight built-in animals
        }
    }
}
