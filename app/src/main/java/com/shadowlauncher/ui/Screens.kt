package com.shadowlauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.shadowlauncher.BuildConfig
import com.shadowlauncher.R
import com.shadowlauncher.data.*
import com.shadowlauncher.game.DeviceCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private fun fmtBytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.2f GB".format(b / 1073741824.0)
    b >= 1L shl 20 -> "%.1f MB".format(b / 1048576.0)
    else -> "${b / 1024} KB"
}

@Composable
fun Heading(text: String) = Text(text, fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)

// =============================== HOME ===============================
@Composable
fun HomeScreen(vm: AppViewModel, go: (String) -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.activeProfile.collectAsStateWithLifecycle()
    val installed by vm.installed.collectAsStateWithLifecycle()
    val dl by vm.download.collectAsStateWithLifecycle()
    val acct by vm.activeAccount.collectAsStateWithLifecycle()
    val news by vm.news.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val busy = dl != null && dl?.error == null

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResourceVec(), null, tint = Color.Unspecified, modifier = Modifier.size(44.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("SHADOW LAUNCHER", fontWeight = FontWeight.Black, fontSize = 20.sp, letterSpacing = 2.sp)
                    Text("PLAY · EXPLORE · SURVIVE", color = Grey, fontSize = 11.sp, letterSpacing = 3.sp)
                }
            }
        }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(DarkRed), contentAlignment = Alignment.Center) {
                        Text((acct?.name?.firstOrNull() ?: '?').uppercase(), fontWeight = FontWeight.Black, fontSize = 22.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.welcome), color = Grey, fontSize = 12.sp)
                        Text(acct?.name ?: "Not signed in", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                    if (acct == null) Button(onClick = { go("accounts") }) { Text("Sign in") }
                }
            }
        }
        item {
            Panel {
                Title("Profile · ${profile.name}")
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(profile.versionId.ifEmpty { "Select Minecraft version" }, Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        installed.forEach { v -> DropdownMenuItem({ Text(v) }, { vm.setProfileVersion(v); menu = false }) }
                        DropdownMenuItem({ Text("Install more versions…", color = Red) }, { menu = false; go("versions") })
                    }
                }
                if (profile.versionId.isNotEmpty()) {
                    val ctx = LocalContext.current
                    val check = remember(profile.versionId, s.ramMb, s.lowEnd, installed) {
                        runCatching {
                            if (profile.versionId in installed) DeviceCheck.assess(ctx, com.shadowlauncher.game.GameLauncher.javaMajor(vm.paths, profile.versionId), com.shadowlauncher.game.GameLauncher.effectiveRam(profile, s)) else null
                        }.getOrNull()
                    }
                    check?.blockers?.forEach { Text("⛔ $it", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    check?.warnings?.forEach { Text("⚠ $it", color = Color(0xFFFFB74D), fontSize = 12.sp) }
                }
            }
        }
        item { PlayButton(enabled = !busy, lowEnd = s.lowEnd, onClick = vm::play) }
        dl?.let { d ->
            item {
                Panel {
                    Title(if (d.error != null) "Download failed" else "Downloading · ${d.title}")
                    if (d.error != null) {
                        Text(d.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                        TextButton(onClick = vm::dismissDownload) { Text("Dismiss") }
                    } else {
                        Text(d.phase, color = Grey, fontSize = 13.sp)
                        LinearProgressIndicator(progress = { if (d.total > 0) (d.done.toFloat() / d.total).coerceIn(0f, 1f) else 0f },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Red, trackColor = Color(0xFF2A0000))
                        Row {
                            Text("${fmtBytes(d.done)} / ${if (d.total > 0) fmtBytes(d.total) else "?"}", fontSize = 12.sp, color = Grey, modifier = Modifier.weight(1f))
                            Text("${fmtBytes(d.bytesPerSec)}/s", fontSize = 12.sp, color = Grey)
                        }
                        TextButton(onClick = vm::cancelDownload) { Text("Cancel") }
                    }
                }
            }
        }
        if (s.recent.isNotEmpty()) item {
            Panel {
                Title(stringResource(R.string.recent))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    s.recent.forEach { v ->
                        AssistChip(onClick = { if (v in installed) vm.setProfileVersion(v) }, label = { Text(v) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1A0000), labelColor = Color.White))
                    }
                }
            }
        }
        item { Title(stringResource(R.string.news)) }
        when (val n = news) {
            is Load.Loading -> item { CircularProgressIndicator(color = Red) }
            is Load.Err -> item { Panel { Text("Couldn't load news: ${n.msg}", color = Grey); TextButton(onClick = { vm.loadNews() }) { Text("Retry") } } }
            is Load.Ok -> items(n.v) { it ->
                Panel {
                    Text(it.title, fontWeight = FontWeight.Bold)
                    Text("${it.type} · ${it.version}", color = Red, fontSize = 11.sp)
                    Text(it.text, color = Grey, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable private fun painterResourceVec() = androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground)

@Composable
fun PlayButton(enabled: Boolean, lowEnd: Boolean, onClick: () -> Unit) {
    val glow = if (lowEnd) 0.6f else {
        val t = rememberInfiniteTransition(label = "glow")
        t.animateFloat(0.35f, 0.9f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g").value
    }
    Box(Modifier.fillMaxWidth().height(84.dp)
        .border(2.dp, Red.copy(alpha = glow), RoundedCornerShape(20.dp))
        .clip(RoundedCornerShape(20.dp))
        .background(Brush.horizontalGradient(listOf(DarkRed, MaterialTheme.colorScheme.primary)).let { if (enabled) it else Brush.horizontalGradient(listOf(Color(0xFF2A2A2A), Color(0xFF333333))) })
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, null, Modifier.size(38.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.play), fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
        }
    }
}

// =============================== VERSIONS ===============================
@Composable
fun VersionsScreen(vm: AppViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    val installed by vm.installed.collectAsStateWithLifecycle()
    val manifest by vm.manifest.collectAsStateWithLifecycle()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val active by vm.activeProfile.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    var newProfile by remember { mutableStateOf(false) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Versions & profiles")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Available", "Installed", "Profiles").forEachIndexed { i, t -> FilterChip(tab == i, { tab = i }, { Text(t) }) }
        }
        when (tab) {
            0 -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(s.showSnapshots, { c -> vm.prefs.update { it.copy(showSnapshots = c) } }); Spacer(Modifier.width(8.dp)); Text("Show snapshots", fontSize = 13.sp)
                    Spacer(Modifier.weight(1f)); IconButton({ vm.loadManifest() }) { Icon(Icons.Default.Refresh, "Refresh") }
                }
                when (val m = manifest) {
                    is Load.Loading -> CircularProgressIndicator(color = Red)
                    is Load.Err -> Panel { Text("Couldn't load the version list: ${m.msg}", color = Grey) }
                    is Load.Ok -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MojangApi.supported(m.v, s.showSnapshots), key = { it.id }) { e ->
                            Panel {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) { Text(e.id, fontWeight = FontWeight.Bold); Text("${e.type} · ${e.releaseTime.take(10)}", color = Grey, fontSize = 12.sp) }
                                    if (e.id in installed) Text("Installed", color = Red, fontSize = 12.sp) else Button({ vm.install(e) }) { Text("Install") }
                                }
                            }
                        }
                    }
                }
            }
            1 -> if (installed.isEmpty()) Panel { Text("Nothing installed yet. Use the Available tab.", color = Grey) } else LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(installed, key = { it }) { id ->
                    val isVanilla = remember(id) { runCatching { !JSONObjectHasParent(vm.paths, id) }.getOrDefault(true) }
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(id, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            TextButton({ vm.setProfileVersion(id) }) { Text("Use") }
                            IconButton({ vm.deleteVersion(id) }) { Icon(Icons.Default.Delete, "Delete", tint = Grey) }
                        }
                        if (isVanilla) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ vm.installFabric(id) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+ Fabric", fontSize = 12.sp) }
                            OutlinedButton({ vm.installForgeLike(false, id) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+ Forge", fontSize = 12.sp) }
                            OutlinedButton({ vm.installForgeLike(true, id) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+ NeoForge", fontSize = 12.sp) }
                        }
                    }
                }
            }
            2 -> {
                Button({ newProfile = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("New profile") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(profiles, key = { it.id }) { p ->
                        Panel {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(p.id == active.id, { vm.selectProfile(p.id) })
                                Column(Modifier.weight(1f)) { Text(p.name, fontWeight = FontWeight.Bold); Text(p.versionId.ifEmpty { "no version" }, color = Grey, fontSize = 12.sp) }
                                IconButton({ vm.deleteProfile(p.id) }) { Icon(Icons.Default.Delete, "Delete", tint = Grey) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (newProfile) {
        var name by remember { mutableStateOf("") }
        var ver by remember { mutableStateOf(installed.firstOrNull() ?: "") }
        var open by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { newProfile = false }, title = { Text("New profile") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                Box { OutlinedButton({ open = true }) { Text(ver.ifEmpty { "Pick installed version" }) }
                    DropdownMenu(open, { open = false }) { installed.forEach { v -> DropdownMenuItem({ Text(v) }, { ver = v; open = false }) } } }
                Text("Each profile has its own worlds, mods, resource packs and screenshots.", color = Grey, fontSize = 12.sp)
            } },
            confirmButton = { TextButton({ vm.addProfile(name, ver); newProfile = false }, enabled = name.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton({ newProfile = false }) { Text("Cancel") } })
    }
}

private fun JSONObjectHasParent(paths: Paths, id: String): Boolean =
    org.json.JSONObject(File(paths.versionDir(id), "$id.json").readText()).optString("inheritsFrom").isNotEmpty()

// =============================== LIBRARY ===============================
@Composable
fun LibraryScreen(vm: AppViewModel) {
    val p by vm.activeProfile.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    val dir = remember(p.id) { vm.paths.profileDir(p.id) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Library · ${p.name}")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Screenshots", "Resource packs", "Mods", "Crash logs").forEachIndexed { i, t -> FilterChip(tab == i, { tab = i }, { Text(t) }) }
        }
        when (tab) {
            0 -> Screenshots(File(dir, "screenshots"))
            1 -> FileList(vm, File(dir, "resourcepacks"), listOf(".zip"), "Import resource pack (.zip)")
            2 -> FileList(vm, File(dir, "mods"), listOf(".jar"), "Import mod (.jar)")
            3 -> CrashLogs(dir)
        }
    }
}

@Composable
private fun Screenshots(dir: File) {
    var files by remember(dir) { mutableStateOf(dir.listFiles { f -> f.extension.lowercase() in listOf("png", "jpg") }?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    var open by remember { mutableStateOf<File?>(null) }
    if (files.isEmpty()) { Panel { Text("No screenshots yet. Press F2 in game.", color = Grey) }; return }
    LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(files, key = { it.path }) { f ->
            val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, f) {
                value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull() }
            }
            Box(Modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1A1A1A)).clickable { open = f }) {
                bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
    open?.let { f ->
        AlertDialog({ open = null }, title = { Text(f.name, fontSize = 14.sp) },
            text = { val b = remember(f) { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() }
                b?.let { Image(it, null, Modifier.fillMaxWidth()) } },
            confirmButton = { TextButton({ open = null }) { Text("Close") } },
            dismissButton = { TextButton({ f.delete(); files = files - f; open = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } })
    }
}

@Composable
private fun FileList(vm: AppViewModel, dir: File, exts: List<String>, importLabel: String) {
    var files by remember(dir) { mutableStateOf(dir.listFiles()?.sortedBy { it.name } ?: emptyList()) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importFiles(uris, dir, exts)
    }
    LaunchedEffect(dir) { while (true) { kotlinx.coroutines.delay(1500); files = dir.listFiles()?.sortedBy { it.name } ?: emptyList() } }
    Button({ pick.launch(arrayOf("*/*")) }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(importLabel) }
    if (files.isEmpty()) Panel { Text("Nothing here yet.", color = Grey) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(files, key = { it.path }) { f ->
            Panel { Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(fmtBytes(f.length()), color = Grey, fontSize = 12.sp) }
                IconButton({ f.delete(); files = files - f }) { Icon(Icons.Default.Delete, "Delete", tint = Grey) }
            } }
        }
    }
}

@Composable
private fun CrashLogs(dir: File) {
    val logs = remember(dir) {
        (File(dir, "crash-reports").listFiles()?.toList() ?: emptyList()) +
            listOf(File(dir, "logs/latest.log"), File(dir, "logs/shadow-launch.log")).filter { it.isFile }
    }.sortedByDescending { it.lastModified() }
    var open by remember { mutableStateOf<File?>(null) }
    if (logs.isEmpty()) Panel { Text("No logs or crash reports. Good.", color = Grey) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(logs, key = { it.path }) { f -> Panel(Modifier.clickable { open = f }) { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(java.util.Date(f.lastModified()).toString(), color = Grey, fontSize = 12.sp) } }
    }
    open?.let { f ->
        AlertDialog({ open = null }, title = { Text(f.name, fontSize = 14.sp) },
            text = { Text(f.readText().takeLast(20000), fontSize = 10.sp, lineHeight = 13.sp, modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 420.dp)) },
            confirmButton = { TextButton({ open = null }) { Text("Close") } })
    }
}

// =============================== ACCOUNTS ===============================
@Composable
fun AccountsScreen(vm: AppViewModel) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val active by vm.activeAccount.collectAsStateWithLifecycle()
    val dc by vm.deviceCode.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Accounts")
        Panel {
            Text("Sign in with the official Microsoft page. SHADOW LAUNCHER never sees your password; tokens are stored encrypted on this device and sent only to Microsoft/Mojang.", color = Grey, fontSize = 13.sp)
            if (!vm.clientConfigured) Text("Developer setup needed: set MS_CLIENT_ID in gradle.properties (README step 2).", color = Color(0xFFFFB74D), fontSize = 13.sp)
            Button({ vm.startLogin() }, enabled = dc == null) { Icon(Icons.Default.Person, null); Spacer(Modifier.width(6.dp)); Text("Add Microsoft account") }
        }
        dc?.let { d ->
            Panel {
                Title("Enter this code")
                Text(d.userCode, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                Text("Open ${d.verificationUri} and type the code. Waiting…", color = Grey, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", d.userCode))
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.verificationUri)))
                    }) { Text("Copy code & open") }
                    TextButton({ vm.cancelLogin() }) { Text("Cancel") }
                }
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = Red)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(accounts, key = { it.uuid }) { a ->
                Panel { Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(a.uuid == active?.uuid, { vm.setActive(a.uuid) })
                    Column(Modifier.weight(1f)) { Text(a.name, fontWeight = FontWeight.Bold); Text(a.uuid, color = Grey, fontSize = 10.sp) }
                    IconButton({ vm.removeAccount(a.uuid) }) { Icon(Icons.Default.Delete, "Remove", tint = Grey) }
                } }
            }
        }
    }
}

// =============================== SETTINGS ===============================
@Composable
fun SettingsScreen(vm: AppViewModel, requestNotifPermission: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val majors by vm.runtimeMajors.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val maxRam = remember { DeviceCheck.maxGameRamMb(ctx) }
    val totalRam = remember { DeviceCheck.totalRamMb(ctx) }
    var pendingMajor by remember { mutableIntStateOf(17) }
    val pickRuntime = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) vm.importRuntime(u, pendingMajor) }
    var size by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(s.externalStorage) { size = withContext(Dispatchers.IO) { vm.paths.root.walkTopDown().filter { it.isFile }.sumOf { it.length() } } }
    var langMenu by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Heading("Settings") }
        item { Panel {
            Title("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                accents.forEachIndexed { i, (n, c) ->
                    Box(Modifier.size(40.dp).clip(CircleShape).background(c).border(if (s.accent == i) 3.dp else 0.dp, Color.White, CircleShape)
                        .clickable { vm.prefs.update { it.copy(accent = i) } })
                }
            }
            Text(accents.getOrElse(s.accent) { accents[0] }.first, color = Grey, fontSize = 12.sp)
            Title("Language")
            Box { OutlinedButton({ langMenu = true }) { Text(when (s.language) { "en" -> "English"; "es" -> "Español"; else -> "System default" }) }
                DropdownMenu(langMenu, { langMenu = false }) {
                    listOf("system" to "System default", "en" to "English", "es" to "Español").forEach { (code, label) ->
                        DropdownMenuItem({ Text(label) }, {
                            langMenu = false; vm.prefs.update { it.copy(language = code) }
                            AppCompatDelegate.setApplicationLocales(if (code == "system") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(code))
                        })
                    }
                } }
        } }
        item { Panel {
            Title("Performance")
            Text("Device RAM: $totalRam MB · recommended game RAM: ${DeviceCheck.recommendedRamMb(ctx)} MB", color = Grey, fontSize = 12.sp)
            Text("Game RAM: ${s.ramMb} MB")
            Slider(s.ramMb.toFloat().coerceIn(512f, maxRam.toFloat()), { v -> vm.prefs.update { it.copy(ramMb = (v / 256).toInt() * 256) } }, valueRange = 512f..maxRam.toFloat().coerceAtLeast(768f), steps = ((maxRam - 512) / 256 - 1).coerceAtLeast(0))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Low-end device profile"); Text("Caps RAM at 1 GB, renders at ≤70%, 2 download threads, no animations.", color = Grey, fontSize = 12.sp) }
                Switch(s.lowEnd, { c -> vm.prefs.update { it.copy(lowEnd = c) } })
            }
            Text("Render resolution: ${(s.resScale * 100).toInt()}%")
            Slider(s.resScale, { v -> vm.prefs.update { it.copy(resScale = (v * 20).toInt() / 20f) } }, valueRange = 0.4f..1f)
            if (totalRam < 3500) Text("Tip: with under 3.5 GB RAM, prefer 1.8.9–1.16.5 and enable the low-end profile.", color = Color(0xFFFFB74D), fontSize = 12.sp)
        } }
        item { Panel {
            Title("Java runtimes")
            Text("Import an arm64 Linux JRE as .tar.xz/.tar.gz. Minecraft ≤1.16 uses Java 8, 1.17–1.20.4 uses 17, 1.20.5+ uses 21.", color = Grey, fontSize = 12.sp)
            listOf(8, 17, 21).forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Java $m", Modifier.weight(1f)); Text(if (m in majors) "installed" else "missing", color = if (m in majors) Color(0xFF6BD36B) else Grey, fontSize = 12.sp)
                    TextButton({ pendingMajor = m; pickRuntime.launch(arrayOf("*/*")) }) { Text("Import") }
                    if (m in majors) IconButton({ vm.removeRuntime(m) }) { Icon(Icons.Default.Delete, "Remove", tint = Grey) }
                }
            }
        } }
        item { Panel {
            Title("Game")
            OutlinedTextField(s.jvmArgs, { v -> vm.prefs.update { it.copy(jvmArgs = v) } }, label = { Text("Extra JVM arguments") }, modifier = Modifier.fillMaxWidth())
            Text("Applied to every profile. Profiles also have their own game directory.", color = Grey, fontSize = 12.sp)
        } }
        item { Panel {
            Title("Storage")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Use external app storage"); Text("Off = internal storage. Switching does not move existing files.", color = Grey, fontSize = 12.sp) }
                Switch(s.externalStorage, { c -> vm.prefs.update { it.copy(externalStorage = c) } })
            }
            Text(vm.paths.root.path, color = Grey, fontSize = 11.sp)
            Text(if (size < 0) "Calculating size…" else "Used: ${fmtBytes(size)}", fontSize = 13.sp)
            OutlinedButton({ vm.clearPartialDownloads() }) { Text("Clear unfinished downloads") }
        } }
        item { Panel {
            Title("Notifications")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Notify when downloads finish", Modifier.weight(1f))
                Switch(s.notifications, { c -> vm.prefs.update { it.copy(notifications = c) }; if (c) requestNotifPermission() })
            }
        } }
        item { Panel {
            Title("About")
            Text("SHADOW LAUNCHER ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold)
            Text("Unofficial launcher. Not affiliated with Mojang Studios or Microsoft. Minecraft is a trademark of Mojang. A purchased Java Edition account is required.", color = Grey, fontSize = 12.sp)
            Button({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.DISCORD_URL))) }) { Text("Join our Discord") }
        } }
    }
}
