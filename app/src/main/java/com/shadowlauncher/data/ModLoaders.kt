package com.shadowlauncher.data

import org.json.JSONArray
import org.json.JSONObject

data class LoaderInstaller(val version: String, val url: String)

/** Resolves loader metadata from the loaders' own official endpoints. Returns null when a MC version is unsupported. */
object ModLoaders {
    /** Fabric ships a ready-made version JSON (inheritsFrom vanilla) — no Java needed to install. */
    fun fabricProfile(mc: String): Pair<String, String>? {
        val loaders = JSONArray(Http.get("https://meta.fabricmc.net/v2/versions/loader"))
        val stable = (0 until loaders.length()).map { loaders.getJSONObject(it) }
            .firstOrNull { it.optBoolean("stable") }?.getString("version") ?: return null
        val r = Http.request("https://meta.fabricmc.net/v2/versions/loader/$mc/$stable/profile/json")
        if (r.code != 200) return null
        return JSONObject(r.body).getString("id") to r.body
    }

    fun forge(mc: String): LoaderInstaller? {
        val promos = JSONObject(Http.get("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")).getJSONObject("promos")
        val v = promos.optString("$mc-recommended").ifEmpty { promos.optString("$mc-latest") }
        if (v.isEmpty()) return null
        return LoaderInstaller(v, "https://maven.minecraftforge.net/net/minecraftforge/forge/$mc-$v/forge-$mc-$v-installer.jar")
    }

    /** NeoForge versions are numbered from the MC minor/patch: 1.21.1 -> 21.1.x. Supported for 1.20.2+. */
    fun neoForge(mc: String): LoaderInstaller? {
        val p = mc.split('.')
        val minor = p.getOrNull(1)?.toIntOrNull() ?: return null
        val patch = p.getOrNull(2)?.toIntOrNull() ?: 0
        if (minor < 20 || (minor == 20 && patch < 2)) return null
        val prefix = "$minor.$patch."
        val vs = JSONObject(Http.get("https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge")).getJSONArray("versions")
        val all = (0 until vs.length()).map { vs.getString(it) }.filter { it.startsWith(prefix) }
        val v = all.lastOrNull { !it.contains("beta") && !it.contains("alpha") } ?: all.lastOrNull() ?: return null
        return LoaderInstaller(v, "https://maven.neoforged.net/releases/net/neoforged/neoforge/$v/neoforge-$v-installer.jar")
    }
}
