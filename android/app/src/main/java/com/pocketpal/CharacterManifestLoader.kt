package com.pocketpal

import android.content.Context
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.WritableMap
import com.pocketpal.character.CharState
import com.pocketpal.character.Capability
import org.json.JSONObject

/**
 * Reads assets/characters/<id>/manifest.json and validates it BEFORE the character is activated. It reports exactly what is
 * real: animations whose source is "file" are checked on disk; "procedural" ones are reported as placeholders so the UI never
 * claims production sprite assets exist. Missing/invalid entries fall back to the renderer's procedural pose for that state.
 */
object CharacterManifestLoader {
    fun report(context: Context, id: String): WritableMap {
        val out = Arguments.createMap()
        out.putString("id", id)
        val errors = Arguments.createArray(); val missing = Arguments.createArray()
        var procedural = 0; var files = 0; var total = 0
        CustomCharacters.loadAll(context)
        val custom = CustomCharacters.get(id) != null
        val root = if (custom) "${CustomCharacters.ROOT}/$id" else "characters/$id"
        out.putBoolean("custom", custom)
        if (custom) return reportCustom(context, id, root, out)
        try {
            val json = JSONObject(context.assets.open("$root/manifest.json").bufferedReader().use { it.readText() })
            out.putString("displayName", json.optString("displayName", id))
            out.putString("assetStatus", json.optString("assetStatus", "unknown"))
            val caps = json.optJSONArray("capabilities")
            if (caps == null) errors.pushString("manifest has no capabilities") else for (i in 0 until caps.length()) {
                if (runCatching { Capability.valueOf(caps.getString(i)) }.isFailure) errors.pushString("unknown capability ${caps.getString(i)}")
            }
            val anims = json.optJSONObject("animations")
            val seen = HashSet<String>()
            if (anims == null) errors.pushString("manifest has no animations") else {
                val keys = anims.keys()
                while (keys.hasNext()) {
                    val name = keys.next(); val a = anims.getJSONObject(name); total++
                    val st = a.optString("state")
                    if (runCatching { CharState.valueOf(st) }.isFailure) errors.pushString("$name: unknown state '$st'") else seen.add(st)
                    when (a.optString("source")) {
                        "procedural" -> procedural++
                        "file" -> {
                            files++
                            val path = "$root/${a.optString("path")}"
                            val ok = runCatching { context.assets.open(path).close() }.isSuccess
                            if (!ok) missing.pushString("$name ($path)")
                        }
                        else -> errors.pushString("$name: invalid source")
                    }
                }
                for (s in CharState.values()) if (s.name !in seen) missing.pushString("state ${s.name}: no animation entry (procedural fallback)")
            }
        } catch (e: Exception) {
            errors.pushString("cannot load manifest: ${e.message}")
        }
        out.putInt("animationCount", total); out.putInt("proceduralCount", procedural); out.putInt("fileAssetCount", files)
        out.putArray("errors", errors); out.putArray("missing", missing)
        out.putBoolean("valid", errors.size() == 0)
        return out
    }

    /** Custom characters: image / frames format. Reports honestly which states have their own art and which use transforms. */
    private fun reportCustom(context: Context, id: String, root: String, out: WritableMap): WritableMap {
        val errors = Arguments.createArray(); val missing = Arguments.createArray()
        var withFrames = 0; var total = 0
        try {
            val json = CustomCharacters.get(id)!!.manifest
            out.putString("displayName", json.optString("displayName", id))
            fun exists(f: String) = runCatching { context.assets.open("$root/$f").close() }.isSuccess
            val single = json.optString("image")
            if (single.isNotEmpty() && !exists(single)) errors.pushString("image '$single' not found")
            val anims = json.optJSONObject("animations")
            val have = HashSet<String>()
            if (anims != null) {
                val keys = anims.keys()
                while (keys.hasNext()) {
                    val k = keys.next(); total++
                    val fr = anims.getJSONObject(k).optJSONArray("frames")
                    if (fr == null || fr.length() == 0) { errors.pushString("$k: no frames"); continue }
                    withFrames++; have.add(k)
                    for (i in 0 until fr.length()) if (!exists(fr.getString(i))) missing.pushString("$k (${fr.getString(i)})")
                }
            }
            if (single.isEmpty() && !have.contains("idle")) errors.pushString("provide either \"image\" or an \"idle\" animation")
            val usesFallback = CharState.values().count { s -> !have.contains(customKey(s)) }
            out.putString("assetStatus", if (withFrames == 0) "single-image (motion is transform-animated, not separate artwork)"
                else "$withFrames dedicated animations; $usesFallback states reuse idle/transform fallback")
        } catch (e: Exception) { errors.pushString("cannot read manifest: ${e.message}") }
        out.putInt("animationCount", total); out.putInt("proceduralCount", 0); out.putInt("fileAssetCount", withFrames)
        out.putArray("errors", errors); out.putArray("missing", missing)
        out.putBoolean("valid", errors.size() == 0)
        return out
    }

    private fun customKey(s: CharState) = s.name.lowercase().let {
        when (s) { CharState.WEB_SWING_LEFT -> "swing_left"; CharState.WEB_SWING_RIGHT -> "swing_right"; CharState.SUPERHERO_LANDING -> "landing"
            CharState.DRINKING_WATER -> "drinking_water"; else -> it }
    }
}
