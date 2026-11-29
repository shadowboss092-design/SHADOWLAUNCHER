package com.shadowlauncher.game

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import kotlin.concurrent.thread

/** Hosts the JVM in the ":game" process. mode=game shows a rendering surface; mode=installer shows a live log. */
class GameActivity : AppCompatActivity(), SurfaceHolder.Callback {
    private var started = false
    private val ui = Handler(Looper.getMainLooper())
    private var logView: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (intent.getStringExtra(GameLauncher.EXTRA_MODE) == "game") {
            setContentView(SurfaceView(this).also { it.holder.addCallback(this) })
        } else {
            val tv = TextView(this).apply { setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#080808")); textSize = 11f; setPadding(32, 64, 32, 32) }
            logView = tv
            setContentView(ScrollView(this).apply { addView(tv) })
            tail(File(intent.getStringExtra(GameLauncher.EXTRA_LOG)!!))
            start()
        }
    }

    private fun tail(f: File) {
        ui.postDelayed({
            if (f.isFile) logView?.text = f.readText().takeLast(6000)
            tail(f)
        }, 800)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        NativeJavaBridge.setSurface(holder.surface)
        start()
    }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
    override fun surfaceDestroyed(holder: SurfaceHolder) {}

    private fun start() {
        if (started) return
        started = true
        val i = intent
        thread(name = "shadow-jvm") {
            val code = try {
                NativeJavaBridge.run(
                    i.getStringExtra(GameLauncher.EXTRA_HOME)!!, i.getStringArrayExtra(GameLauncher.EXTRA_ARGS)!!.toList(),
                    i.getStringExtra(GameLauncher.EXTRA_DIR)!!, i.getStringExtra(GameLauncher.EXTRA_LOG)!!)
            } catch (t: Throwable) { -1 }
            ui.post {
                Toast.makeText(this, if (code == 0) "Finished" else "Exited with code $code — see crash logs in Library", Toast.LENGTH_LONG).show()
                finish()
                // A JVM cannot be re-created in the same process: end it so the next launch starts clean.
                ui.postDelayed({ Process.killProcess(Process.myPid()) }, 400)
            }
        }
    }
}
