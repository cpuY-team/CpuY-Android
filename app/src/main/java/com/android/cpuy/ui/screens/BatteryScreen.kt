package com.android.cpuy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.android.cpuy.data.BatteryInfo
import com.android.cpuy.data.DeviceInfoProvider
import com.android.cpuy.ui.components.InfoCard
import com.android.cpuy.ui.components.InfoRow
import com.android.cpuy.ui.components.UsageBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun BatteryScreen() {
    val context = LocalContext.current
    var info by remember { mutableStateOf<BatteryInfo?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            info = withContext(Dispatchers.IO) { DeviceInfoProvider.getBatteryInfo(context) }
            delay(2000)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            InfoCard("Charge") {
                info?.let { bi ->
                    val battColor = when {
                        bi.percent < 20 -> Color(0xFFFF5252)
                        bi.percent < 40 -> Color(0xFFFFB300)
                        else -> Color(0xFF69F0AE)
                    }
                    UsageBar("Battery", bi.percent / 100f, "${bi.percent}%", battColor)
                    Spacer(Modifier.height(6.dp))
                    val statusColor = if (bi.isCharging) Color(0xFF69F0AE)
                                      else MaterialTheme.colorScheme.onSurfaceVariant
                    Text(
                        text = if (bi.isCharging) "⚡ ${bi.status} · ${bi.plugType}" else bi.status,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor
                    )
                } ?: Text("Loading…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            InfoCard("Power") {
                info?.let { bi ->
                    val voltV = bi.voltageMillivolts / 1000f
                    val currentA = abs(bi.currentMicroamps) / 1_000_000f
                    val powerW = voltV * currentA
                    InfoRow("Voltage", "%.3f V".format(voltV))
                    if (bi.currentMicroamps != 0) {
                        val sign = if (bi.currentMicroamps > 0) "+" else "−"
                        InfoRow("Current", "$sign%.1f mA".format(abs(bi.currentMicroamps) / 1000f))
                        InfoRow("Power", "%.2f W".format(powerW))
                    }
                    InfoRow("Temperature", "%.1f °C".format(bi.temperatureCelsius))
                }
            }
        }
        item {
            InfoCard("Health") {
                info?.let { bi ->
                    InfoRow("Health", bi.health)
                    InfoRow("Technology", bi.technology)
                    if (bi.cycleCount > 0) InfoRow("Cycle Count", bi.cycleCount.toString())
                    InfoRow("Plug Type", bi.plugType)
                }
            }
        }
    }
}
