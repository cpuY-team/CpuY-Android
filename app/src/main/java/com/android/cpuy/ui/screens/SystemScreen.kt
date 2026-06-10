package com.android.cpuy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.android.cpuy.data.DeviceInfoProvider
import com.android.cpuy.data.SystemInfo
import com.android.cpuy.ui.components.InfoCard
import com.android.cpuy.ui.components.InfoRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun SystemScreen() {
    val context = LocalContext.current
    var info by remember { mutableStateOf<SystemInfo?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            info = withContext(Dispatchers.IO) { DeviceInfoProvider.getSystemInfo(context) }
            delay(5000)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            InfoCard("Device") {
                info?.let { si ->
                    InfoRow("Manufacturer", si.manufacturer)
                    InfoRow("Model", si.model)
                    InfoRow("Brand", si.brand)
                    InfoRow("Device", si.device)
                    InfoRow("Board", si.board)
                    InfoRow("Hardware", si.hardware)
                    InfoRow("Bootloader", si.bootloader)
                } ?: Text("Loading…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            InfoCard("Software") {
                info?.let { si ->
                    InfoRow("Android", si.androidVersion)
                    InfoRow("API Level", si.apiLevel.toString())
                    InfoRow("Build Number", si.buildNumber)
                    InfoRow("Security Patch", si.securityPatch)
                    InfoRow("Kernel", si.kernelVersion)
                }
            }
        }
        item {
            InfoCard("Runtime") {
                info?.let { si ->
                    InfoRow("Uptime", si.uptimeString)
                    if (si.runningApps > 0) InfoRow("Running Apps", si.runningApps.toString())
                    InfoRow("Java VM", si.javaVm)
                    InfoRow("Java Version", si.javaVersion)
                }
            }
        }
        item {
            InfoCard("Build Fingerprint") {
                info?.let { si ->
                    Text(si.fingerprint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
