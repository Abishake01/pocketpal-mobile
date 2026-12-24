package com.pocketpal

import android.content.Context
import com.pocketpal.character.Capability
import com.pocketpal.character.CharacterCatalog
import org.json.JSONObject

/**
 * Developer-supplied characters. The host app puts a folder per character under its Android assets:
 *   assets/pocketpal/characters/<id>/manifest.json + images
 * (the `pocketpal-companion add-character` CLI and the Expo config plugin create this). Built-in characters live in this library's
 * own assets under `characters/<id>`.
 */
object CustomCharacters {
    const val ROOT = "pocketpal/characters"

    class Def(
        val id: String, val name: String, val caps: Set<Capability>, val manifest: JSONObject,
        val handX: Float, val handY: Float, val feetY: Float,
    )

    private val defs = HashMap<String, Def>()
    fun get(id: String): Def? = synchronized(defs) { defs[id] }
    fun all(): List<Def> = synchronized(defs) { defs.values.sortedBy { it.id } }

    /** Scans the host app's assets and registers every valid character. Safe to call repeatedly. */
    fun loadAll(context: Context): List<String> {
        val problems = ArrayList<String>()
        val ids = try { context.assets.list(ROOT)?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }
        for (id in ids) {
            try {
                val json = JSONObject(context.assets.open("$ROOT/$id/manifest.json").bufferedReader().use { it.readText() })
                val caps = HashSet<Capability>()
                val arr = json.optJSONArray("capabilities")
                if (arr != null) for (i in 0 until arr.length()) {
                    val c = Capability.parse(arr.getString(i))
                    if (c != null) caps.add(c) else problems.add("$id: unknown capability ${arr.getString(i)}")
                }
                if (caps.isEmpty()) caps.addAll(listOf(Capability.CAN_JUMP, Capability.CAN_WALK, Capability.CAN_SLEEP, Capability.CAN_SHOW_REMINDERS))
                val hand = json.optJSONObject("hand"); val feet = json.optJSONObject("feet")
                val def = Def(id, json.optString("displayName", id), caps, json,
                    hand?.optDouble("x", 0.14)?.toFloat() ?: 0.14f, hand?.optDouble("y", -0.22)?.toFloat() ?: -0.22f,
                    feet?.optDouble("y", 0.45)?.toFloat() ?: 0.45f)
                synchronized(defs) { defs[id] = def }
                CharacterCatalog.registerCustom(id, caps)
            } catch (e: Exception) {
                problems.add("$id: ${e.message}")
            }
        }
        return problems
    }
}
