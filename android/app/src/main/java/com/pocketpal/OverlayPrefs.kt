package com.pocketpal

import android.content.Context
import android.content.SharedPreferences

/**
 * Native-side persisted overlay state. Read by FloatingPetService even when the React Native
 * JS runtime is not running (service restart, boot), so it must never depend on JS.
 */
data class OverlayConfig(
    val characterId: String = "cat",
    val sizeDp: Int = 96,
    val opacity: Float = 1f,
    val displayMode: String = "bubble",
    val snapToEdge: Boolean = true,
    val reducedMotion: Boolean = false,
    val batterySaver: Boolean = false,
)

class OverlayPrefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("pocketpal_overlay", Context.MODE_PRIVATE)

    /** True from the moment the user turns the companion on until they explicitly stop it. */
    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** Position as a fraction (0..1) of the free movement area, so it survives rotation / other screens. */
    var posX: Float
        get() = sp.getFloat("posX", 1f)
        set(v) = sp.edit().putFloat("posX", v).apply()
    var posY: Float
        get() = sp.getFloat("posY", 0.6f)
        set(v) = sp.edit().putFloat("posY", v).apply()

    fun savePosition(x: Float, y: Float) {
        sp.edit().putFloat("posX", x.coerceIn(0f, 1f)).putFloat("posY", y.coerceIn(0f, 1f)).apply()
    }

    fun loadConfig(): OverlayConfig = OverlayConfig(
        characterId = sp.getString("characterId", "cat") ?: "cat",
        sizeDp = sp.getInt("sizeDp", 96),
        opacity = sp.getFloat("opacity", 1f),
        displayMode = sp.getString("displayMode", "bubble") ?: "bubble",
        snapToEdge = sp.getBoolean("snapToEdge", true),
        reducedMotion = sp.getBoolean("reducedMotion", false),
        batterySaver = sp.getBoolean("batterySaver", false),
    )

    fun saveConfig(c: OverlayConfig) {
        sp.edit()
            .putString("characterId", c.characterId)
            .putInt("sizeDp", c.sizeDp.coerceIn(48, 256))
            .putFloat("opacity", c.opacity.coerceIn(0.2f, 1f))
            .putString("displayMode", c.displayMode)
            .putBoolean("snapToEdge", c.snapToEdge)
            .putBoolean("reducedMotion", c.reducedMotion)
            .putBoolean("batterySaver", c.batterySaver)
            .apply()
    }
}
