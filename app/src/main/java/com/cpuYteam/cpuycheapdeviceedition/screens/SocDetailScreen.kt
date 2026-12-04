package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.CpuInfo
import com.cpuYteam.cpuycheapdeviceedition.system.Soc
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import com.cpuYteam.cpuycheapdeviceedition.system.formatFrequency
import com.cpuYteam.cpuycheapdeviceedition.ui.HeroHeader
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The counterpart to the iOS `DeviceDetailView`.
 *
 * When the chip on screen is the one in your hand, the catalog figures are followed by what the
 * device is actually reporting right now — the reference spec next to the live silicon.
 */
@Composable
fun SocDetailScreen(
    soc: Soc,
    isCurrentDevice: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val unknown = stringResource(R.string.common_unknown)

    // Two problems with the previous `if (isCurrentDevice) remember { ... }`: it called remember
    // from inside a branch, which makes the slot table depend on a parameter, and it read sysfs
    // during composition. Both go away by loading it as an effect instead.
    var clusters by remember { mutableStateOf<List<CpuInfo.Cluster>>(emptyList()) }
    LaunchedEffect(isCurrentDevice) {
        clusters = if (isCurrentDevice) withContext(Dispatchers.IO) { CpuInfo.clusters() } else emptyList()
    }
    val thermal by pollState(
        initial = SystemStats.Thermal.UNKNOWN,
        intervalMillis = 2000L,
    ) { if (isCurrentDevice) SystemStats.thermal(context) else SystemStats.Thermal.UNKNOWN }

    val liveCores by pollState(
        initial = emptyList<CpuInfo.Core>(),
        intervalMillis = 2000L,
    ) { if (isCurrentDevice) CpuInfo.cores() else emptyList() }

    SubScreen(title = soc.name, onBack = onBack, modifier = modifier) {
        item {
            HeroHeader(
                icon = Icons.Filled.Memory,
                title = soc.name,
                subtitle = if (isCurrentDevice) {
                    stringResource(R.string.soc_subtitle_current, soc.vendor)
                } else {
                    stringResource(R.string.soc_subtitle, soc.vendor, soc.year)
                },
                tint = if (isCurrentDevice) Tint.Blue else Tint.Indigo,
            )
        }

        item {
            SectionCard(title = stringResource(R.string.section_general)) {
                InfoRow(stringResource(R.string.info_chip), soc.name, Icons.Filled.Memory, Tint.Indigo)
                RowDivider()
                InfoRow(stringResource(R.string.soc_vendor), soc.vendor, Icons.Filled.DeveloperBoard, Tint.Gray)
                RowDivider()
                InfoRow(
                    stringResource(R.string.soc_released),
                    "${soc.year}",
                    Icons.Filled.CalendarMonth,
                    Tint.Red,
                )
                soc.process?.let {
                    RowDivider()
                    InfoRow(stringResource(R.string.soc_process), it, Icons.Filled.Straighten, Tint.Teal)
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_cpu),
                footer = soc.cpu,
            ) {
                soc.cores?.let {
                    InfoRow(stringResource(R.string.soc_cores), "$it", Icons.Filled.Speed, Tint.Orange)
                    RowDivider()
                }
                InfoRow(
                    stringResource(R.string.soc_layout),
                    soc.layout ?: unknown,
                    Icons.Filled.Layers,
                    Tint.Orange,
                )
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_graphics)) {
                InfoRow(
                    stringResource(R.string.info_gpu),
                    soc.gpu ?: unknown,
                    Icons.Filled.VideogameAsset,
                    Tint.Purple,
                )
            }
        }

        if (isCurrentDevice) {
            item {
                SectionCard(
                    title = stringResource(R.string.section_in_this_device),
                    footer = stringResource(R.string.soc_device_footer),
                ) {
                    InfoRow(
                        stringResource(R.string.soc_cores_online),
                        "${CpuInfo.coreCount}",
                        Icons.Filled.Speed,
                        Tint.Blue,
                    )
                    if (clusters.isNotEmpty()) {
                        clusters.forEachIndexed { index, cluster ->
                            RowDivider()
                            InfoRow(
                                label = cluster.partName ?: stringResource(R.string.perf_cluster, index + 1),
                                value = stringResource(
                                    R.string.perf_cluster_value,
                                    cluster.coreCount,
                                    formatFrequency(cluster.maxFreqKHz),
                                ),
                                icon = Icons.Filled.Layers,
                                tint = if (index == 0) Tint.Red else Tint.Blue,
                            )
                        }
                    }
                    liveCores.maxOfOrNull { it.currentFreqKHz }?.takeIf { it > 0 }?.let { peak ->
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.soc_peak_clock),
                            formatFrequency(peak),
                            Icons.Filled.Speed,
                            Tint.Orange,
                            monospaceValue = true,
                        )
                    }
                    if (thermal != SystemStats.Thermal.UNKNOWN) {
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.perf_thermal_state),
                            SystemStats.thermalText(context, thermal),
                            Icons.Filled.Thermostat,
                            if (thermal == SystemStats.Thermal.NONE) Tint.Green else Tint.Orange,
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_identifiers),
                footer = stringResource(R.string.soc_identifiers_footer),
            ) {
                soc.codes.forEachIndexed { index, code ->
                    if (index > 0) RowDivider()
                    InfoRow(
                        stringResource(R.string.soc_code),
                        code,
                        Icons.Filled.Numbers,
                        Tint.Gray,
                        monospaceValue = true,
                    )
                }
            }
        }
    }
}
