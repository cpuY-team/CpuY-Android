package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.os.Environment
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.StorageExtras
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootInfo
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootManager
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import com.cpuYteam.cpuycheapdeviceedition.system.formatGB
import com.cpuYteam.cpuycheapdeviceedition.ui.CapacityBar
import com.cpuYteam.cpuycheapdeviceedition.ui.EvidenceRow
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.PanelCard
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.rootTitle
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.TabScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The counterpart to the iOS `StorageView`. */
@Composable
fun StorageScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val initial = remember { SystemStats.storage(context) }
    val storage by pollState(initial = initial, intervalMillis = 4000L) {
        SystemStats.storage(context)
    }

    // On every device since Android 6, "external" shared storage is an emulated view of the same
    // /data partition, so it reports byte-identical figures. Only show it when it's genuinely a
    // separate volume — an SD card — instead of repeating the section above.
    val external = remember(initial) {
        runCatching {
            @Suppress("DEPRECATION")
            SystemStats.storage(context, Environment.getExternalStorageDirectory())
        }.getOrNull()?.takeIf { it.totalBytes != initial.totalBytes }
    }
    val root = remember { SystemStats.storage(context, Environment.getRootDirectory()) }

    // StorageManager and StorageStatsManager are both slow enough to keep out of composition.
    var extras by remember { mutableStateOf<StorageExtras.Extras?>(null) }
    LaunchedEffect(Unit) {
        extras = withContext(Dispatchers.IO) { StorageExtras.read(context) }
    }

    val rooted by RootManager.status.collectAsState()
    var mounts by remember { mutableStateOf<List<RootInfo.Mount>>(emptyList()) }
    LaunchedEffect(rooted) {
        mounts = if (rooted.isGranted) withContext(Dispatchers.IO) { RootInfo.mounts() } else emptyList()
    }

    TabScreen(title = stringResource(R.string.storage_title), modifier = modifier) {
        item {
            PanelCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = stringResource(R.string.storage_internal),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                CapacityBar(fraction = storage.usedFraction, tint = Tint.Blue)
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(
                            R.string.storage_percent_used,
                            (storage.usedFraction * 100).roundToInt(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = storage.totalText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        extras?.marketedTotalBytes?.let { marketed ->
            item {
                SectionCard(footer = stringResource(R.string.storage_marketed_footer)) {
                    InfoRow(
                        stringResource(R.string.storage_marketed),
                        formatGB(context, marketed),
                        Icons.Filled.SdStorage,
                        Tint.Indigo,
                    )
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.storage_total),
                        storage.totalText,
                        Icons.Filled.Storage,
                        Tint.Gray,
                    )
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_data_partition),
                footer = stringResource(R.string.storage_data_footer),
            ) {
                InfoRow(stringResource(R.string.storage_used), storage.usedText, Icons.Filled.PieChart, Tint.Blue)
                RowDivider()
                InfoRow(stringResource(R.string.storage_free), storage.freeText, Icons.Filled.Storage, Tint.Green)
                RowDivider()
                InfoRow(stringResource(R.string.storage_total), storage.totalText, Icons.Filled.SdStorage, Tint.Gray)
            }
        }

        if (external != null && external.totalBytes > 0) {
            item {
                SectionCard(title = stringResource(R.string.section_shared_storage)) {
                    InfoRow(stringResource(R.string.storage_used), external.usedText, Icons.Filled.Folder, Tint.Orange)
                    RowDivider()
                    InfoRow(stringResource(R.string.storage_free), external.freeText, Icons.Filled.Folder, Tint.Green)
                    RowDivider()
                    InfoRow(stringResource(R.string.storage_total), external.totalText, Icons.Filled.Folder, Tint.Gray)
                }
            }
        }

        extras?.volumes?.takeIf { it.isNotEmpty() }?.let { volumes ->
            item {
                SectionCard(title = stringResource(R.string.section_volumes)) {
                    volumes.forEachIndexed { index, volume ->
                        if (index > 0) RowDivider()
                        InfoRow(
                            label = volume.label,
                            value = stringResource(
                                R.string.mem_of,
                                formatGB(context, volume.totalBytes - volume.freeBytes),
                                formatGB(context, volume.totalBytes),
                            ),
                            icon = if (volume.isRemovable) Icons.Filled.SdStorage else Icons.Filled.Storage,
                            tint = if (volume.isRemovable) Tint.Orange else Tint.Gray,
                        )
                    }
                }
            }
        }

        if (mounts.isNotEmpty()) {
            item {
                SectionCard(title = rootTitle(stringResource(R.string.section_mounts, mounts.size))) {
                    mounts.forEachIndexed { index, mount ->
                        if (index > 0) RowDivider()
                        EvidenceRow(
                            key = mount.mountPoint,
                            value = mount.fsType,
                            explanation = mount.device +
                                if (mount.isReadOnly) " · " + stringResource(R.string.root_read_only) else "",
                            tint = if (mount.isReadOnly) Tint.Gray else Tint.Orange,
                            icon = Icons.Filled.Storage,
                        )
                    }
                }
            }
        }

        if (root.totalBytes > 0) {
            item {
                SectionCard(title = stringResource(R.string.section_system_partition)) {
                    InfoRow(stringResource(R.string.storage_total), root.totalText, Icons.Filled.Storage, Tint.Gray)
                    RowDivider()
                    InfoRow(stringResource(R.string.storage_free), root.freeText, Icons.Filled.Storage, Tint.Gray)
                }
            }
        }
    }
}
