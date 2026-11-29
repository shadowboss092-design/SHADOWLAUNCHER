package com.shadowlauncher.data

import android.content.Context
import java.io.File

/** All game files live in app-scoped storage: no broad storage permission needed (scoped storage compliant). */
class Paths(private val ctx: Context, private val prefs: Prefs) {
    val root: File
        get() {
            val base = if (prefs.value.externalStorage) ctx.getExternalFilesDir(null) ?: ctx.filesDir else ctx.filesDir
            return File(base, "shadow").apply { mkdirs() }
        }
    val versions: File get() = File(root, "versions").apply { mkdirs() }
    val libraries: File get() = File(root, "libraries").apply { mkdirs() }
    val assets: File get() = File(root, "assets").apply { mkdirs() }
    val installers: File get() = File(root, "installers").apply { mkdirs() }
    val profilesRoot: File get() = File(root, "profiles").apply { mkdirs() }
    val runtimes: File get() = File(ctx.filesDir, "runtimes").apply { mkdirs() }
    fun versionDir(id: String) = File(versions, id)
    fun profileDir(id: String) = File(profilesRoot, id).apply { mkdirs() }
}
