package com.cpuYteam.cpuycheapdeviceedition

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.saveable.rememberSaveable
import com.cpuYteam.cpuycheapdeviceedition.screens.AboutScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.AccessibilityScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.BatteryScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.DisplayScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.EncyclopediaScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.HistoryScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.InfoScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.MediaScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.MoreScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.NetworkScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.PerformanceScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.RootScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.SecurityScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.SensorsScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.StatusNotificationScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.StorageScreen
import com.cpuYteam.cpuycheapdeviceedition.screens.SubRoute
import com.cpuYteam.cpuycheapdeviceedition.system.HistoryStore
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootManager
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootPrefs
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.CpuYCheapDeviceEditionTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CpuYCheapDeviceEditionTheme {
                CpuYApp()
            }
        }
    }
}

private enum class Tab(@param:StringRes val label: Int, val icon: ImageVector) {
    Info(R.string.tab_info, Icons.Filled.PhoneAndroid),
    Battery(R.string.tab_battery, Icons.Filled.BatteryFull),
    Storage(R.string.tab_storage, Icons.Filled.Storage),
    Performance(R.string.tab_performance, Icons.Filled.Memory),
    More(R.string.tab_more, Icons.Filled.MoreHoriz),
}

/**
 * The counterpart to the iOS `MainTabView`.
 *
 * Only the More tab pushes anything, and only one level deep, so the whole navigation state is a
 * selected tab plus an optional pushed route — no navigation library needed.
 */
@Composable
fun CpuYApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.Info.name) }
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val currentTab = Tab.valueOf(tab)
    val currentSub = sub?.let { runCatching { SubRoute.valueOf(it) }.getOrNull() }

    BackHandler(enabled = currentSub != null) { sub = null }

    // History keeps building while the app is open, whether or not the user is on the History
    // screen and whether or not the status notification is switched on. The store throttles to one
    // sample a minute, so the short poll here only decides how promptly a new minute is noticed.
    LaunchedEffect(Unit) {
        while (isActive) {
            withContext(Dispatchers.IO) { HistoryStore.record(context) }
            delay(30_000)
        }
    }

    // If the user left root switched on, re-establish it once at launch so the root-only rows are
    // there when they arrive rather than after a visit to the Root screen. This is the only place
    // that can prompt without a tap, and only for someone who already opted in.
    LaunchedEffect(Unit) {
        // The preference read is the first touch of this SharedPreferences file, which means disk
        // IO — cheap, but not free, and not something to do on the frame that draws the app.
        if (withContext(Dispatchers.IO) { RootPrefs.isEnabled(context) }) {
            RootManager.requestRoot(context)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { entry ->
                    val label = stringResource(entry.label)
                    NavigationBarItem(
                        selected = entry == currentTab && currentSub == null,
                        onClick = {
                            sub = null
                            tab = entry.name
                        },
                        icon = { Icon(entry.icon, contentDescription = label) },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            if (currentSub != null) {
                val back = { sub = null }
                when (currentSub) {
                    SubRoute.History -> HistoryScreen(onBack = back)
                    SubRoute.Network -> NetworkScreen(onBack = back)
                    SubRoute.Display -> DisplayScreen(onBack = back)
                    SubRoute.Security -> SecurityScreen(onBack = back)
                    SubRoute.Sensors -> SensorsScreen(onBack = back)
                    SubRoute.Accessibility -> AccessibilityScreen(onBack = back)
                    SubRoute.Media -> MediaScreen(onBack = back)
                    SubRoute.Root -> RootScreen(onBack = back)
                    SubRoute.StatusNotification -> StatusNotificationScreen(onBack = back)
                    SubRoute.Encyclopedia -> EncyclopediaScreen(onBack = back)
                    SubRoute.About -> AboutScreen(onBack = back)
                }
            } else {
                when (currentTab) {
                    Tab.Info -> InfoScreen()
                    Tab.Battery -> BatteryScreen()
                    Tab.Storage -> StorageScreen()
                    Tab.Performance -> PerformanceScreen()
                    Tab.More -> MoreScreen(onNavigate = { route -> sub = route.name })
                }
            }
        }
    }
}
