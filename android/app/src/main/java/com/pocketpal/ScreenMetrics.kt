package com.pocketpal

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowInsets
import android.view.WindowManager
import com.pocketpal.character.Box

object ScreenMetrics {
    /** Screen area (px, screen coordinates) inside system bars and display cutouts. */
    fun usableArea(context: Context, wm: WindowManager): Box {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val m = wm.currentWindowMetrics
            val i = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val b = m.bounds
            return Box(i.left.toFloat(), i.top.toFloat(), (b.width() - i.right).toFloat(), (b.height() - i.bottom).toFloat())
        }
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        val res = context.resources
        val id = res.getIdentifier("status_bar_height", "dimen", "android")
        val top = if (id > 0) res.getDimensionPixelSize(id) else 0
        return Box(0f, top.toFloat(), dm.widthPixels.toFloat(), dm.heightPixels.toFloat())
    }
}
