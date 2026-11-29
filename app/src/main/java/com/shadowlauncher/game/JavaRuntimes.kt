package com.shadowlauncher.game

import android.content.ContentResolver
import android.net.Uri
import com.shadowlauncher.data.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Manages arm64 Java runtimes (tar.xz / tar.gz of a JRE) imported by the user into app-private storage. */
class JavaRuntimes(private val paths: Paths) {

    fun installed(): Map<Int, File> =
        (paths.runtimes.listFiles() ?: emptyArray())
            .mapNotNull { d -> d.name.removePrefix("java-").toIntOrNull()?.let { it to d } }
            .filter { (_, d) -> File(d, "lib").isDirectory }
            .toMap().toSortedMap()

    /** Java 8 needs exactly 8 (LaunchWrapper breaks on newer); newer versions accept the smallest installed >= required. */
    fun homeFor(major: Int): File? {
        val all = installed()
        return if (major <= 8) all[8] else all.entries.firstOrNull { it.key >= major }?.value
    }

    fun remove(major: Int) { File(paths.runtimes, "java-$major").deleteRecursively() }

    suspend fun importArchive(cr: ContentResolver, uri: Uri, major: Int) = withContext(Dispatchers.IO) {
        val tmp = File(paths.runtimes, ".import-$major").apply { deleteRecursively(); mkdirs() }
        try {
            val raw = BufferedInputStream(cr.openInputStream(uri) ?: throw IOException("Cannot open file"), 1 shl 16)
            raw.mark(8)
            val magic = ByteArray(6).also { raw.read(it) }
            raw.reset()
            val decompressed: InputStream = when {
                magic[0] == 0xFD.toByte() && magic[1] == 0x37.toByte() -> XZCompressorInputStream(raw)
                magic[0] == 0x1F.toByte() && magic[1] == 0x8B.toByte() -> GzipCompressorInputStream(raw)
                else -> throw IOException("Unsupported archive. Use a .tar.xz or .tar.gz Java runtime.")
            }
            val canon = tmp.canonicalPath
            TarArchiveInputStream(decompressed).use { t ->
                var e = t.nextTarEntry
                while (e != null) {
                    val out = File(tmp, e.name).canonicalFile
                    if (!out.path.startsWith(canon)) throw IOException("Unsafe archive entry")
                    if (e.isDirectory) out.mkdirs()
                    else if (e.isFile) {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { t.copyTo(it) }
                        if ((e.mode and 0x49) != 0) out.setExecutable(true)
                    }
                    e = t.nextTarEntry
                }
            }
            var root = tmp
            val kids = tmp.listFiles()?.filter { !it.name.startsWith(".") } ?: emptyList()
            if (!File(tmp, "lib").isDirectory && kids.size == 1 && kids[0].isDirectory) root = kids[0]
            if (!File(root, "lib").isDirectory) throw IOException("Archive does not look like a Java runtime (no lib/ directory).")
            val dest = File(paths.runtimes, "java-$major").apply { deleteRecursively() }
            if (!root.renameTo(dest)) throw IOException("Could not move runtime into place")
        } finally {
            tmp.deleteRecursively()
        }
    }
}
