package com.shadowlauncher.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A separate game instance: own version, own saves/mods/resourcepacks/screenshots directory. */
data class Profile(val id: String, val name: String, val versionId: String, val ramMb: Int = 0, val jvmArgs: String = "")

class ProfileStore(private val paths: Paths) {
    private val file get() = File(paths.root, "profiles.json")

    fun load(): List<Profile> {
        if (!file.isFile) return emptyList()
        return runCatching {
            val a = JSONArray(file.readText())
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Profile(o.getString("id"), o.getString("name"), o.optString("versionId"), o.optInt("ramMb"), o.optString("jvmArgs"))
            }
        }.getOrDefault(emptyList())
    }

    fun save(list: List<Profile>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("versionId", it.versionId).put("ramMb", it.ramMb).put("jvmArgs", it.jvmArgs)) }
        file.writeText(a.toString())
    }
}
