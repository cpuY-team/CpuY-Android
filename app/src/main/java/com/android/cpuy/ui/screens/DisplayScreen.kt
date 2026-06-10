package com.android.cpuy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.android.cpuy.data.DeviceInfoProvider
import com.android.cpuy.data.DisplayInfo
import com.android.cpuy.ui.components.InfoCard
import com.android.cpuy.ui.components.InfoRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun DisplayScreen() {
    val context = LocalContext.current
    var info by remember { mutableStateOf<DisplayInfo?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            info = withContext(Dispatchers.IO) { DeviceInfoProvider.getDisplayInfo(context) }
            delay(5000)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            InfoCard("Resolution") {
                info?.let { di ->
                    InfoRow("Physical", "${di.widthPx} × ${di.heightPx} px")
                    InfoRow("Logical", "${di.widthDp} × ${di.heightDp} dp")
                    InfoRow("Aspect Ratio", run {
                        val g = gcd(di.widthPx, di.heightPx)
                        "${di.widthPx / g}:${di.heightPx / g}"
                    })
                    InfoRow("Pixel Count", "%,d MP".format(di.widthPx.toLong() * di.heightPx / 1_000_000))
                } ?: Text("Loading…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            InfoCard("Display Properties") {
                info?.let { di ->
                    InfoRow("Density", "${di.densityDpi} dpi  (${di.densityBucket})")
                    InfoRow("X DPI", "%.1f".format(di.xdpi))
                    InfoRow("Y DPI", "%.1f".format(di.ydpi))
                    InfoRow("Refresh Rate", "%.0f Hz".format(di.refreshRateHz))
                    if (di.supportedRefreshRates.size > 1)
                        InfoRow("Supported Rates",
                            di.supportedRefreshRates.joinToString(", ") { "%.0f Hz".format(it) })
                    InfoRow("Screen Size", "%.2f\"".format(di.diagonal))
                }
            }
        }
    }
}

private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
