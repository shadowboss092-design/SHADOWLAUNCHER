package com.shadowlauncher.game

import android.content.Context
import android.view.Surface
import java.io.File

/**
 * JNI boundary to the game-engine library `libshadowjvm.so` (JVM host + GL/LWJGL bridge + input).
 * That library is NOT part of this source tree — see README "Game engine". Everything above this
 * line (downloads, auth, args, profiles, runtimes) is implemented; this is the one pluggable piece.
 *
 * Expected native symbols (package com.shadowlauncher.game, class NativeJavaBridge):
 *   nativeSetSurface(Surface?)
 *   nativeRun(javaHome: String, args: Array<String>, workDir: String, logFile: String): Int
 */
object NativeJavaBridge {
    fun available(ctx: Context) = File(ctx.applicationInfo.nativeLibraryDir, "libshadowjvm.so").isFile

    private var loaded = false
    @Synchronized private fun load() { if (!loaded) { System.loadLibrary("shadowjvm"); loaded = true } }

    private external fun nativeSetSurface(s: Surface?)
    private external fun nativeRun(javaHome: String, args: Array<String>, workDir: String, logFile: String): Int

    fun setSurface(s: Surface?) { load(); nativeSetSurface(s) }
    fun run(javaHome: String, args: List<String>, workDir: String, logFile: String): Int {
        load(); return nativeRun(javaHome, args.toTypedArray(), workDir, logFile)
    }
}
