package com.shadowlauncher

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.shadowlauncher.ui.*

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = viewModel()
            val s by vm.settings.collectAsStateWithLifecycle()
            val nav = rememberNavController()
            val snack = remember { SnackbarHostState() }
            val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }
            // Re-scan after returning from the game/installer process.
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshLocal() }

            ShadowTheme(s.accent) {
                ShadowBackground {
                    val items = listOf(
                        Triple("home", R.string.nav_home, Icons.Default.Home),
                        Triple("versions", R.string.nav_versions, Icons.Default.List),
                        Triple("library", R.string.nav_library, Icons.Default.AccountBox),
                        Triple("accounts", R.string.nav_accounts, Icons.Default.Person),
                        Triple("settings", R.string.nav_settings, Icons.Default.Settings),
                    )
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snack) },
                        bottomBar = {
                            NavigationBar(containerColor = Color(0xF2080808)) {
                                val cur = nav.currentBackStackEntryAsState().value?.destination?.route
                                items.forEach { (route, label, icon) ->
                                    NavigationBarItem(cur == route, {
                                        nav.navigate(route) { popUpTo("home"); launchSingleTop = true }
                                    }, { Icon(icon, null) }, label = { Text(stringResource(label)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.White, indicatorColor = DarkRed,
                                            selectedTextColor = Color.White, unselectedIconColor = Grey, unselectedTextColor = Grey))
                                }
                            }
                        },
                    ) { pad ->
                        NavHost(nav, "home", Modifier.padding(pad)) {
                            composable("home") { HomeScreen(vm) { nav.navigate(it) { popUpTo("home"); launchSingleTop = true } } }
                            composable("versions") { VersionsScreen(vm) }
                            composable("library") { LibraryScreen(vm) }
                            composable("accounts") { AccountsScreen(vm) }
                            composable("settings") {
                                SettingsScreen(vm) { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }
                            }
                        }
                    }
                }
            }
        }
    }
}
