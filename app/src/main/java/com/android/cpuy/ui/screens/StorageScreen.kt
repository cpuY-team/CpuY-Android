package com.android.cpuy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.android.cpuy.data.DeviceInfoProvider
import com.android.cpuy.data.VolumeInfo
import com.android.cpuy.data.formatBytes
import com.android.cpuy.ui.components.InfoCard
import com.android.cpuy.ui.components.InfoRow
import com.android.cpuy.ui.components.UsageBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun StorageScreen() {
    var volumes by remember { mutableStateOf<List<VolumeInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        while (true) {
            volumes = withContext(Dispatchers.IO) { DeviceInfoProvider.getStorageInfo() }
            delay(5000)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        items(volumes.size) { i ->
            val vol = volumes[i]
            InfoCard(vol.label) {
                val color = when {
                    vol.usagePercent > 0.9f -> Color(0xFFFF5252)
                    vol.usagePercent > 0.75f -> Color(0xFFFFB300)
                    else -> MaterialTheme.colorScheme.primary
                }
                UsageBar("Used", vol.usagePercent,
                    "${formatBytes(vol.usedBytes)} / ${formatBytes(vol.totalBytes)}", color)
                Spacer(Modifier.height(8.dp))
                InfoRow("Total", formatBytes(vol.totalBytes))
                InfoRow("Used", formatBytes(vol.usedBytes))
                InfoRow("Free", formatBytes(vol.freeBytes))
                InfoRow("Usage", "%.1f%%".format(vol.usagePercent * 100))
                InfoRow("Path", vol.path)
            }
        }
        if (volumes.isEmpty()) {
            item {
                InfoCard("Storage") {
                    Text("Loading…", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
