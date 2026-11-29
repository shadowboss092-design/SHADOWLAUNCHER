package com.shadowlauncher.data

import org.json.JSONObject

data class VersionEntry(val id: String, val type: String, val url: String, val sha1: String, val releaseTime: String)
data class NewsItem(val title: String, val version: String, val type: String, val text: String)

object MojangApi {
    private const val MANIFEST = "https://piston-meta.mojang.com/mojang/version_manifest_v2.json"
    private const val PATCH_NOTES = "https://launchercontent.mojang.com/v2/javaPatchNotes.json"

    fun manifest(): List<VersionEntry> {
        val a = JSONObject(Http.get(MANIFEST)).getJSONArray("versions")
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            VersionEntry(o.getString("id"), o.getString("type"), o.getString("url"), o.optString("sha1"), o.getString("releaseTime"))
        }
    }

    /** Only versions released on/after 1.8.9 (the minimum this launcher supports). */
    fun supported(all: List<VersionEntry>, snapshots: Boolean): List<VersionEntry> {
        val min = all.firstOrNull { it.id == "1.8.9" }?.releaseTime
            ?: return all.filter { it.type == "release" }
        return all.filter { it.releaseTime >= min && (it.type == "release" || (snapshots && it.type == "snapshot")) }
    }

    fun news(): List<NewsItem> {
        val e = JSONObject(Http.get(PATCH_NOTES)).getJSONArray("entries")
        return (0 until minOf(e.length(), 10)).map {
            val o = e.getJSONObject(it)
            NewsItem(o.optString("title"), o.optString("version"), o.optString("type"), o.optString("shortText"))
        }
    }
}
