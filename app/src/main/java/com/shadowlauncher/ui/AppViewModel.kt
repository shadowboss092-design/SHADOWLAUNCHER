package com.shadowlauncher.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shadowlauncher.BuildConfig
import com.shadowlauncher.data.*
import com.shadowlauncher.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val v: T) : Load<T>
    data class Err(val msg: String) : Load<Nothing>
}

class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val paths = Paths(app, prefs)
    private val store = AccountStore(app)
    val runtimes = JavaRuntimes(paths)
    private val profileStore = ProfileStore(paths)
    private val installer = Installer(paths, prefs)

    val settings = prefs.flow
    val manifest = MutableStateFlow<Load<List<VersionEntry>>>(Load.Loading)
    val news = MutableStateFlow<Load<List<NewsItem>>>(Load.Loading)
    val installed = MutableStateFlow<List<String>>(emptyList())
    val download = MutableStateFlow<DownloadState?>(null)
    val accounts = MutableStateFlow(store.all())
    val activeAccount = MutableStateFlow(store.active())
    val deviceCode = MutableStateFlow<DeviceCode?>(null)
    val profiles = MutableStateFlow(profileStore.load())
    val runtimeMajors = MutableStateFlow(runtimes.installed().keys.toList())
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    val activeProfile: StateFlow<Profile> = combine(profiles, settings) { p, s ->
        p.firstOrNull { it.id == s.selectedProfile } ?: p.firstOrNull() ?: Profile("default", "Default", "")
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Profile("default", "Default", ""))

    private var work: Job? = null
    private var loginJob: Job? = null
    private fun say(s: String) { messages.tryEmit(s) }

    init {
        if (profiles.value.isEmpty()) saveProfiles(listOf(Profile("default", "Default", "")))
        refreshLocal(); loadManifest(); loadNews()
    }

    fun refreshLocal() {
        installed.value = installer.installedIds()
        runtimeMajors.value = runtimes.installed().keys.toList()
    }

    fun loadManifest() = viewModelScope.launch {
        manifest.value = Load.Loading
        manifest.value = try { Load.Ok(withContext(Dispatchers.IO) { MojangApi.manifest() }) } catch (e: Exception) { Load.Err(e.message ?: "Network error") }
    }

    fun loadNews() = viewModelScope.launch {
        news.value = try { Load.Ok(withContext(Dispatchers.IO) { MojangApi.news() }) } catch (e: Exception) { Load.Err(e.message ?: "Network error") }
    }

    // ---------- profiles ----------
    private fun saveProfiles(l: List<Profile>) { profileStore.save(l); profiles.value = l }
    fun selectProfile(id: String) = prefs.update { it.copy(selectedProfile = id) }
    fun setProfileVersion(v: String) = saveProfiles(profiles.value.map { if (it.id == activeProfile.value.id) it.copy(versionId = v) else it })
    fun addProfile(name: String, version: String) {
        val id = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "profile" } + "-" + System.currentTimeMillis() % 10000
        saveProfiles(profiles.value + Profile(id, name.ifBlank { "Profile" }, version))
        selectProfile(id)
    }
    fun deleteProfile(id: String) {
        if (profiles.value.size <= 1) { say("Keep at least one profile"); return }
        saveProfiles(profiles.value.filter { it.id != id })
        if (prefs.value.selectedProfile == id) selectProfile(profiles.value.first().id)
    }

    // ---------- installs ----------
    private fun emit(d: DownloadState) { download.value = d }

    fun install(e: VersionEntry) {
        if (work?.isActive == true) { say("A download is already running"); return }
        work = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { installer.installVanilla(e, ::emit) }
                download.value = null; refreshLocal()
                if (activeProfile.value.versionId.isEmpty()) setProfileVersion(e.id)
                say("Installed ${e.id}")
                if (prefs.value.notifications) Notifier.notify(app, "SHADOW LAUNCHER", "Minecraft ${e.id} is ready")
            } catch (c: CancellationException) { download.value = null; throw c
            } catch (ex: Exception) { download.value = DownloadState(e.id, "Failed", 0, 0, error = ex.message ?: "Download failed"); say("Install failed: ${ex.message}") }
        }
    }

    fun cancelDownload() { work?.cancel(); download.value = null }
    fun dismissDownload() { download.value = null }

    fun deleteVersion(id: String) { installer.delete(id); refreshLocal(); say("Removed $id") }

    fun installFabric(mc: String) {
        if (work?.isActive == true) { say("A download is already running"); return }
        work = viewModelScope.launch {
            try {
                val p = withContext(Dispatchers.IO) { ModLoaders.fabricProfile(mc) }
                if (p == null) { say("Fabric does not support $mc"); return@launch }
                withContext(Dispatchers.IO) { installer.writeVersionJson(p.first, p.second); installer.verify(p.first, ::emit) }
                download.value = null; refreshLocal(); say("Installed ${p.first}")
            } catch (c: CancellationException) { download.value = null; throw c
            } catch (ex: Exception) { download.value = DownloadState(mc, "Fabric failed", 0, 0, error = ex.message); say("Fabric install failed: ${ex.message}") }
        }
    }

    fun installForgeLike(neo: Boolean, mc: String) {
        if (work?.isActive == true) { say("A download is already running"); return }
        work = viewModelScope.launch {
            try {
                val li = withContext(Dispatchers.IO) { if (neo) ModLoaders.neoForge(mc) else ModLoaders.forge(mc) }
                if (li == null) { say("${if (neo) "NeoForge" else "Forge"} has no build for $mc"); return@launch }
                val jar = File(paths.installers, li.url.substringAfterLast('/'))
                withContext(Dispatchers.IO) { runTasks(listOf(Task(li.url, jar, null, null)), mc, "Loader installer", 1, ::emit) }
                download.value = null
                val major = withContext(Dispatchers.IO) { GameLauncher.javaMajor(paths, mc) }
                when (val r = GameLauncher.installerIntent(app, paths, runtimes, jar, maxOf(major, 8))) {
                    is Launch.Blocked -> say(r.reason)
                    is Launch.Ready -> app.startActivity(r.intent)
                }
            } catch (c: CancellationException) { download.value = null; throw c
            } catch (ex: Exception) { download.value = DownloadState(mc, "Loader failed", 0, 0, error = ex.message); say("Loader install failed: ${ex.message}") }
        }
    }

    // ---------- play ----------
    fun play() {
        if (work?.isActive == true) return
        val p = activeProfile.value
        val acct = activeAccount.value
        if (p.versionId.isEmpty()) { say("Pick a Minecraft version first"); return }
        if (acct == null) { say("Sign in with the Microsoft account that owns Minecraft: Java Edition"); return }
        work = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (!File(paths.versionDir(p.versionId), "${p.versionId}.json").isFile) {
                        val e = (manifest.value as? Load.Ok)?.v?.firstOrNull { it.id == p.versionId }
                            ?: throw IllegalStateException("${p.versionId} is not installed and the version list is unavailable")
                        installer.installVanilla(e, ::emit)
                    } else installer.verify(p.versionId, ::emit)
                }
                val fresh = withContext(Dispatchers.IO) { freshAccount(acct) }
                download.value = null; refreshLocal()
                when (val r = withContext(Dispatchers.IO) { GameLauncher.prepare(app, paths, runtimes, prefs.value, p, fresh) }) {
                    is Launch.Blocked -> say(r.reason)
                    is Launch.Ready -> {
                        r.warnings.firstOrNull()?.let { say(it) }
                        prefs.update { s -> s.copy(recent = (listOf(p.versionId) + s.recent).distinct().take(5)) }
                        app.startActivity(r.intent)
                    }
                }
            } catch (c: CancellationException) { download.value = null; throw c
            } catch (ex: Exception) { download.value = DownloadState(p.versionId, "Failed", 0, 0, error = ex.message ?: "Error"); say(ex.message ?: "Launch failed") }
        }
    }

    private fun freshAccount(a: Account): Account {
        if (a.expiresAt - System.currentTimeMillis() > 120_000) return a
        val n = MicrosoftAuth.refresh(BuildConfig.MS_CLIENT_ID, a.msRefresh)
        store.upsert(n); accounts.value = store.all(); activeAccount.value = n
        return n
    }

    // ---------- accounts ----------
    val clientConfigured get() = BuildConfig.MS_CLIENT_ID.isNotBlank()

    fun startLogin() {
        if (!clientConfigured) { say("MS_CLIENT_ID is not set in gradle.properties (see README)"); return }
        loginJob?.cancel()
        loginJob = viewModelScope.launch {
            try {
                val dc = withContext(Dispatchers.IO) { MicrosoftAuth.requestDeviceCode(BuildConfig.MS_CLIENT_ID) }
                deviceCode.value = dc
                val acct = withContext(Dispatchers.IO) {
                    val (a, r) = MicrosoftAuth.pollForToken(BuildConfig.MS_CLIENT_ID, dc)
                    MicrosoftAuth.fullLogin(a, r)
                }
                store.upsert(acct); accounts.value = store.all(); activeAccount.value = acct
                say("Signed in as ${acct.name}")
            } catch (c: CancellationException) { throw c
            } catch (ex: Exception) { say(ex.message ?: "Sign-in failed")
            } finally { deviceCode.value = null }
        }
    }
    fun cancelLogin() { loginJob?.cancel(); deviceCode.value = null }
    fun setActive(uuid: String) { store.setActive(uuid); activeAccount.value = store.active() }
    fun removeAccount(uuid: String) { store.remove(uuid); accounts.value = store.all(); activeAccount.value = store.active() }

    // ---------- runtimes / files ----------
    fun importRuntime(uri: Uri, major: Int) = viewModelScope.launch {
        try {
            say("Importing Java $major…")
            runtimes.importArchive(app.contentResolver, uri, major)
            refreshLocal(); say("Java $major installed")
        } catch (e: Exception) { say(e.message ?: "Import failed") }
    }
    fun removeRuntime(major: Int) { runtimes.remove(major); refreshLocal() }

    fun importFiles(uris: List<Uri>, dir: File, exts: List<String>) = viewModelScope.launch(Dispatchers.IO) {
        dir.mkdirs(); var n = 0
        for (u in uris) {
            val name = app.contentResolver.query(u, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (c.moveToFirst() && i >= 0) c.getString(i) else null
            } ?: "file-${System.currentTimeMillis()}"
            if (exts.none { name.endsWith(it, true) }) { say("Skipped $name (expected ${exts.joinToString("/")})"); continue }
            val out = File(dir, File(name).name)
            app.contentResolver.openInputStream(u)?.use { i -> out.outputStream().use { i.copyTo(it) } }; n++
        }
        say("Imported $n file(s)")
    }

    fun clearPartialDownloads() = viewModelScope.launch(Dispatchers.IO) {
        var n = 0; paths.root.walkTopDown().filter { it.name.endsWith(".part") }.forEach { if (it.delete()) n++ }
        say("Removed $n partial file(s)")
    }
}
