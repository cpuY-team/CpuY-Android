package com.android.cpuy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.android.cpuy.data.ActiveNetworkInfo
import com.android.cpuy.data.DeviceInfoProvider
import com.android.cpuy.data.NetworkInterfaceInfo
import com.android.cpuy.data.formatBytes
import com.android.cpuy.ui.components.InfoCard
import com.android.cpuy.ui.components.InfoRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun NetworkScreen() {
    val context = LocalContext.current
    var interfaces by remember { mutableStateOf<List<NetworkInterfaceInfo>>(emptyList()) }
    var activeNet by remember { mutableStateOf<ActiveNetworkInfo?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            interfaces = withContext(Dispatchers.IO) { DeviceInfoProvider.getNetworkInterfaces() }
            activeNet = withContext(Dispatchers.IO) { DeviceInfoProvider.getActiveNetworkInfo(context) }
            delay(3000)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            InfoCard("Active Connection") {
                activeNet?.let { net ->
                    val color = if (net.isConnected) Color(0xFF69F0AE) else Color(0xFFFF5252)
                    InfoRow("Type", net.type, color)
                    InfoRow("Status", if (net.isConnected) "Connected" else "Disconnected", color)
                } ?: Text("Loading…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (interfaces.isNotEmpty()) {
            items(interfaces.size) { i ->
                val iface = interfaces[i]
                InfoCard(iface.name) {
                    if (iface.ipv4.isNotEmpty()) InfoRow("IPv4", iface.ipv4)
                    if (iface.ipv6.isNotEmpty()) InfoRow("IPv6", iface.ipv6)
                    if (iface.mac.isNotEmpty()) InfoRow("MAC", iface.mac)
                    if (iface.rxBytes > 0 || iface.txBytes > 0) {
                        Spacer(Modifier.height(4.dp))
                        InfoRow("↓ Received", formatBytes(iface.rxBytes))
                        InfoRow("↑ Sent", formatBytes(iface.txBytes))
                    }
                }
            }
        } else {
            item {
                InfoCard("Interfaces") {
                    Text("No active interfaces found",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
