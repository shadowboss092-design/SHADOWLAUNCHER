package com.shadowlauncher.game

import android.app.ActivityManager
import android.content.Context
import android.os.Build

data class Check(val blockers: List<String>, val warnings: List<String>) { val ok get() = blockers.isEmpty() }

object DeviceCheck {
    fun totalRamMb(ctx: Context): Int {
        val mi = ActivityManager.MemoryInfo()
        ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        return (mi.totalMem / (1024 * 1024)).toInt()
    }

    fun glEs(ctx: Context): Int = ctx.getSystemService(ActivityManager::class.java).deviceConfigurationInfo.reqGlEsVersion

    /** Upper bound offered in the RAM slider: leave room for Android itself. */
    fun maxGameRamMb(ctx: Context): Int = ((totalRamMb(ctx) * 0.6).toInt() / 256 * 256).coerceIn(512, 6144)

    fun recommendedRamMb(ctx: Context, javaMajor: Int = 17): Int {
        val total = totalRamMb(ctx)
        val rec = when { total < 3000 -> 1024; total < 5000 -> 1536; total < 7000 -> 2048; else -> 3072 }
        return if (javaMajor <= 8) minOf(rec, 2048) else rec
    }

    fun assess(ctx: Context, javaMajor: Int, ramMb: Int): Check {
        val block = mutableListOf<String>()
        val warn = mutableListOf<String>()
        val total = totalRamMb(ctx)
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty()) block += "A 64-bit (arm64) device is required."
        if (Build.SUPPORTED_64_BIT_ABIS.none { it == "arm64-v8a" }) block += "Only arm64-v8a devices are supported by this build."
        if (glEs(ctx) < 0x30000) block += "OpenGL ES 3.0 or newer is required."
        if (javaMajor >= 17 && total < 2800) block += "This version needs Java $javaMajor and about 3 GB of device RAM. Your device has ${total} MB — try 1.8.9–1.16.5."
        else if (javaMajor >= 17 && total < 4000) warn += "Only ${total} MB RAM: expect lag on modern versions. Enable the low-end profile."
        if (ramMb > total * 0.65) warn += "Allocated ${ramMb} MB is a large share of ${total} MB — Android may kill the game. Lower it."
        if (javaMajor >= 21) warn += "Java 21 versions (1.20.5+) are the most demanding on mobile."
        return Check(block, warn)
    }
}
