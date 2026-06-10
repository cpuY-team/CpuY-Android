package com.android.cpuy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.android.cpuy.data.CpuInfo
import com.android.cpuy.data.DeviceInfoProvider
import com.android.cpuy.data.ThermalZone
import com.android.cpuy.ui.components.InfoCard
import com.android.cpuy.ui.components.InfoRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun CpuScreen() {
    var cpuInfo by remember { mutableStateOf<CpuInfo?>(null) }
    var thermalZones by remember { mutableStateOf<List<ThermalZone>>(emptyList()) }

    LaunchedEffect(Unit) {
        cpuInfo = withContext(Dispatchers.IO) { DeviceInfoProvider.getCpuInfo() }
        while (true) {
            thermalZones = withContext(Dispatchers.IO) { DeviceInfoProvider.getThermalZones() }
            delay(3000)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            InfoCard("Processor") {
                cpuInfo?.let { info ->
                    InfoRow("Model", info.model)
                    InfoRow("Hardware", info.hardware)
                    InfoRow("Cores", info.coreCount.toString())
                    info.minFreqMHz?.let { InfoRow("Min Frequency", "$it MHz") }
                    info.maxFreqMHz?.let { InfoRow("Max Frequency", "$it MHz") }
                    InfoRow("Primary ABI", info.supportedAbis.firstOrNull() ?: "—")
                    if (info.supportedAbis.size > 1)
                        InfoRow("All ABIs", info.supportedAbis.joinToString(", "))
                } ?: Text("Loading…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (thermalZones.isNotEmpty()) {
            item {
                InfoCard("Thermal Zones") {
                    thermalZones.forEach { zone ->
                        val color = when {
                            zone.tempCelsius > 60f -> Color(0xFFFF5252)
                            zone.tempCelsius > 45f -> Color(0xFFFFB300)
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        InfoRow(zone.type, "%.1f °C".format(zone.tempCelsius), color)
                    }
                }
            }
        }
        if ((cpuInfo?.features?.size ?: 0) > 0) {
            item {
                InfoCard("CPU Features") {
                    val highlighted = setOf("neon", "aes", "sha1", "sha2", "crc32", "fp",
                        "asimd", "sve", "dotprod", "i8mm", "bf16", "avx", "sse4_1", "sse4_2")
                    cpuInfo?.features?.take(40)?.forEach { f ->
                        val hi = f.lowercase() in highlighted
                        InfoRow(f, if (hi) "★" else "✓",
                            if (hi) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val extra = (cpuInfo?.features?.size ?: 0) - 40
                    if (extra > 0)
                        Text("+$extra more", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
