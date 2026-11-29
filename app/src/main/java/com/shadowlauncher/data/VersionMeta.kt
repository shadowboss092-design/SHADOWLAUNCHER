package com.shadowlauncher.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Lib(val path: String, val url: String, val sha1: String?, val size: Long?)

object VersionMeta {
    fun load(paths: Paths, id: String): JSONObject {
        val j = JSONObject(File(paths.versionDir(id), "$id.json").readText())
        val parent = j.optString("inheritsFrom")
        return if (parent.isNotEmpty()) merge(load(paths, parent), j) else j
    }

    /** The id whose client jar is used (the vanilla parent for Fabric/Forge profiles). */
    fun jarId(paths: Paths, id: String): String {
        val j = JSONObject(File(paths.versionDir(id), "$id.json").readText())
        val parent = j.optString("inheritsFrom")
        return if (parent.isNotEmpty()) jarId(paths, parent) else id
    }

    private fun merge(parent: JSONObject, child: JSONObject): JSONObject {
        val r = JSONObject(parent.toString())
        for (k in child.keys()) {
            when (k) {
                "libraries" -> {
                    val a = JSONArray()
                    child.getJSONArray(k).let { for (i in 0 until it.length()) a.put(it.get(i)) }
                    parent.optJSONArray(k)?.let { for (i in 0 until it.length()) a.put(it.get(i)) }
                    r.put(k, a)
                }
                "arguments" -> {
                    val ca = child.getJSONObject(k)
                    val pa = parent.optJSONObject(k) ?: JSONObject()
                    val out = JSONObject()
                    for (t in listOf("game", "jvm")) {
                        val arr = JSONArray()
                        pa.optJSONArray(t)?.let { x -> for (i in 0 until x.length()) arr.put(x.get(i)) }
                        ca.optJSONArray(t)?.let { x -> for (i in 0 until x.length()) arr.put(x.get(i)) }
                        out.put(t, arr)
                    }
                    r.put(k, out)
                }
                else -> r.put(k, child.get(k))
            }
        }
        return r
    }

    /** Mojang rule evaluation. We present as linux/aarch64; only has_custom_resolution feature is on. */
    fun allowed(rules: JSONArray?, features: Set<String> = emptySet()): Boolean {
        if (rules == null || rules.length() == 0) return true
        var ok = false
        for (i in 0 until rules.length()) {
            val r = rules.getJSONObject(i)
            val allow = r.getString("action") == "allow"
            var match = true
            r.optJSONObject("os")?.let { os ->
                val n = os.optString("name")
                if (n.isNotEmpty() && n != "linux") match = false
                if (os.optString("arch") == "x86") match = false
            }
            r.optJSONObject("features")?.let { f ->
                for (k in f.keys()) if (f.getBoolean(k) != (k in features)) match = false
            }
            if (match) ok = allow
        }
        return ok
    }

    fun mavenPath(name: String): String {
        val ext = if (name.contains('@')) name.substringAfter('@') else "jar"
        val p = name.substringBefore('@').split(':')
        val g = p[0].replace('.', '/')
        val base = "$g/${p[1]}/${p[2]}/${p[1]}-${p[2]}"
        return if (p.size > 3) "$base-${p[3]}.$ext" else "$base.$ext"
    }

    fun libs(j: JSONObject): List<Lib> {
        val out = ArrayList<Lib>()
        val seen = HashSet<String>()
        val arr = j.optJSONArray("libraries") ?: return out
        for (i in 0 until arr.length()) {
            val lib = arr.getJSONObject(i)
            if (!allowed(lib.optJSONArray("rules"))) continue
            val name = lib.optString("name")
            val parts = name.substringBefore('@').split(':')
            // Native classifier jars are x86 desktop builds; arm64 natives come from the game-engine pack.
            if (parts.size > 3 && parts[3].startsWith("natives")) continue
            val key = if (parts.size >= 2) parts[0] + ":" + parts[1] else name
            if (!seen.add(key)) continue
            val art = lib.optJSONObject("downloads")?.optJSONObject("artifact")
            if (art != null) {
                val url = art.optString("url")
                if (url.isEmpty()) continue
                out += Lib(art.getString("path"), url, art.optString("sha1").ifEmpty { null }, art.optLong("size").takeIf { it > 0 })
            } else if (lib.has("natives")) {
                continue
            } else if (parts.size >= 3) {
                val path = mavenPath(name)
                val base = lib.optString("url", "https://libraries.minecraft.net/").let { if (it.endsWith("/")) it else "$it/" }
                out += Lib(path, base + path, lib.optString("sha1").ifEmpty { null }, null)
            }
        }
        return out
    }
}
