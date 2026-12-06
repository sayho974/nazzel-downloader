package com.sayho.sayload.ui

import com.sayho.sayload.i18n.Tr
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sayho.sayload.data.Settings
import com.sayho.sayload.data.SettingsRepository
import com.sayho.sayload.ui.browser.BrowserScreen
import com.sayho.sayload.ui.downloads.DownloadsScreen
import com.sayho.sayload.ui.about.AboutScreen
import com.sayho.sayload.ui.home.HomeBus
import com.sayho.sayload.ui.home.HomeScreen
import com.sayho.sayload.ui.library.LibraryScreen
import com.sayho.sayload.ui.music.MusicScreen
import com.sayho.sayload.ui.playlist.PlaylistScreen
import com.sayho.sayload.ui.settings.SettingsScreen
import com.sayho.sayload.ui.theme.NazzelTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

object ChannelBus {
    val request = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

private val channelRequest = ChannelBus.request

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        askForNotificationPermission()
        val startTab = if (intent?.getBooleanExtra("open_downloads", false) == true) "downloads" else "home"
        channelRequest.value = intent?.getStringExtra("open_channel")
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = Settings())
            NazzelTheme(settings.theme) {
                NazzelRoot(settings, startTab)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        channelRequest.value = intent.getStringExtra("open_channel")
    }

    private fun askForNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("home", "الرئيسية", Icons.Filled.Home),
    TabItem("browser", "المتصفح", Icons.Filled.Language),
    TabItem("downloads", "التحميلات", Icons.Outlined.CloudDownload),
    TabItem("library", "مكتبتي", Icons.Filled.VideoLibrary),
    TabItem("settings", "الإعدادات", Icons.Filled.Settings)
)

@Composable
private fun NazzelRoot(settings: Settings, startTab: String) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val pendingChannel by channelRequest.collectAsStateWithLifecycle()
    LaunchedEffect(pendingChannel) {
        val target = pendingChannel
        if (!target.isNullOrBlank()) {
            navController.navigate("playlist?url=" + android.net.Uri.encode(target))
            channelRequest.value = null
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = {
                            if (tab.route == "home") HomeBus.requestReset()
                            if (currentRoute != tab.route) {
                                if (tab.route == "home") {
                                    // go straight back to Home without saving or restoring heavy state
                                    if (!navController.popBackStack("home", false)) {
                                        navController.navigate("home") {
                                            popUpTo(navController.graph.findStartDestination().id)
                                            launchSingleTop = true
                                        }
                                    }
                                } else {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = Tr.t(tab.label)) },
                        label = { Text(Tr.t(tab.label)) }
                    )
                }
            }
        }
    ) { padding ->
        androidx.compose.foundation.layout.Column(modifier = Modifier.padding(padding)) {
        com.sayho.sayload.ui.components.CrashBar()
        com.sayho.sayload.ui.components.UpdateBanner()
        NavHost(
            navController = navController,
            startDestination = startTab,
            modifier = Modifier.weight(1f)
        ) {
            composable("home") { HomeScreen(navController = navController) }
            composable("browser") { BrowserScreen() }
            composable("downloads") { DownloadsScreen() }
            composable("library") { LibraryScreen(onOpenMusic = { navController.navigate("music") }) }
            composable("music") { MusicScreen() }
            composable("settings") {
                SettingsScreen(
                    settings = settings,
                    onOpenAbout = { navController.navigate("about") },
                    onOpenLog = { navController.navigate("log") }
                )
            }
            composable("sites") { com.sayho.sayload.ui.home.SitesScreen(navController) }
            composable("log") { com.sayho.sayload.ui.log.LogScreen() }
            composable("about") { AboutScreen() }
            composable(
                route = "playlist?url={url}",
                arguments = listOf(navArgument("url") { type = NavType.StringType; defaultValue = "" })
            ) { PlaylistScreen() }
        }
        }
    }
}
