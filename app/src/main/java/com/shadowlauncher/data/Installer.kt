package com.shadowlauncher.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

class Installer(private val paths: Paths, private val prefs: Prefs) {
    private val threads get() = if (prefs.value.lowEnd) 2 else 6

    suspend fun installVanilla(e: VersionEntry, emit: (DownloadState) -> Unit) {
        val f = File(paths.versionDir(e.id), "${e.id}.json")
        runTasks(listOf(Task(e.url, f, e.sha1.ifEmpty { null }, null)), e.id, "Version metadata", 1, emit)
        verify(e.id, emit)
    }

    suspend fun writeVersionJson(id: String, json: String) = withContext(Dispatchers.IO) {
        File(paths.versionDir(id), "$id.json").apply { parentFile?.mkdirs(); writeText(json) }
    }

    /** Downloads anything missing/corrupt (client jar, libraries, asset index, asset objects). Doubles as "repair". */
    suspend fun verify(id: String, emit: (DownloadState) -> Unit) {
        val j = withContext(Dispatchers.IO) { VersionMeta.load(paths, id) }
        val jarId = VersionMeta.jarId(paths, id)

        val game = ArrayList<Task>()
        j.optJSONObject("downloads")?.optJSONObject("client")?.let {
            game += Task(it.getString("url"), File(paths.versionDir(jarId), "$jarId.jar"), it.optString("sha1").ifEmpty { null }, it.optLong("size").takeIf { s -> s > 0 })
        }
        for (l in VersionMeta.libs(j)) game += Task(l.url, File(paths.libraries, l.path), l.sha1, l.size)
        runTasks(game, id, "Game files & libraries", threads, emit)

        val idx = j.optJSONObject("assetIndex") ?: return
        val idxFile = File(paths.assets, "indexes/${idx.getString("id")}.json")
        runTasks(listOf(Task(idx.getString("url"), idxFile, idx.optString("sha1").ifEmpty { null }, null)), id, "Asset index", 1, emit)
        val objects = withContext(Dispatchers.IO) { JSONObject(idxFile.readText()).getJSONObject("objects") }
        val assetTasks = ArrayList<Task>(objects.length())
        for (k in objects.keys()) {
            val o = objects.getJSONObject(k)
            val h = o.getString("hash")
            assetTasks += Task("https://resources.download.minecraft.net/${h.take(2)}/$h", File(paths.assets, "objects/${h.take(2)}/$h"), h, o.optLong("size").takeIf { it > 0 })
        }
        runTasks(assetTasks, id, "Game assets", threads, emit)
    }

    fun installedIds(): List<String> =
        (paths.versions.listFiles() ?: emptyArray()).filter { File(it, "${it.name}.json").isFile }.map { it.name }.sortedDescending()

    fun delete(id: String) { paths.versionDir(id).deleteRecursively() }
}
