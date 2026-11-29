package com.shadowlauncher.data

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

data class DownloadState(
    val title: String, val phase: String, val done: Long, val total: Long,
    val bytesPerSec: Long = 0, val error: String? = null,
)

class Task(val url: String, val dest: File, val sha1: String?, val size: Long?)

/** Real HTTP downloader: streams to .part, verifies SHA-1 when known, retries, reports true byte counts. */
class Downloader(private val onBytes: (Long) -> Unit) {

    private fun valid(f: File, sha1: String?, size: Long?): Boolean = when {
        !f.isFile -> false
        size != null -> f.length() == size
        sha1 != null -> sha1(f).equals(sha1, true)
        else -> f.length() > 0
    }

    private fun sha1(f: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** @return true if bytes were downloaded, false if a valid file already existed. */
    suspend fun fetch(t: Task): Boolean = withContext(Dispatchers.IO) {
        if (valid(t.dest, t.sha1, t.size)) return@withContext false
        t.dest.parentFile?.mkdirs()
        var last: Exception? = null
        for (attempt in 0 until 3) {
            var counted = 0L
            val part = File(t.dest.path + ".part")
            try {
                val c = URL(t.url).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.setRequestProperty("User-Agent", "ShadowLauncher/1.0 (Android)")
                if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} for ${t.url}")
                val md = MessageDigest.getInstance("SHA-1")
                c.inputStream.use { i ->
                    part.outputStream().use { o ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = i.read(buf)
                            if (n < 0) break
                            ensureActive()
                            o.write(buf, 0, n); md.update(buf, 0, n)
                            counted += n; onBytes(n.toLong())
                        }
                    }
                }
                c.disconnect()
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (t.sha1 != null && !got.equals(t.sha1, true)) throw IOException("Checksum mismatch: ${t.dest.name}")
                if (!part.renameTo(t.dest)) { part.copyTo(t.dest, true); part.delete() }
                return@withContext true
            } catch (e: CancellationException) {
                part.delete(); throw e
            } catch (e: Exception) {
                last = e; part.delete(); onBytes(-counted)
                delay(500L * (attempt + 1))
            }
        }
        throw last ?: IOException("Download failed: ${t.url}")
    }
}

/** Runs a batch of tasks with bounded concurrency and throttled, truthful progress callbacks. */
suspend fun runTasks(
    tasks: List<Task>, title: String, phase: String, threads: Int, emit: (DownloadState) -> Unit,
) = coroutineScope {
    if (tasks.isEmpty()) return@coroutineScope
    val total = tasks.sumOf { it.size ?: 0L }
    val done = AtomicLong(0)
    val last = AtomicLong(0)
    val start = System.nanoTime()
    fun push(force: Boolean = false) {
        val now = System.nanoTime()
        if (!force && now - last.get() < 150_000_000L) return
        last.set(now)
        val secs = ((now - start) / 1e9).coerceAtLeast(0.001)
        emit(DownloadState(title, phase, done.get().coerceAtLeast(0), maxOf(total, done.get()), (done.get() / secs).toLong()))
    }
    push(true)
    val dl = Downloader { done.addAndGet(it); push() }
    val sem = Semaphore(threads)
    tasks.map { t ->
        async {
            sem.withPermit {
                val fetched = dl.fetch(t)
                if (!fetched) { done.addAndGet(t.size ?: 0L); push() }
            }
        }
    }.awaitAll()
    push(true)
}
