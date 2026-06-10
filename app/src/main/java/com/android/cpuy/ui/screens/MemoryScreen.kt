package com.android.cpuy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.android.cpuy.data.DetailedMemInfo
import com.android.cpuy.data.DeviceInfoProvider
import com.android.cpuy.data.MemoryInfo
import com.android.cpuy.data.formatBytes
import com.android.cpuy.data.formatKb
import com.android.cpuy.ui.components.InfoCard
import com.android.cpuy.ui.components.InfoRow
import com.android.cpuy.ui.components.UsageBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun MemoryScreen() {
    val context = LocalContext.current
    var info by remember { mutableStateOf<MemoryInfo?>(null) }
    var detailed by remember { mutableStateOf<DetailedMemInfo?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            info = withContext(Dispatchers.IO) { DeviceInfoProvider.getMemoryInfo(context) }
            detailed = withContext(Dispatchers.IO) { DeviceInfoProvider.getDetailedMemInfo() }
            delay(2000)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            InfoCard("RAM Usage") {
                info?.let { mi ->
                    val frac = if (mi.totalBytes > 0) mi.usedBytes.toFloat() / mi.totalBytes else 0f
                    val color = when {
                        frac > 0.85f -> Color(0xFFFF5252)
                        frac > 0.65f -> Color(0xFFFFB300)
                        else -> MaterialTheme.colorScheme.primary
                    }
                    UsageBar("RAM", frac, "${formatBytes(mi.usedBytes)} / ${formatBytes(mi.totalBytes)}", color)
                    if (mi.lowMemory) {
                        Spacer(Modifier.height(6.dp))
                        Text("⚠ Low Memory", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF5252))
                    }
                } ?: Text("Loading…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            InfoCard("RAM Details") {
                info?.let { mi ->
                    InfoRow("Total", formatBytes(mi.totalBytes))
                    InfoRow("Used", formatBytes(mi.usedBytes))
                    InfoRow("Available", formatBytes(mi.availBytes))
                    InfoRow("Low Memory Threshold", formatBytes(mi.threshold))
                }
                detailed?.let { d ->
                    if (d.buffersKb > 0) InfoRow("Buffers", formatKb(d.buffersKb))
                    if (d.cachedKb > 0) InfoRow("Cached", formatKb(d.cachedKb))
                    if (d.activeKb > 0) InfoRow("Active", formatKb(d.activeKb))
                    if (d.inactiveKb > 0) InfoRow("Inactive", formatKb(d.inactiveKb))
                    if (d.dirtyKb > 0) InfoRow("Dirty", formatKb(d.dirtyKb))
                }
            }
        }
        item {
            InfoCard("Swap") {
                detailed?.let { d ->
                    if (d.swapTotalKb > 0L) {
                        val frac = if (d.swapTotalKb > 0) (d.swapTotalKb - d.swapFreeKb).toFloat() / d.swapTotalKb else 0f
                        UsageBar("Swap",  frac,
                            "${formatKb(d.swapTotalKb - d.swapFreeKb)} / ${formatKb(d.swapTotalKb)}")
                        Spacer(Modifier.height(4.dp))
                        InfoRow("Total Swap", formatKb(d.swapTotalKb))
                        InfoRow("Free Swap", formatKb(d.swapFreeKb))
                        InfoRow("Swap Cached", formatKb(d.swapCachedKb))
                    } else {
                        Text("No swap configured", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } ?: Text("Loading…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
