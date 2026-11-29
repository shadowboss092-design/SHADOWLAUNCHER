package com.shadowlauncher.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Settings(
    val accent: Int = 0,
    val language: String = "system",
    val externalStorage: Boolean = true,
    val ramMb: Int = 1536,
    val lowEnd: Boolean = false,
    val resScale: Float = 1f,
    val notifications: Boolean = true,
    val recent: List<String> = emptyList(),
    val selectedProfile: String = "",
    val jvmArgs: String = "",
    val showSnapshots: Boolean = false,
)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("shadow_settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Settings> = state
    val value: Settings get() = state.value

    fun update(f: (Settings) -> Settings) {
        val n = f(state.value)
        state.value = n
        save(n)
    }

    private fun load() = Settings(
        accent = sp.getInt("accent", 0),
        language = sp.getString("language", "system") ?: "system",
        externalStorage = sp.getBoolean("external", true),
        ramMb = sp.getInt("ram", 1536),
        lowEnd = sp.getBoolean("lowEnd", false),
        resScale = sp.getFloat("res", 1f),
        notifications = sp.getBoolean("notif", true),
        recent = (sp.getString("recent", "") ?: "").split("|").filter { it.isNotBlank() },
        selectedProfile = sp.getString("profile", "") ?: "",
        jvmArgs = sp.getString("jvm", "") ?: "",
        showSnapshots = sp.getBoolean("snaps", false),
    )

    private fun save(s: Settings) {
        sp.edit()
            .putInt("accent", s.accent).putString("language", s.language)
            .putBoolean("external", s.externalStorage).putInt("ram", s.ramMb)
            .putBoolean("lowEnd", s.lowEnd).putFloat("res", s.resScale)
            .putBoolean("notif", s.notifications).putString("recent", s.recent.joinToString("|"))
            .putString("profile", s.selectedProfile).putString("jvm", s.jvmArgs)
            .putBoolean("snaps", s.showSnapshots)
            .apply()
    }
}
