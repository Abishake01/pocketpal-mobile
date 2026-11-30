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
        try {
            val json = JSONObject(context.assets.open("characters/$id/manifest.json").bufferedReader().use { it.readText() })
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
                            val path = "characters/$id/${a.optString("path")}"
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
}
