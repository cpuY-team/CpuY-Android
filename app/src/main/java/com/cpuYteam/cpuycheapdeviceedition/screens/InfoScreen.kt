package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Update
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
import com.cpuYteam.cpuycheapdeviceedition.system.CameraInfo
import com.cpuYteam.cpuycheapdeviceedition.system.CpuInfo
import com.cpuYteam.cpuycheapdeviceedition.system.DeviceIdentity
import com.cpuYteam.cpuycheapdeviceedition.system.DeviceReport
import com.cpuYteam.cpuycheapdeviceedition.system.GpuInfo
import com.cpuYteam.cpuycheapdeviceedition.system.PlatformInfo
import com.cpuYteam.cpuycheapdeviceedition.system.SocIdentity
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import com.cpuYteam.cpuycheapdeviceedition.system.formatDuration
import com.cpuYteam.cpuycheapdeviceedition.ui.HeroHeader
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.NavRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.TabScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The counterpart to the iOS `InfoView`. */
@Composable
fun InfoScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val unknown = stringResource(R.string.common_unknown)
    val reading = stringResource(R.string.common_reading)

    // None of these may run during composition: parsing the chip catalog, enumerating the cameras
    // and two StatFs calls all touch storage, and the camera pass alone can take a visible beat.
    // Build.* fields cost nothing, so the hero shows the marketing name straight away and refines
    // to the user's own device name once the snapshot lands.
    var snapshot by remember { mutableStateOf<InfoSnapshot?>(null) }
    LaunchedEffect(Unit) {
        snapshot = withContext(Dispatchers.IO) {
            InfoSnapshot(
                soc = SocIdentity.current(context),
                cameras = CameraInfo.lenses(context),
                deviceName = DeviceIdentity.userDeviceName(context),
                platform = PlatformInfo.read(),
                totalRam = SystemStats.memory(context).totalText,
                totalStorage = SystemStats.storage(context).totalText,
            )
        }
    }

    val platform = snapshot?.platform
    val soc = snapshot?.soc
    val cameras = snapshot?.cameras.orEmpty()
    val deviceName = snapshot?.deviceName ?: DeviceIdentity.marketingName
    val totalRam = snapshot?.totalRam ?: reading
    val totalStorage = snapshot?.totalStorage ?: reading

    // The GPU name needs a GL context, so it arrives a beat after the rest of the screen.
    var gpu by remember { mutableStateOf<GpuInfo.Info?>(null) }
    LaunchedEffect(Unit) {
        gpu = withContext(Dispatchers.IO) { GpuInfo.query(context) }
    }

    val uptime by pollState(initial = SystemStats.uptimeSeconds(), intervalMillis = 5000L) {
        SystemStats.uptimeSeconds()
    }

    TabScreen(title = stringResource(R.string.info_title), modifier = modifier) {
        item {
            HeroHeader(
                icon = Icons.Filled.PhoneAndroid,
                title = deviceName,
                subtitle = DeviceIdentity.androidVersionLong(context),
                tint = Tint.Blue,
            )
        }

        item {
            SectionCard(title = stringResource(R.string.section_device)) {
                InfoRow(stringResource(R.string.info_name), deviceName, Icons.Filled.PhoneAndroid, Tint.Blue)
                RowDivider()
                InfoRow(stringResource(R.string.info_model), DeviceIdentity.model, Icons.Filled.Tag, Tint.Gray)
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_manufacturer),
                    DeviceIdentity.manufacturer,
                    Icons.Filled.DeveloperBoard,
                    Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_android_version),
                    DeviceIdentity.androidVersion(context),
                    Icons.Filled.Update,
                    Tint.Green,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_security_patch),
                    DeviceIdentity.securityPatch(context),
                    Icons.Filled.Update,
                    Tint.Green,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_build_number),
                    DeviceIdentity.buildId,
                    Icons.Filled.Numbers,
                    Tint.Gray,
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_hardware),
                footer = if (soc == null || soc.isKnown) {
                    null
                } else {
                    stringResource(R.string.info_unknown_soc_footer, soc.rawCode)
                },
            ) {
                InfoRow(stringResource(R.string.info_chip), soc?.name ?: reading, Icons.Filled.Memory, Tint.Indigo)
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_chip_vendor),
                    soc?.vendor ?: reading,
                    Icons.Filled.DeveloperBoard,
                    Tint.Indigo,
                )
                RowDivider()
                InfoRow(stringResource(R.string.info_soc_model), soc?.rawCode ?: reading, Icons.Filled.Numbers, Tint.Gray)
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_cpu_cores),
                    "${CpuInfo.coreCount}",
                    Icons.Filled.Memory,
                    Tint.Orange,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_gpu),
                    gpu?.renderer ?: reading,
                    Icons.Filled.VideogameAsset,
                    Tint.Purple,
                )
                RowDivider()
                InfoRow(stringResource(R.string.info_total_ram), totalRam, Icons.Filled.Memory, Tint.Indigo)
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_total_storage),
                    totalStorage,
                    Icons.Filled.Storage,
                    Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_architecture),
                    DeviceIdentity.abis.firstOrNull() ?: unknown,
                    Icons.Filled.DeveloperBoard,
                    Tint.Gray,
                )
            }
        }

        if (cameras.isNotEmpty()) {
            item {
                SectionCard(title = stringResource(R.string.section_cameras)) {
                    cameras.forEachIndexed { index, lens ->
                        if (index > 0) RowDivider()
                        InfoRow(lens.label, lens.detailText, Icons.Filled.CameraAlt, Tint.Pink)
                    }
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_system)) {
                InfoRow(
                    stringResource(R.string.info_region),
                    DeviceIdentity.regionText(context),
                    Icons.Filled.Public,
                    Tint.Teal,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_language),
                    DeviceIdentity.languageText(),
                    Icons.Filled.Language,
                    Tint.Teal,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_uptime),
                    formatDuration(context, uptime),
                    Icons.Filled.Schedule,
                    Tint.Teal,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.info_kernel),
                    System.getProperty("os.version") ?: unknown,
                    Icons.Filled.DeveloperBoard,
                    Tint.Gray,
                )
            }
        }

        platform?.let { info ->
            item {
                SectionCard(
                    title = stringResource(R.string.section_platform),
                    footer = stringResource(R.string.platform_footer),
                ) {
                    info.vendorSecurityPatch?.let {
                        InfoRow(
                            stringResource(R.string.info_vendor_patch),
                            it,
                            Icons.Filled.Update,
                            // A vendor image lagging the platform patch is the interesting case.
                            if (it < DeviceIdentity.securityPatch(context)) Tint.Orange else Tint.Green,
                        )
                        RowDivider()
                    }
                    InfoRow(
                        stringResource(R.string.info_treble),
                        stringResource(if (info.treble) R.string.common_yes else R.string.common_no),
                        Icons.Filled.Layers,
                        if (info.treble) Tint.Green else Tint.Gray,
                    )
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.info_ab_update),
                        stringResource(if (info.abUpdate) R.string.common_yes else R.string.common_no),
                        Icons.Filled.Layers,
                        if (info.abUpdate) Tint.Green else Tint.Gray,
                    )
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.info_dynamic_partitions),
                        stringResource(if (info.dynamicPartitions) R.string.common_yes else R.string.common_no),
                        Icons.Filled.Layers,
                        if (info.dynamicPartitions) Tint.Green else Tint.Gray,
                    )
                }
            }
        }

        item {
            SectionCard {
                NavRow(
                    label = stringResource(R.string.info_share_report),
                    icon = Icons.Filled.Share,
                    tint = Tint.Blue,
                    onClick = { DeviceReport.share(context) },
                )
            }
        }
    }
}

/** The readings that never change while Info is open, gathered once off the main thread. */
private data class InfoSnapshot(
    val soc: SocIdentity.Match,
    val cameras: List<CameraInfo.Lens>,
    val deviceName: String,
    val platform: PlatformInfo.Info,
    val totalRam: String,
    val totalStorage: String,
)
