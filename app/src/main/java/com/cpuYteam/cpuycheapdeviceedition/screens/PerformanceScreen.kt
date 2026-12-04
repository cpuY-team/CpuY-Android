package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.EnergySavingsLeaf
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.CpuInfo
import com.cpuYteam.cpuycheapdeviceedition.system.GpuInfo
import com.cpuYteam.cpuycheapdeviceedition.system.SocIdentity
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import com.cpuYteam.cpuycheapdeviceedition.system.ThermalZones
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootInfo
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootManager
import com.cpuYteam.cpuycheapdeviceedition.system.decimal
import com.cpuYteam.cpuycheapdeviceedition.system.formatFrequency
import com.cpuYteam.cpuycheapdeviceedition.system.formatBytes
import com.cpuYteam.cpuycheapdeviceedition.system.formatGB
import com.cpuYteam.cpuycheapdeviceedition.system.formatMHz
import com.cpuYteam.cpuycheapdeviceedition.ui.HeroHeader
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.PanelCard
import com.cpuYteam.cpuycheapdeviceedition.ui.RingGauge
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.rootTitle
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.TabScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The counterpart to the iOS `PerformanceView`. */
@Composable
fun PerformanceScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reading = stringResource(R.string.common_reading)

    // Four reads that never change while the screen is open, and every one of them touches
    // something slow: the chip catalog parses JSON, the cluster and feature-flag readers open
    // sysfs and /proc/cpuinfo, and enumerating system features for the Vulkan version walks the
    // whole feature table. None of that belongs in composition.
    var snapshot by remember { mutableStateOf<PerformanceSnapshot?>(null) }
    LaunchedEffect(Unit) {
        snapshot = withContext(Dispatchers.IO) {
            PerformanceSnapshot(
                soc = SocIdentity.current(context),
                clusters = CpuInfo.clusters(),
                vulkan = GpuInfo.vulkanVersion(context),
                features = CpuInfo.featureFlags(),
            )
        }
    }
    val soc = snapshot?.soc
    val clusters = snapshot?.clusters.orEmpty()
    val vulkan = snapshot?.vulkan
    val features = snapshot?.features.orEmpty()

    val memory by pollState(
        initial = remember { SystemStats.memory(context) },
        intervalMillis = 2000L,
    ) { SystemStats.memory(context) }

    val thermal by pollState(
        initial = SystemStats.Thermal.UNKNOWN,
        intervalMillis = 2000L,
    ) { SystemStats.thermal(context) }

    val powerSave by pollState(initial = false, intervalMillis = 2000L) {
        SystemStats.battery(context).powerSaveMode
    }

    // pollState already dispatches to IO; on locked-down devices these simply come back empty.
    val cores by pollState(initial = emptyList<CpuInfo.Core>(), intervalMillis = 1500L) {
        CpuInfo.cores()
    }

    var gpu by remember { mutableStateOf<GpuInfo.Info?>(null) }
    LaunchedEffect(Unit) { gpu = withContext(Dispatchers.IO) { GpuInfo.query(context) } }

    val thermalTint = when (thermal) {
        SystemStats.Thermal.NONE -> Tint.Green
        SystemStats.Thermal.LIGHT, SystemStats.Thermal.MODERATE -> Tint.Yellow
        SystemStats.Thermal.SEVERE -> Tint.Orange
        SystemStats.Thermal.CRITICAL, SystemStats.Thermal.EMERGENCY, SystemStats.Thermal.SHUTDOWN -> Tint.Red
        SystemStats.Thermal.UNKNOWN -> Tint.Gray
    }

    val liveFrequencies = cores.any { it.currentFreqKHz > 0 }

    val rootStatus by RootManager.status.collectAsState()
    val rooted = rootStatus.isGranted

    // Sysfs reads, so pollState puts them on IO. Unprivileged reads come back empty on the ROMs
    // that restrict /sys/class/thermal (One UI, MIUI, ColorOS); root sees every zone.
    val zones by pollState(initial = emptyList<ThermalZones.Zone>(), intervalMillis = 3000L) {
        if (rooted) RootInfo.thermalZones() else ThermalZones.read()
    }

    val rootCpu by pollState(initial = null as RootInfo.Cpu?, intervalMillis = 2000L) {
        if (rooted) RootInfo.cpu() else null
    }

    val zram by pollState(initial = null as RootInfo.Zram?, intervalMillis = 5000L) {
        if (rooted) RootInfo.zram() else null
    }

    TabScreen(title = stringResource(R.string.performance_title), modifier = modifier) {
        item {
            HeroHeader(
                icon = Icons.Filled.Memory,
                title = soc?.name ?: reading,
                subtitle = pluralStringResource(
                    R.plurals.perf_chip_subtitle,
                    CpuInfo.coreCount,
                    CpuInfo.coreCount,
                    soc?.vendor ?: reading,
                ),
                tint = Tint.Indigo,
            )
        }

        item {
            SectionCard(title = stringResource(R.string.section_chip)) {
                InfoRow(stringResource(R.string.info_chip), soc?.name ?: reading, Icons.Filled.Memory, Tint.Indigo)
                RowDivider()
                InfoRow(stringResource(R.string.info_soc_model), soc?.rawCode ?: reading, Icons.Filled.Numbers, Tint.Gray)
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_cpu_cores),
                    "${CpuInfo.coreCount}",
                    Icons.Filled.Speed,
                    Tint.Orange,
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
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_system),
                footer = stringResource(R.string.perf_system_footer),
            ) {
                InfoRow(
                    stringResource(R.string.perf_thermal_state),
                    SystemStats.thermalText(context, thermal),
                    Icons.Filled.Thermostat,
                    thermalTint,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.battery_saver),
                    stringResource(if (powerSave) R.string.common_on else R.string.common_off),
                    Icons.Filled.EnergySavingsLeaf,
                    if (powerSave) Tint.Yellow else Tint.Gray,
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_cores),
                footer = if (liveFrequencies) null else stringResource(R.string.perf_cores_footer),
            ) {
                if (cores.isEmpty()) {
                    InfoRow(stringResource(R.string.section_cores), reading, Icons.Filled.Speed, Tint.Gray)
                } else {
                    cores.forEachIndexed { index, core ->
                        if (index > 0) RowDivider()
                        InfoRow(
                            label = core.partName?.let {
                                stringResource(R.string.perf_cpu_index_part, index, it)
                            } ?: stringResource(R.string.perf_cpu_index, index),
                            value = if (core.currentFreqKHz > 0) {
                                stringResource(
                                    R.string.perf_core_live,
                                    formatFrequency(core.currentFreqKHz),
                                    formatFrequency(core.maxFreqKHz),
                                )
                            } else {
                                stringResource(R.string.perf_core_max, formatFrequency(core.maxFreqKHz))
                            },
                            icon = Icons.Filled.Speed,
                            tint = if (core.online) Tint.Orange else Tint.Gray,
                            monospaceValue = true,
                        )
                    }
                }
            }
        }

        if (zones.isNotEmpty()) {
            item {
                SectionCard(
                    title = if (rooted) {
                        rootTitle(stringResource(R.string.section_thermal_zones))
                    } else {
                        stringResource(R.string.section_thermal_zones)
                    },
                    footer = stringResource(R.string.thermal_zones_footer),
                ) {
                    zones.forEachIndexed { index, zone ->
                        if (index > 0) RowDivider()
                        InfoRow(
                            label = zone.type,
                            value = "${decimal(zone.celsius.toDouble(), 1)} °C",
                            icon = Icons.Filled.Thermostat,
                            tint = when {
                                zone.celsius >= 60f -> Tint.Red
                                zone.celsius >= 45f -> Tint.Orange
                                else -> Tint.Teal
                            },
                        )
                    }
                }
            }
        }

        if (features.isNotEmpty()) {
            item {
                SectionCard(
                    title = stringResource(R.string.section_cpu_features),
                    footer = stringResource(R.string.cpu_features_footer),
                ) {
                    InfoRow(
                        stringResource(R.string.cpu_features),
                        features.joinToString(" "),
                        Icons.Filled.DeveloperBoard,
                        Tint.Gray,
                        monospaceValue = true,
                    )
                }
            }
        }

        if (memory.detail.isNotEmpty()) {
            item {
                SectionCard(
                    title = stringResource(R.string.section_memory_detail),
                    footer = stringResource(R.string.memory_detail_footer),
                ) {
                    memory.detail.entries.forEachIndexed { index, (key, bytes) ->
                        if (index > 0) RowDivider()
                        InfoRow(
                            key,
                            formatBytes(context, bytes, zeroAsDash = false),
                            Icons.Filled.Memory,
                            Tint.Gray,
                        )
                    }
                }
            }
        }

        rootCpu?.takeIf { it.cores.isNotEmpty() }?.let { cpu ->
            item {
                SectionCard(title = rootTitle(stringResource(R.string.section_cores))) {
                    cpu.cores.forEachIndexed { index, core ->
                        if (index > 0) RowDivider()
                        InfoRow(
                            label = stringResource(R.string.perf_cpu_index, core.index),
                            value = listOfNotNull(
                                core.curFreqMHz?.let { formatMHz(it.toInt()) },
                                core.usage?.let { "${(it * 100).roundToInt()}%" },
                                core.governor,
                            ).joinToString(" · "),
                            icon = Icons.Filled.Speed,
                            tint = if (core.online) Tint.Orange else Tint.Gray,
                        )
                    }
                    cpu.gpuClockMHz?.let { clock ->
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.root_gpu_clock),
                            stringResource(R.string.unit_mhz, clock.toInt()),
                            Icons.Filled.VideogameAsset,
                            Tint.Purple,
                        )
                    }
                    cpu.availableGovernors.takeIf { it.isNotEmpty() }?.let { governors ->
                        RowDivider()
                        InfoRow(
                            stringResource(R.string.root_governors_available),
                            governors.joinToString(", "),
                            Icons.Filled.Layers,
                            Tint.Gray,
                        )
                    }
                }
            }
        }

        zram?.let { info ->
            item {
                SectionCard(title = rootTitle(stringResource(R.string.section_zram))) {
                    info.algorithm?.let {
                        InfoRow(stringResource(R.string.zram_algorithm), it, Icons.Filled.Layers, Tint.Teal)
                        RowDivider()
                    }
                    InfoRow(
                        stringResource(R.string.zram_disk_size),
                        formatGB(context, info.diskSizeBytes),
                        Icons.Filled.Layers,
                        Tint.Gray,
                    )
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.zram_compressed),
                        stringResource(
                            R.string.mem_of,
                            formatGB(context, info.compressedBytes),
                            formatGB(context, info.originalBytes),
                        ),
                        Icons.Filled.Layers,
                        Tint.Indigo,
                    )
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.zram_ratio),
                        "${decimal(info.ratio.toDouble(), 1)}×",
                        Icons.Filled.Layers,
                        Tint.Green,
                    )
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.zram_saved),
                        formatGB(context, info.savedBytes),
                        Icons.Filled.Memory,
                        Tint.Green,
                    )
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_gpu)) {
                InfoRow(
                    stringResource(R.string.gpu_renderer),
                    gpu?.renderer ?: reading,
                    Icons.Filled.VideogameAsset,
                    Tint.Purple,
                )
                RowDivider()
                InfoRow(stringResource(R.string.gpu_vendor), gpu?.vendor ?: "—", Icons.Filled.DeveloperBoard, Tint.Purple)
                RowDivider()
                InfoRow(stringResource(R.string.gpu_opengl), gpu?.glVersion ?: "—", Icons.Filled.Layers, Tint.Purple)
                RowDivider()
                InfoRow(
                    stringResource(R.string.gpu_vulkan),
                    vulkan?.let { stringResource(R.string.gpu_vulkan_supported, it) }
                        ?: stringResource(R.string.common_not_supported),
                    Icons.Filled.ViewInAr,
                    if (vulkan != null) Tint.Green else Tint.Gray,
                )
                gpu?.let { info ->
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.gpu_max_texture),
                        stringResource(R.string.unit_px, info.maxTextureSize),
                        Icons.Filled.Layers,
                        Tint.Gray,
                    )
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.gpu_extensions),
                        "${info.extensionCount}",
                        Icons.Filled.Numbers,
                        Tint.Gray,
                    )
                }
            }
        }

        item {
            PanelCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RingGauge(
                        fraction = memory.usedFraction,
                        valueText = memory.usedText,
                        label = stringResource(R.string.mem_of_total, memory.totalText),
                        tint = Tint.Indigo,
                    )
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_memory)) {
                InfoRow(stringResource(R.string.mem_used), memory.usedText, Icons.Filled.Memory, Tint.Indigo)
                RowDivider()
                InfoRow(stringResource(R.string.mem_free), memory.freeText, Icons.Filled.Memory, Tint.Green)
                RowDivider()
                InfoRow(stringResource(R.string.mem_total), memory.totalText, Icons.Filled.Memory, Tint.Gray)
                RowDivider()
                InfoRow(
                    stringResource(R.string.mem_low),
                    stringResource(if (memory.lowMemory) R.string.common_yes else R.string.common_no),
                    Icons.Filled.Memory,
                    if (memory.lowMemory) Tint.Red else Tint.Gray,
                )
                if (memory.swapTotalBytes > 0) {
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.mem_swap),
                        stringResource(
                            R.string.mem_of,
                            formatGB(context, memory.swapTotalBytes - memory.swapFreeBytes),
                            formatGB(context, memory.swapTotalBytes),
                        ),
                        Icons.Filled.Layers,
                        Tint.Teal,
                    )
                }
            }
        }
    }
}

/** The Performance readings that are fixed for the life of the screen, gathered once off the main thread. */
private data class PerformanceSnapshot(
    val soc: SocIdentity.Match,
    val clusters: List<CpuInfo.Cluster>,
    val vulkan: String?,
    val features: List<String>,
)
