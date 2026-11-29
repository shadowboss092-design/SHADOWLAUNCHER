package com.shadowlauncher.game

import android.content.Context
import android.content.Intent
import com.shadowlauncher.data.*
import org.json.JSONArray
import java.io.File

sealed interface Launch {
    data class Ready(val intent: Intent, val warnings: List<String>) : Launch
    data class Blocked(val reason: String) : Launch
}

object GameLauncher {
    const val EXTRA_MODE = "mode"        // "game" | "installer"
    const val EXTRA_HOME = "home"
    const val EXTRA_ARGS = "args"
    const val EXTRA_DIR = "dir"
    const val EXTRA_LOG = "log"

    fun javaMajor(paths: Paths, versionId: String): Int =
        VersionMeta.load(paths, versionId).optJSONObject("javaVersion")?.optInt("majorVersion", 8) ?: 8

    fun effectiveRam(p: Profile, s: Settings): Int {
        val base = if (p.ramMb > 0) p.ramMb else s.ramMb
        return if (s.lowEnd) minOf(base, 1024) else base
    }

    fun prepare(ctx: Context, paths: Paths, rt: JavaRuntimes, s: Settings, p: Profile, acct: Account): Launch {
        val j = VersionMeta.load(paths, p.versionId)
        val jarId = VersionMeta.jarId(paths, p.versionId)
        val major = j.optJSONObject("javaVersion")?.optInt("majorVersion", 8) ?: 8
        val ram = effectiveRam(p, s)

        val check = DeviceCheck.assess(ctx, major, ram)
        if (!check.ok) return Launch.Blocked(check.blockers.joinToString("\n"))
        if (!NativeJavaBridge.available(ctx))
            return Launch.Blocked("Game engine (libshadowjvm.so) is not bundled in this build. Files are installed and verified; see README → Game engine.")
        val home = rt.homeFor(major)
            ?: return Launch.Blocked("Java $major runtime is not installed. Settings → Performance → Java runtimes → Import.")

        val gameDir = paths.profileDir(p.id)
        val natives = ctx.applicationInfo.nativeLibraryDir
        val cpFiles = VersionMeta.libs(j).map { File(paths.libraries, it.path) }.filter { it.isFile } +
            File(paths.versionDir(jarId), "$jarId.jar")
        val cp = cpFiles.joinToString(":") { it.path }

        val dm = ctx.resources.displayMetrics
        val scale = if (s.lowEnd) minOf(s.resScale, 0.7f) else s.resScale
        val w = (maxOf(dm.widthPixels, dm.heightPixels) * scale).toInt()
        val h = (minOf(dm.widthPixels, dm.heightPixels) * scale).toInt()

        val vars = mapOf(
            "auth_player_name" to acct.name, "version_name" to p.versionId, "game_directory" to gameDir.path,
            "assets_root" to paths.assets.path, "game_assets" to paths.assets.path,
            "assets_index_name" to (j.optJSONObject("assetIndex")?.optString("id") ?: j.optString("assets", p.versionId)),
            "auth_uuid" to acct.uuid, "auth_access_token" to acct.mcToken, "auth_session" to acct.mcToken,
            "clientid" to "", "auth_xuid" to "", "user_type" to "msa", "user_properties" to "{}",
            "version_type" to j.optString("type", "release"), "launcher_name" to "ShadowLauncher", "launcher_version" to "1.0.0",
            "classpath" to cp, "natives_directory" to natives,
            "resolution_width" to "$w", "resolution_height" to "$h",
        )
        fun sub(x: String) = Regex("\\$\\{(\\w+)}").replace(x) { vars[it.groupValues[1]] ?: it.value }
        fun expand(arr: JSONArray?): List<String> {
            val out = mutableListOf<String>()
            if (arr == null) return out
            for (i in 0 until arr.length()) {
                val a = arr.get(i)
                if (a is String) out.add(sub(a))
                else if (a is org.json.JSONObject && VersionMeta.allowed(a.optJSONArray("rules"), setOf("has_custom_resolution"))) {
                    val v = a.get("value")
                    if (v is JSONArray) for (k in 0 until v.length()) out.add(sub(v.getString(k))) else out.add(sub(v.toString()))
                }
            }
            return out
        }

        val args = mutableListOf("-Xmx${ram}M", "-Xms${minOf(ram, 512)}M")
        val extra = (s.jvmArgs + " " + p.jvmArgs).split(Regex("\\s+")).filter { it.isNotBlank() }
        val game: List<String>
        if (j.has("arguments")) {
            args += expand(j.getJSONObject("arguments").optJSONArray("jvm"))
            game = expand(j.getJSONObject("arguments").optJSONArray("game"))
        } else {
            args += listOf("-Djava.library.path=$natives", "-cp", cp)
            game = sub(j.optString("minecraftArguments")).split(" ").filter { it.isNotBlank() }
        }
        args += extra
        args += j.getString("mainClass")
        args += game
        if ("--width" !in game) args += listOf("--width", "$w", "--height", "$h")

        val log = File(gameDir, "logs/shadow-launch.log").apply { parentFile?.mkdirs() }
        val intent = Intent(ctx, GameActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_MODE, "game").putExtra(EXTRA_HOME, home.path)
            .putExtra(EXTRA_ARGS, args.toTypedArray()).putExtra(EXTRA_DIR, gameDir.path).putExtra(EXTRA_LOG, log.path)
        return Launch.Ready(intent, check.warnings)
    }

    /** Intent that runs `java -jar <forge/neoforge installer> --installClient <root>` in the engine process. */
    fun installerIntent(ctx: Context, paths: Paths, rt: JavaRuntimes, jar: File, major: Int): Launch {
        if (!NativeJavaBridge.available(ctx))
            return Launch.Blocked("Forge/NeoForge installers need the game engine library (libshadowjvm.so). Fabric and vanilla work without it.")
        val home = rt.homeFor(major) ?: return Launch.Blocked("Java $major runtime is not installed (Settings → Performance).")
        File(paths.root, "launcher_profiles.json").let { if (!it.exists()) it.writeText("{\"profiles\":{}}") }
        val log = File(paths.installers, "installer.log")
        val args = arrayOf("-Xmx512M", "-jar", jar.path, "--installClient", paths.root.path)
        return Launch.Ready(
            Intent(ctx, GameActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_MODE, "installer").putExtra(EXTRA_HOME, home.path).putExtra(EXTRA_ARGS, args)
                .putExtra(EXTRA_DIR, paths.root.path).putExtra(EXTRA_LOG, log.path),
            emptyList())
    }
}
