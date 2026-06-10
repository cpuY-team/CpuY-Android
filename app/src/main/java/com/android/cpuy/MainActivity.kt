package com.android.cpuy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.android.cpuy.ui.screens.*
import com.android.cpuy.ui.theme.CpuYTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CpuYTheme {
                CpuYApp()
            }
        }
    }
}

private data class NavItem(val label: String, val icon: ImageVector)

private val navItems = listOf(
    NavItem("CPU",     Icons.Filled.Memory),
    NavItem("Memory",  Icons.Filled.Storage),
    NavItem("Battery", Icons.Filled.BatteryFull),
    NavItem("Storage", Icons.Filled.Folder),
    NavItem("Network", Icons.Filled.Wifi),
    NavItem("Display", Icons.Filled.PhoneAndroid),
    NavItem("System",  Icons.Filled.Info),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CpuYApp() {
    var selected by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(navItems[selected].label) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                navItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            when (selected) {
                0 -> CpuScreen()
                1 -> MemoryScreen()
                2 -> BatteryScreen()
                3 -> StorageScreen()
                4 -> NetworkScreen()
                5 -> DisplayScreen()
                6 -> SystemScreen()
            }
        }
    }
}
